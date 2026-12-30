package org.cashero.ai.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MultiFormatStatementParserTest {

    @Test
    fun detectFormat_identifiesAllSupportedTypes() {
        val pdfBytes = "%PDF-1.7\n".toByteArray()
        val pngBytes = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte())
        val jpgBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val oleBytes = byteArrayOf(
            0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
            0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte(),
        )
        val zipBytes = byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 0x03, 0x04)

        assertEquals(StatementFileFormat.PDF, MultiFormatStatementParser.detectFormat("stmt.pdf", "application/pdf", pdfBytes))
        assertEquals(StatementFileFormat.IMAGES, MultiFormatStatementParser.detectFormat("scan.png", "image/png", pngBytes))
        assertEquals(StatementFileFormat.IMAGES, MultiFormatStatementParser.detectFormat("photo.jpg", "image/jpeg", jpgBytes))
        assertEquals(StatementFileFormat.LEGACY_XLS, MultiFormatStatementParser.detectFormat("old.xls", "application/vnd.ms-excel", oleBytes))
        assertEquals(StatementFileFormat.XLSX, MultiFormatStatementParser.detectFormat("bank.xlsx", "application/octet-stream", zipBytes))
        assertEquals(StatementFileFormat.OFX, MultiFormatStatementParser.detectFormat("export.ofx", "application/octet-stream", "OFXHEADER:100".toByteArray()))
        assertEquals(StatementFileFormat.QFX, MultiFormatStatementParser.detectFormat("export.qfx", "application/octet-stream", "<OFX>".toByteArray()))
        assertEquals(StatementFileFormat.CSV, MultiFormatStatementParser.detectFormat("rows.csv", "text/csv", "Date,Amount".toByteArray()))
        assertEquals(StatementFileFormat.TSV, MultiFormatStatementParser.detectFormat("rows.tsv", "text/tab-separated-values", "Date\tAmount".toByteArray()))
        assertEquals(StatementFileFormat.TXT, MultiFormatStatementParser.detectFormat("rows.txt", "text/plain", "Date|Amount".toByteArray()))
        assertEquals(StatementFileFormat.JSON, MultiFormatStatementParser.detectFormat("tx.json", "application/json", "[{\"date\":\"2026-01-01\"}]".toByteArray()))
    }

    @Test
    fun looksLikeCasheroBackup_distinguishesBackupFromBankJson() {
        val backupJson = """
            {"version":2,"moneySchemaVersion":1,"currency":"USD","profile":"personal","expenses":[],"goals":[]}
        """.trimIndent()
        val bankJson = """
            {"currency":"USD","transactions":[{"date":"2026-02-10","description":"Coffee","amount":"5.25"}]}
        """.trimIndent()
        assertTrue(MultiFormatStatementParser.looksLikeCasheroBackup(backupJson))
        assertFalse(MultiFormatStatementParser.looksLikeCasheroBackup(bankJson))
    }

    @Test
    fun parseDelimitedText_handlesTsvPipeAndQuotedCommas() {
        val tsv = "Date\tDescription\tDebit\tCredit\n2026-03-01\tMetro Bus\t2.75\t\n2026-03-02\tAcme Payroll\t\t2500.00"
        val tsvRes = MultiFormatStatementParser.parseDelimitedText(tsv, "USD", forcedDelimiter = '\t')
        assertEquals(1, tsvRes.expenses.size)
        assertEquals(275L, tsvRes.expenses.first().amountMinor)
        assertEquals(1, tsvRes.credits.size)
        assertEquals(250000L, tsvRes.credits.first().amountMinor)
        assertEquals(CreditClassification.SALARY, tsvRes.credits.first().suggestedClassification)

        val pipe = "Bank Export\nDate|Merchant|Amount\n2026-03-03|Grocery Market|45.50"
        val pipeRes = MultiFormatStatementParser.parseDelimitedText(pipe, "USD")
        assertEquals(1, pipeRes.expenses.size)
        assertEquals(4550L, pipeRes.expenses.first().amountMinor)
        assertEquals("Grocery Market", pipeRes.expenses.first().note)
    }

    @Test
    fun parseJsonTransactions_supportsNestedArrayAndSeparateDebitCredit() {
        val raw = """
            {
              "currency": "EUR",
              "transactions": [
                {"postedDate": "2026-04-01", "merchant": "Fresh Bakery", "debit": "12.40"},
                {"postedDate": "2026-04-02", "description": "Client invoice payout", "credit": "900.00", "type": "credit"}
              ]
            }
        """.trimIndent()
        val res = MultiFormatStatementParser.parseJsonTransactions(raw, "USD")
        assertEquals(1, res.expenses.size)
        assertEquals("EUR", res.expenses.first().currency)
        assertEquals(1240L, res.expenses.first().amountMinor)
        assertEquals(1, res.credits.size)
        assertEquals(90000L, res.credits.first().amountMinor)
        assertEquals(CreditClassification.FREELANCE_INCOME, res.credits.first().suggestedClassification)
    }

    @Test
    fun parseOfxOrQfx_parsesSgmlBlocksAndCurrency() {
        val ofx = """
            OFXHEADER:100
            <OFX>
            <CURDEF>GBP
            <BANKTRANLIST>
            <STMTTRN>
            <TRNTYPE>DEBIT
            <DTPOSTED>20260512120000
            <TRNAMT>-19.99
            <NAME>Cloud Hosting
            <MEMO>Monthly server
            </STMTTRN>
            <STMTTRN>
            <TRNTYPE>DIRECTDEP
            <DTPOSTED>20260515
            <TRNAMT>3200.00
            <NAME>Salary Deposit
            </BANKTRANLIST>
            </OFX>
        """.trimIndent()
        val res = MultiFormatStatementParser.parseOfxOrQfx(ofx, "USD")
        assertEquals(1, res.expenses.size)
        assertEquals("2026-05-12", res.expenses.first().date)
        assertEquals(1999L, res.expenses.first().amountMinor)
        assertEquals("GBP", res.expenses.first().currency)
        assertEquals(1, res.credits.size)
        assertEquals(320000L, res.credits.first().amountMinor)
    }

    @Test
    fun parseXlsxFile_readsSharedStringsAndExcelSerialDate() {
        val tempFile = File.createTempFile("cashero_test_", ".xlsx")
        try {
            ZipOutputStream(FileOutputStream(tempFile)).use { zip ->
                zip.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
                zip.write(
                    """
                    <sst>
                      <si><t>Date</t></si>
                      <si><t>Description</t></si>
                      <si><t>Amount</t></si>
                      <si><t>Coffee Shop</t></si>
                    </sst>
                    """.trimIndent().toByteArray()
                )
                zip.closeEntry()

                zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
                // 46023 = 2026-01-01 in Excel serial date (1899-12-30 epoch)
                zip.write(
                    """
                    <worksheet><sheetData>
                      <row r="1">
                        <c r="A1" t="s"><v>0</v></c>
                        <c r="B1" t="s"><v>1</v></c>
                        <c r="C1" t="s"><v>2</v></c>
                      </row>
                      <row r="2">
                        <c r="A2"><v>46023</v></c>
                        <c r="B2" t="s"><v>3</v></c>
                        <c r="C2"><v>6.75</v></c>
                      </row>
                    </sheetData></worksheet>
                    """.trimIndent().toByteArray()
                )
                zip.closeEntry()
            }

            val res = MultiFormatStatementParser.parseXlsxFile(tempFile, "USD")
            assertEquals(1, res.expenses.size)
            assertEquals("2026-01-01", res.expenses.first().date)
            assertEquals("Coffee Shop", res.expenses.first().note)
            assertEquals(675L, res.expenses.first().amountMinor)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun parseXlsxFile_rejectsExcessiveZipEntries() {
        val tempFile = File.createTempFile("cashero_zipbomb_", ".xlsx")
        try {
            ZipOutputStream(FileOutputStream(tempFile)).use { zip ->
                repeat(StatementImportLimits.MAX_XLSX_ENTRIES + 5) { idx ->
                    zip.putNextEntry(ZipEntry("xl/junk_$idx.xml"))
                    zip.write("<x/>".toByteArray())
                    zip.closeEntry()
                }
            }
            val res = MultiFormatStatementParser.parseXlsxFile(tempFile, "USD")
            assertTrue(res.expenses.isEmpty())
            assertTrue(res.errors.firstOrNull().orEmpty().contains("too many internal entries", ignoreCase = true))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun parseXlsxFile_handlesZeroLocalHeaderSizeAndMultiSheetNamespacedXml() {
        val tempFile = File.createTempFile("cashero_streaming_", ".xlsx")
        try {
            // Create a valid XLSX where sheet1 is a summary tab and sheet2 uses XML namespace prefixes
            // and bank-specific headers (Trans Date, Particulars, Debit, Lodgement).
            val sheet1Bytes = "<worksheet><sheetData><row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>Account Summary</t></is></c></row></sheetData></worksheet>".toByteArray()
            val sheet2Bytes = """
                <x:worksheet>
                  <x:sheetData>
                    <x:row r="1">
                      <x:c r="A1" t="inlineStr"><x:is><x:t>Trans Date</x:t></x:is></x:c>
                      <x:c r="B1" t="inlineStr"><x:is><x:t>Particulars</x:t></x:is></x:c>
                      <x:c r="C1" t="inlineStr"><x:is><x:t>Debit</x:t></x:is></x:c>
                      <x:c r="D1" t="inlineStr"><x:is><x:t>Lodgement</x:t></x:is></x:c>
                    </x:row>
                    <x:row r="2">
                      <x:c r="A2" t="inlineStr"><x:is><x:t>2026-12-23</x:t></x:is></x:c>
                      <x:c r="B2" t="inlineStr"><x:is><x:t>POS Supermarket</x:t></x:is></x:c>
                      <x:c r="C2"><x:v>25864.00</x:v></x:c>
                      <x:c r="D2"/>
                    </x:row>
                    <x:row r="3">
                      <x:c r="A3" t="inlineStr"><x:is><x:t>2026-12-24</x:t></x:is></x:c>
                      <x:c r="B3" t="inlineStr"><x:is><x:t>Client Payout</x:t></x:is></x:c>
                      <x:c r="C3"/>
                      <x:c r="D3"><x:v>150000.00</x:v></x:c>
                    </x:row>
                  </x:sheetData>
                </x:worksheet>
            """.trimIndent().toByteArray()

            // Write raw ZIP with STORED entries whose local file headers declare size=0 (flag bit 3)
            // and store real sizes in the Central Directory (the exact case that crashes ZipInputStream).
            writeZipWithZeroLocalSizes(
                outFile = tempFile,
                entries = listOf(
                    "xl/worksheets/sheet1.xml" to sheet1Bytes,
                    "xl/worksheets/sheet2.xml" to sheet2Bytes,
                ),
            )

            val res = MultiFormatStatementParser.parseXlsxFile(tempFile, "NGN")
            assertEquals("Unexpected errors: ${res.errors}", 1, res.expenses.size)
            assertEquals(1, res.credits.size)
            assertEquals(2_586_400L, res.expenses.first().amountMinor)
            assertEquals("2026-12-23", res.expenses.first().date)
            assertEquals("POS Supermarket", res.expenses.first().note)
            assertEquals(15_000_000L, res.credits.first().amountMinor)
            assertEquals("2026-12-24", res.credits.first().date)
        } finally {
            tempFile.delete()
        }
    }

    private fun writeZipWithZeroLocalSizes(outFile: File, entries: List<Pair<String, ByteArray>>) {
        val out = java.io.ByteArrayOutputStream()
        fun writeU16(v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
        }
        fun writeU32(v: Long) {
            out.write((v and 0xFFL).toInt())
            out.write(((v ushr 8) and 0xFFL).toInt())
            out.write(((v ushr 16) and 0xFFL).toInt())
            out.write(((v ushr 24) and 0xFFL).toInt())
        }

        data class CdMeta(val name: ByteArray, val crc: Long, val size: Long, val offset: Long)
        val metas = mutableListOf<CdMeta>()
        for ((nameStr, data) in entries) {
            val name = nameStr.toByteArray(Charsets.UTF_8)
            val crc32 = java.util.zip.CRC32().apply { update(data) }.value
            val offset = out.size().toLong()
            // Local file header with flag=0x0008 (data descriptor) and zero sizes
            writeU32(0x04034b50L)
            writeU16(20)
            writeU16(0x0008)
            writeU16(0) // STORED
            writeU16(0)
            writeU16(0)
            writeU32(0) // crc in descriptor
            writeU32(0) // compressed size = 0 in local header
            writeU32(0) // uncompressed size = 0 in local header
            writeU16(name.size)
            writeU16(0)
            out.write(name)
            out.write(data)
            // Data descriptor
            writeU32(0x08074b50L)
            writeU32(crc32)
            writeU32(data.size.toLong())
            writeU32(data.size.toLong())
            metas += CdMeta(name, crc32, data.size.toLong(), offset)
        }
        val cdStart = out.size().toLong()
        for (m in metas) {
            writeU32(0x02014b50L)
            writeU16(20)
            writeU16(20)
            writeU16(0x0008)
            writeU16(0) // STORED
            writeU16(0)
            writeU16(0)
            writeU32(m.crc)
            writeU32(m.size)
            writeU32(m.size)
            writeU16(m.name.size)
            writeU16(0)
            writeU16(0)
            writeU16(0)
            writeU16(0)
            writeU32(0)
            writeU32(m.offset)
            out.write(m.name)
        }
        val cdSize = out.size().toLong() - cdStart
        writeU32(0x06054b50L)
        writeU16(0)
        writeU16(0)
        writeU16(metas.size)
        writeU16(metas.size)
        writeU32(cdSize)
        writeU32(cdStart)
        writeU16(0)
        outFile.writeBytes(out.toByteArray())
    }

    @Test
    fun etaEstimator_computesWavesAndFormatsCleanly() {
        assertNull(ImportEtaEstimator.estimateRemainingSeconds(0L, 10, 3))
        // 6 remaining chunks, 3 parallel => 2 waves * 10s = 20s
        assertEquals(20L, ImportEtaEstimator.estimateRemainingSeconds(10_000L, 6, 3))
        // 5 remaining chunks, 2 parallel => 3 waves * 10s = 30s
        assertEquals(30L, ImportEtaEstimator.estimateRemainingSeconds(10_000L, 5, 2))
        val smoothed = ImportEtaEstimator.updateAverageDurationMs(10_000L, 20_000L)
        assertTrue(smoothed in 13_000L..16_000L)

        assertEquals("Estimating time...", ImportEtaEstimator.formatEtaLabel(null, 0, 5, true))
        assertEquals("Est. ~1 min 20 sec left", ImportEtaEstimator.formatEtaLabel(80L, 1, 5, true))
        assertEquals("Almost done...", ImportEtaEstimator.formatEtaLabel(4L, 4, 5, true))
        assertEquals("Finalizing results...", ImportEtaEstimator.formatEtaLabel(0L, 5, 5, true))
    }

    @Test
    fun chunkPlanner_capsPdfAt100PagesAndPlansImageBatches() {
        val pdfChunks = StatementChunkPlanner.planPdfChunks(125, pagesPerChunk = 2)
        assertEquals(50, pdfChunks.size)
        assertEquals(0, pdfChunks.first().startIdx)
        assertEquals(2, pdfChunks.first().endIdxExclusive)
        assertEquals(100, pdfChunks.last().endIdxExclusive)

        val imgChunks = StatementChunkPlanner.planImageChunks(5, imagesPerChunk = 2)
        assertEquals(3, imgChunks.size)
        assertEquals("Images 1-2", imgChunks[0].label)
        assertEquals("Image 5", imgChunks[2].label)
    }

    @Test
    fun legacyXls_returnsHelpfulGuidanceMessage() {
        val tempFile = File.createTempFile("legacy_", ".xls")
        try {
            tempFile.writeBytes(byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte()))
            val res = MultiFormatStatementParser.parseFile(tempFile, StatementFileFormat.LEGACY_XLS, "USD")
            assertTrue(res.expenses.isEmpty())
            assertEquals(MultiFormatStatementParser.LEGACY_XLS_GUIDANCE, res.errors.first())
        } finally {
            tempFile.delete()
        }
    }
}
