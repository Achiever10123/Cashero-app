package org.cashero.ai.domain

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream

object PdfExportUtils {

    private const val PAGE_WIDTH = 595 // A4 width in points
    private const val PAGE_HEIGHT = 842 // A4 height in points
    private const val MARGIN = 40f

    fun generateMonthlySummaryPdf(
        context: Context,
        workspace: WorkspaceData,
        settings: UserSettings,
        monthKey: String,
    ): File {
        val curr = settings.currency
        val exps = FinanceEngine.monthExpenses(workspace, monthKey)
        val totalSpent = exps.sumOf { it.amountMinor }
        val income = FinanceEngine.monthIncomeMinor(workspace, monthKey)
        val saved = income - totalSpent
        val health = FinanceEngine.computeFinancialHealthResult(exps, income)
        val healthText = health.score?.let { "$it/100 (${health.label})" } ?: "Needs income"
        val byCategory = exps.groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
            .entries.sortedByDescending { it.value }

        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = doc.startPage(pageInfo)
        val c = page.canvas

        val brand = Color.parseColor("#0B3A2D")
        val accent = Color.parseColor("#18A979")
        val textDark = Color.parseColor("#11211C")
        val textMuted = Color.parseColor("#5C736B")
        val surface = Color.parseColor("#F1F7F4")
        val barTrack = Color.parseColor("#DCEAE4")
        val red = Color.parseColor("#C93A3A")

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Header Banner
        paint.color = brand
        c.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 112f, paint)
        paint.color = Color.WHITE
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 24f
        c.drawText("Cashero AI", MARGIN, 52f, paint)
        paint.typeface = Typeface.DEFAULT
        paint.textSize = 13f
        paint.color = Color.parseColor("#BFEAD9")
        c.drawText("Monthly Financial Summary · ${MoneyUtils.monthLabel(monthKey)}", MARGIN, 76f, paint)
        paint.textSize = 10f
        c.drawText("Generated ${MoneyUtils.todayIso()} · Currency: $curr", MARGIN, 94f, paint)

        var y = 140f

        // 4 KPI Cards Row
        val cardGap = 12f
        val cardW = (PAGE_WIDTH - MARGIN * 2 - cardGap * 3) / 4f
        val cardH = 68f
        val cards = listOf(
            Triple("INCOME", MoneyUtils.formatMinor(income, curr), accent),
            Triple("SPENT", MoneyUtils.formatMinor(totalSpent, curr), textDark),
            Triple("NET SAVED", MoneyUtils.formatMinor(saved, curr), if (saved >= 0) accent else red),
            Triple("HEALTH", healthText, accent),
        )
        cards.forEachIndexed { idx, (label, value, color) ->
            val left = MARGIN + idx * (cardW + cardGap)
            paint.color = surface
            c.drawRoundRect(RectF(left, y, left + cardW, y + cardH), 10f, 10f, paint)
            paint.color = textMuted
            paint.textSize = 9f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            c.drawText(label, left + 10f, y + 22f, paint)
            paint.color = color
            paint.textSize = if (idx == 3) 12f else 13f
            c.drawText(value.take(18), left + 10f, y + 48f, paint)
        }
        y += cardH + 24f

        // Budget Status
        settings.monthlyBudgetMinor?.let { budget ->
            if (budget > 0L) {
                val pct = ((totalSpent.toDouble() / budget.toDouble()) * 100.0).toInt()
                val rem = budget - totalSpent
                paint.color = textDark
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 13f
                c.drawText("Monthly Budget", MARGIN, y, paint)
                y += 16f
                paint.color = textMuted
                paint.typeface = Typeface.DEFAULT
                paint.textSize = 11f
                val budgetLine = if (rem >= 0) {
                    "${MoneyUtils.formatMinor(totalSpent, curr)} of ${MoneyUtils.formatMinor(budget, curr)} ($pct%) · ${MoneyUtils.formatMinor(rem, curr)} left"
                } else {
                    "${MoneyUtils.formatMinor(totalSpent, curr)} of ${MoneyUtils.formatMinor(budget, curr)} ($pct%) · ${MoneyUtils.formatMinor(-rem, curr)} over"
                }
                c.drawText(budgetLine, MARGIN, y, paint)
                y += 10f
                paint.color = barTrack
                val fullBarW = PAGE_WIDTH - MARGIN * 2
                c.drawRoundRect(RectF(MARGIN, y, MARGIN + fullBarW, y + 10f), 5f, 5f, paint)
                paint.color = if (pct > 100) red else accent
                val fillW = fullBarW * (pct.coerceIn(0, 100) / 100f)
                c.drawRoundRect(RectF(MARGIN, y, MARGIN + fillW, y + 10f), 5f, 5f, paint)
                y += 30f
            }
        }

        // Category Breakdown
        paint.color = textDark
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 13f
        c.drawText("Spending by Category", MARGIN, y, paint)
        y += 18f

