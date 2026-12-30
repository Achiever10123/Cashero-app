package org.cashero.ai.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfTextStatementParserTest {

    @Test
    fun isUsableExtractedText_filtersEmptyShortAndGarbledPages() {
        assertFalse(PdfTextStatementParser.isUsableExtractedText(""))
        assertFalse(PdfTextStatementParser.isUsableExtractedText("   \n  Page 1  "))
        val garbled = "\uFFFD\uFFFD\uFFFD\uFFFD ".repeat(20) + "abc def 123"
        assertFalse(PdfTextStatementParser.isUsableExtractedText(garbled))

        val valid = "15 Jan 2026  UBER TRIP SAN FRANCISCO   -24.50   1,975.50\n16 Jan 2026  ACME PAYROLL DEPOSIT   2,500.00   4,475.50"
        assertTrue(PdfTextStatementParser.isUsableExtractedText(valid))
    }

    @Test
    fun parseExtractedPageText_handlesThreeColumnDebitCreditBalanceAndSkipsTotals() {
        val page = """
            Statement Date: 31 Jan 2026
            Page 1 of 2
            Date       Description                     Debit      Credit     Balance
            Opening Balance                                                 1,000.00
            01/02/2026 STARBUCKS COFFEE                  6.50       0.00      993.50
            01/03/2026 ACME CORP SALARY                  0.00   2,500.00    3,493.50
            01/04/2026 WHOLE FOODS MARKET               84.20       0.00    3,409.30
            Total Debits: 90.70  Total Credits: 2,500.00
            Closing Balance                                                 3,409.30
        """.trimIndent()

        val result = PdfTextStatementParser.parseExtractedPageText(page, "USD")

        assertTrue("Expected confident local parse, got $result", result.isConfident)
        assertFalse(result.isLikelyNonTransactionPage)
        assertEquals(2, result.expenses.size)
        assertEquals(1, result.credits.size)

        // Verify running balance (993.50, 3493.50, 3409.30) is NOT used as transaction amount
        assertEquals(650L, result.expenses[0].amountMinor)
        assertEquals("2026-01-02", result.expenses[0].date)
        assertEquals(8420L, result.expenses[1].amountMinor)
        assertEquals("2026-01-04", result.expenses[1].date)

        assertEquals(250_000L, result.credits[0].amountMinor)
        assertEquals("2026-01-03", result.credits[0].date)
    }

    @Test
    fun parseExtractedPageText_handlesNamedMonthsDualDatesAndBalanceDelta() {
        val page = """
            Statement Period: 01 Jan 2026 to 31 Jan 2026
            Trans Date   Value Date   Narration                        Amount       Balance
            Balance Brought Forward                                                50,000.00
            15 Jan 2026  15 Jan 2026  POS PURCHASE SHOPRITE LAGOS      12,500.00   37,500.00
            Jan 16, 2026              NIP TRANSFER FROM BOLAJI         20,000.00   57,500.00
            17-JAN-26                 ATM CASH WITHDRAWAL               5,000.00   52,500.00
        """.trimIndent()

        val result = PdfTextStatementParser.parseExtractedPageText(page, "NGN")

        assertTrue("Expected confident local parse, got $result", result.isConfident)
        assertEquals(2, result.expenses.size)
        assertEquals(1, result.credits.size)

        assertEquals("2026-01-15", result.expenses[0].date)
        assertEquals(1_250_000L, result.expenses[0].amountMinor)
        assertEquals("2026-01-17", result.expenses[1].date)
        assertEquals(500_000L, result.expenses[1].amountMinor)

        assertEquals("2026-01-16", result.credits[0].date)
        assertEquals(2_000_000L, result.credits[0].amountMinor)
    }

    @Test
    fun parseExtractedPageText_handlesWrappedDescriptionsAndExplicitMarkers() {
        val page = """
            10/01/2026 AMZN MKTP US*2A4B
            ONLINE MARKETPLACE SEATTLE WA
            45.99 DR
            11/01/2026 REFUND FROM AIRLINES
            TICKET CANCELLATION
            180.00 CR
            12/01/2026 GYM MEMBERSHIP (35.00)
        """.trimIndent()

        val result = PdfTextStatementParser.parseExtractedPageText(page, "USD")

        assertTrue(result.isConfident)
        assertEquals(2, result.expenses.size)
        assertEquals(1, result.credits.size)

        assertEquals(4599L, result.expenses[0].amountMinor)
        assertTrue(result.expenses[0].note.contains("AMZN MKTP", ignoreCase = true))
        assertEquals(3500L, result.expenses[1].amountMinor)
        assertEquals(18_000L, result.credits[0].amountMinor)
    }

    @Test
    fun parseExtractedPageText_triggersAiFallbackWhenDateRowsAreUnparseable() {
        val weirdLayout = """
            10 Jan 2026 Mysterious entry without decimals or currency
            11 Jan 2026 Another weird row with missing amount
            12 Jan 2026 Third strange row
        """.trimIndent()

        val result = PdfTextStatementParser.parseExtractedPageText(weirdLayout, "USD")

        assertFalse(result.isConfident)
        assertFalse(result.isLikelyNonTransactionPage)
        assertEquals(0, result.parsedLineCount)
    }

    @Test
    fun parseExtractedPageText_detectsCoverOrTermsPage() {
        val terms = """
            Important Information About Your Account
            Please keep this statement for your records.
            If you spot an error, contact customer support within sixty days.
        """.trimIndent()

        val result = PdfTextStatementParser.parseExtractedPageText(terms, "USD")

        assertFalse(result.isConfident)
        assertTrue(result.isLikelyNonTransactionPage)
    }

    @Test
    fun splitTextForAiAndHalf_splitCleanlyOnLineBoundaries() {
        val lines = (1..20).joinToString("\n") { "15 Jan 2026  MERCHANT NUMBER $it   10.00   500.00" }
        val chunks = PdfTextStatementParser.splitTextForAi(lines, maxChars = 500)
        assertTrue(chunks.size >= 2)
        chunks.forEach { assertTrue(it.length <= 500) }
        assertEquals(20, chunks.sumOf { it.lines().size })

        val pair = PdfTextStatementParser.splitTextInHalf(lines)
        assertNotNull(pair)
        assertTrue(pair!!.first.isNotBlank())
        assertTrue(pair.second.isNotBlank())
    }

    @Test
    fun extractStatementTotals_readsCombinedAndSeparateSummaryLines() {
        val combinedPage = """
            Statement Summary
            Total Debits: $1,245.67   Total Credits: $3,500.00
        """.trimIndent()
        val combined = PdfTextStatementParser.extractStatementTotals(listOf(combinedPage), "USD")
        assertEquals(124_567L, combined.totalDebitsMinor)
        assertEquals(350_000L, combined.totalCreditsMinor)

        val separatePages = listOf(
            "Opening Balance: ₦50,000.00",
            "Total Withdrawals: ₦18,250.50\nTotal Lodgements: ₦95,000.00\nClosing Balance: ₦126,749.50",
        )
        val separate = PdfTextStatementParser.extractStatementTotals(separatePages, "NGN")
        assertEquals(1_825_050L, separate.totalDebitsMinor)
        assertEquals(9_500_000L, separate.totalCreditsMinor)
    }

    @Test
    fun extractStatementTotals_returnsNullWhenAbsent() {
        val page = "01/02/2026 COFFEE SHOP 4.50 995.50"
        val result = PdfTextStatementParser.extractStatementTotals(listOf(page), "USD")
        assertEquals(null, result.totalDebitsMinor)
        assertEquals(null, result.totalCreditsMinor)
    }
}