        if (byCategory.isEmpty()) {
            paint.color = textMuted
            paint.typeface = Typeface.DEFAULT
            paint.textSize = 11f
            c.drawText("No spending recorded for this month.", MARGIN, y, paint)
            y += 22f
        } else {
            val maxCat = byCategory.maxOf { it.value }.coerceAtLeast(1L)
            byCategory.take(8).forEach { (cat, amt) ->
                val share = if (totalSpent > 0) ((amt.toDouble() / totalSpent.toDouble()) * 100).toInt() else 0
                val limit = settings.categoryBudgets[cat]
                paint.color = textDark
                paint.typeface = Typeface.DEFAULT
                paint.textSize = 10.5f
                c.drawText(cat, MARGIN, y, paint)

                val rightText = buildString {
                    append(MoneyUtils.formatMinor(amt, curr))
                    append(" ($share%)")
                    if (limit != null && limit > 0L) append(" · limit ${MoneyUtils.formatMinor(limit, curr)}")
                }
                paint.color = textMuted
                val tw = paint.measureText(rightText)
                c.drawText(rightText, PAGE_WIDTH - MARGIN - tw, y, paint)
                y += 6f

                val fullW = PAGE_WIDTH - MARGIN * 2
                paint.color = barTrack
                c.drawRoundRect(RectF(MARGIN, y, MARGIN + fullW, y + 7f), 3.5f, 3.5f, paint)
                paint.color = if (limit != null && amt > limit) red else accent
                c.drawRoundRect(RectF(MARGIN, y, MARGIN + fullW * (amt.toFloat() / maxCat.toFloat()).coerceIn(0.02f, 1f), y + 7f), 3.5f, 3.5f, paint)
                y += 22f
            }
        }

        // Top Transactions
        y += 10f
        paint.color = textDark
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 13f
        c.drawText("Top Expenses", MARGIN, y, paint)
        y += 18f

        exps.sortedByDescending { it.amountMinor }.take(8).forEach { tx ->
            if (y > PAGE_HEIGHT - 80f) return@forEach
            paint.color = textDark
            paint.typeface = Typeface.DEFAULT
            paint.textSize = 10.5f
            val label = "${tx.date} · ${tx.note.ifBlank { tx.category }}".take(54)
            c.drawText(label, MARGIN, y, paint)
            val amtText = MoneyUtils.formatMinor(tx.amountMinor, tx.currency)
            val tw = paint.measureText(amtText)
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            c.drawText(amtText, PAGE_WIDTH - MARGIN - tw, y, paint)
            y += 18f
        }

        // Footer
        paint.color = textMuted
        paint.typeface = Typeface.DEFAULT
        paint.textSize = 9f
        c.drawText("Cashero AI · Personal & Freelancer Finance", MARGIN, PAGE_HEIGHT - 24f, paint)

        doc.finishPage(page)
        val outFile = exportFile(context, "cashero-report-$monthKey.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun generateInvoicePdf(
        context: Context,
        invoice: Invoice,
        client: Client?,
        project: Project?,
        settings: UserSettings? = null,
    ): File {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = doc.startPage(pageInfo)
        val c: Canvas = page.canvas

        val brand = Color.parseColor("#0B3A2D")
        val accent = Color.parseColor("#18A979")
        val textDark = Color.parseColor("#11211C")
        val textMuted = Color.parseColor("#5C736B")
        val surface = Color.parseColor("#F1F7F4")
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Header with optional custom business branding
        paint.color = brand
        c.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 118f, paint)
        paint.color = Color.WHITE
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 26f
        c.drawText("INVOICE", MARGIN, 52f, paint)
        paint.typeface = Typeface.DEFAULT
        paint.textSize = 11.5f
        paint.color = Color.parseColor("#BFEAD9")
        c.drawText("ID: #${invoice.id.take(8).uppercase()} · Status: ${invoice.status.uppercase()}", MARGIN, 76f, paint)

        val bizName = settings?.businessName?.trim().orEmpty()
        val bizEmail = settings?.businessEmail?.trim().orEmpty()
        val bizAddr = settings?.businessAddress?.trim().orEmpty()
        if (bizName.isNotBlank() || bizEmail.isNotBlank() || bizAddr.isNotBlank()) {
            val rightX = PAGE_WIDTH - MARGIN
            if (bizName.isNotBlank()) {
                paint.color = Color.WHITE
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 13f
                val t = bizName.take(32)
                c.drawText(t, rightX - paint.measureText(t), 48f, paint)
            }
            paint.color = Color.parseColor("#BFEAD9")
            paint.typeface = Typeface.DEFAULT
            paint.textSize = 9.5f
            if (bizEmail.isNotBlank()) {
                val t = bizEmail.take(40)
                c.drawText(t, rightX - paint.measureText(t), 66f, paint)
            }
            if (bizAddr.isNotBlank()) {
                val t = bizAddr.take(46)
                c.drawText(t, rightX - paint.measureText(t), 82f, paint)
            }
        }

        val balance = FinanceEngine.getInvoiceBalances(invoice)
        var y = 152f

        // Bill To & Dates
        paint.color = textMuted
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 10f
        c.drawText("BILL TO", MARGIN, y, paint)
        c.drawText("DATES", PAGE_WIDTH - 200f, y, paint)
        y += 18f

        paint.color = textDark
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 13f
        c.drawText(client?.name ?: "Client", MARGIN, y, paint)
        paint.typeface = Typeface.DEFAULT
        paint.textSize = 11f
        c.drawText("Issued: ${invoice.issuedDate}", PAGE_WIDTH - 200f, y, paint)
        y += 16f
        paint.color = textMuted
        if (!client?.email.isNullOrBlank()) {
            c.drawText(client?.email.orEmpty(), MARGIN, y, paint)
        }
        c.drawText("Due: ${invoice.dueDate}", PAGE_WIDTH - 200f, y, paint)
        if (project != null) {
            y += 16f
            c.drawText("Project: ${project.name}", MARGIN, y, paint)
        }
        y += 32f

        // Line items header
        paint.color = surface
        c.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 28f), 6f, 6f, paint)
        paint.color = textDark
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 11f
        c.drawText("Description", MARGIN + 12f, y + 18f, paint)
        val amtHdr = "Amount (${invoice.currency})"
        c.drawText(amtHdr, PAGE_WIDTH - MARGIN - 12f - paint.measureText(amtHdr), y + 18f, paint)
        y += 44f

        paint.typeface = Typeface.DEFAULT
        paint.textSize = 11f
        invoice.lineItems.forEach { item ->
            paint.color = textDark
            c.drawText(item.description.take(55), MARGIN + 12f, y, paint)
            val a = MoneyUtils.formatMinor(item.amountMinor, invoice.currency)
            c.drawText(a, PAGE_WIDTH - MARGIN - 12f - paint.measureText(a), y, paint)
            y += 22f
            paint.color = Color.parseColor("#E3EDE8")
            c.drawLine(MARGIN, y - 8f, PAGE_WIDTH - MARGIN, y - 8f, paint)
        }

        y += 18f
        val subtotal = invoice.lineItems.sumOf { it.amountMinor }
        fun drawTotalRow(label: String, amount: String, bold: Boolean = false, color: Int = textDark) {
            paint.color = if (bold) color else textMuted
            paint.typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
            paint.textSize = if (bold) 13f else 11f
            c.drawText(label, PAGE_WIDTH - 240f, y, paint)
            c.drawText(amount, PAGE_WIDTH - MARGIN - 12f - paint.measureText(amount), y, paint)
            y += if (bold) 24f else 18f
        }

        drawTotalRow("Subtotal", MoneyUtils.formatMinor(subtotal, invoice.currency))
        if (invoice.discountMinor > 0L) {
            drawTotalRow("Discount", "-${MoneyUtils.formatMinor(invoice.discountMinor, invoice.currency)}")
        }
        if (invoice.taxRate > 0.0) {
            val taxMinor = ((subtotal - invoice.discountMinor).coerceAtLeast(0L) * invoice.taxRate / 100.0).toLong()
            drawTotalRow("Tax (${invoice.taxRate}%)", MoneyUtils.formatMinor(taxMinor, invoice.currency))
        }
        drawTotalRow("Total", MoneyUtils.formatMinor(balance.totalMinor, invoice.currency), bold = true, color = brand)
        drawTotalRow("Paid", MoneyUtils.formatMinor(balance.paidMinor, invoice.currency), color = accent)
        drawTotalRow("Balance Due", MoneyUtils.formatMinor(balance.outstandingMinor, invoice.currency), bold = true, color = if (balance.outstandingMinor > 0) Color.parseColor("#C93A3A") else accent)

        val payDetails = settings?.paymentDetails?.trim().orEmpty()
        if (payDetails.isNotBlank() && y < PAGE_HEIGHT - 120f) {
            y += 26f
            paint.color = surface
            c.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 66f), 8f, 8f, paint)
            paint.color = brand
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 10f
            c.drawText("PAYMENT DETAILS", MARGIN + 14f, y + 20f, paint)
            paint.color = textDark
            paint.typeface = Typeface.DEFAULT
            paint.textSize = 10.5f
            val lines = payDetails.split("\n").take(2)
            lines.forEachIndexed { idx, line ->
                c.drawText(line.take(78), MARGIN + 14f, y + 38f + idx * 16f, paint)
            }
        }

        paint.color = textMuted
        paint.typeface = Typeface.DEFAULT
        paint.textSize = 9.5f
        val footerText = if (bizName.isNotBlank()) "Issued by $bizName · Thank you for your business." else "Generated with Cashero AI · Thank you for your business."
        c.drawText(footerText, MARGIN, PAGE_HEIGHT - 28f, paint)

        doc.finishPage(page)
        val outFile = exportFile(context, "cashero-invoice-${invoice.id.take(8)}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    private fun exportFile(context: Context, fileName: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        return File(dir, fileName)
    }
}
