package com.revyu.app.core.util

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import com.revyu.app.data.local.entities.ReviewerFontStyle
import com.revyu.app.data.local.entities.ReviewerMargins
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Locale

// ---------------------------------------------------------------------------------------------
// Parsed reviewer model (private to the PDF code; parsed with org.json so it never breaks when the
// network DTOs change, and one bad block can never crash the whole PDF).
// ---------------------------------------------------------------------------------------------

internal sealed interface PdfBlock {
    data class Paragraph(val text: String) : PdfBlock
    data class SubHeading(val text: String) : PdfBlock
    data class Bullets(val items: List<String>, val numbered: Boolean) : PdfBlock
    data class Definition(val term: String, val text: String) : PdfBlock
    data class Callout(val kind: CalloutKind, val text: String) : PdfBlock
    data class Box(val lines: List<String>) : PdfBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : PdfBlock
    data class Formula(val text: String) : PdfBlock
}

internal data class PdfSection(val heading: String, val blocks: List<PdfBlock>)
internal data class PdfTerm(val term: String, val meaning: String)
internal data class PdfReviewerDoc(
    val title: String,
    val overview: String,
    val sections: List<PdfSection>,
    val glossary: List<PdfTerm>,
    val cheatSheet: List<String>
)

internal object ReviewerJsonParser {

    /** Returns null when the JSON is invalid or has nothing to print, so the caller can fall back to plain text. */
    fun parse(raw: String): PdfReviewerDoc? {
        val root = try {
            JSONObject(raw)
        } catch (e: JSONException) {
            return null
        }
        val sections = root.optJSONArray("sections").objects().mapNotNull { section ->
            val blocks = section.optJSONArray("blocks").objects().mapNotNull(::parseBlock)
            val heading = section.str("heading")
            if (heading.isBlank() && blocks.isEmpty()) null else PdfSection(heading, blocks)
        }
        val glossary = root.optJSONArray("glossary").objects().mapNotNull { entry ->
            val term = entry.str("term")
            val meaning = entry.str("meaning")
            if (term.isBlank() || meaning.isBlank()) null else PdfTerm(term, meaning)
        }
        val cheatSheet = root.optJSONArray("cheatSheet").strings()
            .map { ReviewerPdfRules.typographic(ReviewerPdfRules.cleanListItem(it)) }
            .filter { it.isNotBlank() }
        val doc = PdfReviewerDoc(
            title = root.str("title"),
            overview = root.str("overview"),
            sections = sections,
            glossary = glossary,
            cheatSheet = cheatSheet
        )
        return if (doc.sections.isEmpty() && doc.overview.isBlank()) null else doc
    }

    private fun parseBlock(block: JSONObject): PdfBlock? {
        val text = block.str("text")
        val items = block.optJSONArray("items").strings()
            .map { ReviewerPdfRules.typographic(ReviewerPdfRules.cleanListItem(it)) }
            .filter { it.isNotBlank() }
        return when (block.str("type").uppercase(Locale.ROOT)) {
            "PARAGRAPH" -> text.takeIf { it.isNotBlank() }?.let { PdfBlock.Paragraph(it) }
            "SUBHEADING" -> text.takeIf { it.isNotBlank() }?.let { PdfBlock.SubHeading(it) }
            "BULLETS" -> items.takeIf { it.isNotEmpty() }?.let { PdfBlock.Bullets(it, numbered = false) }
                ?: text.takeIf { it.isNotBlank() }?.let { PdfBlock.Paragraph(it) }
            "STEPS" -> items.takeIf { it.isNotEmpty() }?.let { PdfBlock.Bullets(it, numbered = true) }
                ?: text.takeIf { it.isNotBlank() }?.let { PdfBlock.Paragraph(it) }
            "BOX" -> {
                val lines = items.ifEmpty { text.lines().map(ReviewerPdfRules::cleanListItem).filter { it.isNotBlank() } }
                lines.takeIf { it.isNotEmpty() }?.let { PdfBlock.Box(it) }
            }
            "DEFINITION" -> {
                val term = block.str("term")
                when {
                    text.isBlank() -> null
                    term.isBlank() -> PdfBlock.Paragraph(text)
                    else -> PdfBlock.Definition(term, text)
                }
            }
            "CALLOUT" -> text.takeIf { it.isNotBlank() }?.let { PdfBlock.Callout(ReviewerPdfRules.calloutKind(block.str("kind")), it) }
            "TABLE" -> {
                val headers = block.optJSONArray("headers").strings().map { ReviewerPdfRules.typographic(ReviewerPdfRules.cleanText(it)) }
                val rows = block.optJSONArray("rows").arrays()
                    .map { row -> row.strings().map { ReviewerPdfRules.typographic(ReviewerPdfRules.cleanText(it)) } }
                    .filter { row -> row.any { it.isNotBlank() } }
                if (headers.none { it.isNotBlank() } && rows.isEmpty()) null else PdfBlock.Table(headers, rows)
            }
            "FORMULA" -> block.strRaw("text").takeIf { it.isNotBlank() }?.let { PdfBlock.Formula(it) }
            else -> when {
                items.isNotEmpty() -> PdfBlock.Bullets(items, numbered = false)
                text.isNotBlank() -> PdfBlock.Paragraph(text)
                else -> null
            }
        }
    }

    // org.json returns the string "null" for JSON null, so check isNull first.
    private fun JSONObject.strRaw(key: String): String =
        if (isNull(key)) "" else ReviewerPdfRules.cleanText(optString(key, ""))

    private fun JSONObject.str(key: String): String = ReviewerPdfRules.typographic(strRaw(key))

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun JSONArray?.arrays(): List<JSONArray> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONArray(it) }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).map { if (isNull(it)) "" else optString(it, "") }
}

// ---------------------------------------------------------------------------------------------
// Layout + drawing. Look: centered title + topic line, numbered section headings with a rule,
// "Term \u2014 meaning" paragraphs, dark-header zebra tables, bordered boxes, a thin divider between
// columns, and "Title \u2014 Page X of Y" in the footer.
// ---------------------------------------------------------------------------------------------

/** One measured, drawable thing placed inside a column. */
private data class Piece(
    val height: Float,
    val spaceAfter: Float = 0f,
    val keepWithNext: Boolean = false,
    val keepMin: Float = height,
    val draw: (canvas: Canvas, x: Float, y: Float) -> Unit
)

private class HeaderBlock(val height: Float, val draw: (canvas: Canvas) -> Unit)

internal class StructuredReviewerPdf(
    private val doc: PdfReviewerDoc,
    @Suppress("unused") private val subjectName: String,
    private val studySetTitle: String,
    private val sourceLabel: String?,
    columns: Int,
    fontStyle: ReviewerFontStyle,
    fontSizeSp: Int,
    margins: ReviewerMargins
) {
    // A4 at ~150 dpi, same as the plain-text renderer.
    private val pageWidth = 1240
    private val pageHeight = 1754
    private val marginPx = when (margins) {
        ReviewerMargins.COMPACT -> 44f
        ReviewerMargins.NORMAL -> 72f
        ReviewerMargins.SPACIOUS -> 108f
    }
    private val gutter = 36f
    private val columnCount = columns.coerceIn(1, 4)
    private val contentWidth = pageWidth - 2 * marginPx
    private val columnWidth = (contentWidth - gutter * (columnCount - 1)) / columnCount
    private val bottom = pageHeight - marginPx - 18f
    private val otherPageTop = marginPx
    private val maxColumnHeight = bottom - otherPageTop

    // PDFs are printed, so these are fixed print colors rather than theme colors.
    private val ink = Color.rgb(0x1B, 0x2A, 0x4A)
    private val gray = Color.rgb(0x5A, 0x64, 0x78)
    private val hairline = Color.rgb(0xC9, 0xCE, 0xD8)
    private val boxFill = Color.rgb(0xF3, 0xF4, 0xF7)
    private val zebra = Color.rgb(0xF1, 0xF2, 0xF5)

    private val baseTypeface: Typeface = when (fontStyle) {
        ReviewerFontStyle.SERIF -> Typeface.SERIF
        ReviewerFontStyle.SANS -> Typeface.SANS_SERIF
        ReviewerFontStyle.MONO -> Typeface.MONOSPACE
    }
    private val bodySize = fontSizeSp.toFloat().coerceIn(10f, 22f) * 1.4f

    private fun textPaint(size: Float, bold: Boolean = false, color: Int = ink, mono: Boolean = false): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = when {
                mono -> Typeface.MONOSPACE
                bold -> Typeface.create(baseTypeface, Typeface.BOLD)
                else -> baseTypeface
            }
            textSize = size
            this.color = color
        }

    private fun fillPaint(color: Int): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }

    private fun strokePaint(color: Int, width: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = width
            this.color = color
        }

    private val bodyPaint = textPaint(bodySize)
    private val boldBodyPaint = textPaint(bodySize, bold = true)
    private val smallBodyPaint = textPaint(bodySize * 0.92f)
    private val headingPaint = textPaint(bodySize * 1.28f, bold = true)
    private val titlePaint = textPaint(bodySize * 1.85f, bold = true)
    private val subtitlePaint = textPaint(bodySize * 0.88f)
    private val footerPaint = textPaint(bodySize * 0.72f, color = gray)
    private val formulaPaint = textPaint(bodySize * 0.95f, mono = true)
    private val tableHeadPaint = textPaint(bodySize * 0.82f, bold = true, color = Color.WHITE)
    private val tableCellPaint = textPaint(bodySize * 0.82f)
    private val cellLinePaint = strokePaint(hairline, 1.2f)
    private val dividerPaint = strokePaint(hairline, 1.5f)

    private fun docTitle(): String = doc.title.ifBlank { studySetTitle }

    /** Builds the finished PdfDocument. The caller writes it to disk and closes it. */
    fun build(): PdfDocument {
        val header = buildHeader()
        val pieces = buildPieces()
        val flowItems = pieces.map { FlowItem(it.height, it.spaceAfter, it.keepWithNext, it.keepMin) }
        val firstTop = marginPx + header.height + 22f
        val slots = ReviewerFlow.flow(
            flowItems,
            FlowGeometry(
                columnCount = columnCount,
                firstPageTop = firstTop,
                otherPageTop = otherPageTop,
                bottom = bottom
            )
        )
        val totalPages = ReviewerFlow.pageCount(slots)
        val byPage = slots.indices.groupBy { slots[it].page }

        val document = PdfDocument()
        try {
            for (page in 0 until totalPages) {
                val pdfPage = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, page + 1).create())
                val canvas = pdfPage.canvas
                val onPage = byPage[page].orEmpty()
                if (page == 0) {
                    canvas.save()
                    canvas.translate(marginPx, marginPx)
                    header.draw(canvas)
                    canvas.restore()
                }
                // Thin divider between columns, only where the next column actually has content on this page.
                val lastColumnUsed = onPage.maxOfOrNull { slots[it].column } ?: 0
                val dividerTop = (if (page == 0) firstTop else otherPageTop) - 4f
                for (gap in 0 until lastColumnUsed) {
                    val dx = marginPx + (gap + 1) * columnWidth + gap * gutter + gutter / 2f
                    canvas.drawLine(dx, dividerTop, dx, bottom, dividerPaint)
                }
                for (index in onPage) {
                    val slot = slots[index]
                    val x = marginPx + slot.column * (columnWidth + gutter)
                    canvas.save()
                    canvas.clipRect(x - 3f, slot.y - 3f, x + columnWidth + 3f, bottom + 3f)
                    pieces[index].draw(canvas, x, slot.y)
                    canvas.restore()
                }
                drawFooter(canvas, page + 1, totalPages)
                document.finishPage(pdfPage)
            }
        } catch (e: Exception) {
            document.close()
            throw e
        }
        return document
    }

    private fun drawFooter(canvas: Canvas, page: Int, total: Int) {
        val baseline = pageHeight - maxOf(marginPx * 0.45f, 28f)
        val label = "${docTitle()} \u2014 Page $page of $total"
        val fitted = TextUtils.ellipsize(label, footerPaint, contentWidth, TextUtils.TruncateAt.END).toString()
        canvas.drawText(fitted, pageWidth / 2f - footerPaint.measureText(fitted) / 2f, baseline, footerPaint)
    }

    // ---- page-1 header: centered title, topic line, heavy rule ------------------------------

    private fun buildHeader(): HeaderBlock {
        val titleLayout = layoutOf(docTitle(), titlePaint, contentWidth, maxHeight = 300f, align = Layout.Alignment.ALIGN_CENTER)
        val topics = doc.sections.map { it.heading }
            .filter { it.isNotBlank() && !ReviewerPdfRules.isSummaryHeading(it) }
            .joinToString("  \u2022  ")
        val subtitleLayout = topics.takeIf { it.isNotBlank() }?.let {
            layoutOf(it, subtitlePaint, contentWidth, maxHeight = subtitlePaint.fontSpacing * 4f, align = Layout.Alignment.ALIGN_CENTER)
        }
        val subtitleGap = 8f
        val ruleGap = 14f
        val ruleThickness = 3f
        val total = titleLayout.height + (subtitleLayout?.let { subtitleGap + it.height } ?: 0f) + ruleGap + ruleThickness
        val rule = fillPaint(ink)
        return HeaderBlock(total) { canvas ->
            drawLayout(canvas, titleLayout, 0f, 0f)
            var y = titleLayout.height.toFloat()
            if (subtitleLayout != null) {
                drawLayout(canvas, subtitleLayout, 0f, y + subtitleGap)
                y += subtitleGap + subtitleLayout.height
            }
            canvas.drawRect(0f, y + ruleGap, contentWidth, y + ruleGap + ruleThickness, rule)
        }
    }

    // ---- turning the reviewer into pieces ---------------------------------------------------

    private fun buildPieces(): List<Piece> {
        val pieces = ArrayList<Piece>()
        if (doc.overview.isNotBlank()) pieces += paragraph(doc.overview)

        doc.sections.forEachIndexed { index, section ->
            val sectionPieces = ArrayList<Piece>()
            if (section.heading.isNotBlank()) sectionPieces += heading("${index + 1}. ${section.heading}")
            section.blocks.forEach { sectionPieces += piecesFor(it) }
            // A little extra air between sections.
            if (sectionPieces.isNotEmpty()) {
                val last = sectionPieces.last()
                sectionPieces[sectionPieces.lastIndex] = last.copy(spaceAfter = maxOf(last.spaceAfter, bodySize * 1.1f))
            }
            pieces += sectionPieces
        }
        if (doc.cheatSheet.isNotEmpty()) {
            pieces += heading("Cheat Sheet")
            pieces += boxPiece(leadStyled(doc.cheatSheet.map { "\u2022 $it" }))
        }
        if (doc.glossary.isNotEmpty()) {
            pieces += heading("Glossary")
            doc.glossary.forEach { pieces += definition(it.term, it.meaning, smallBodyPaint, spaceAfter = bodySize * 0.3f) }
        }
        return pieces
    }

    private fun piecesFor(block: PdfBlock): List<Piece> = when (block) {
        is PdfBlock.Paragraph -> listOf(paragraph(block.text))
        is PdfBlock.SubHeading -> listOf(subHeading(block.text))
        is PdfBlock.Bullets -> bulletPieces(block)
        is PdfBlock.Definition -> listOf(definition(block.term, block.text, bodyPaint, spaceAfter = bodySize * 0.32f))
        is PdfBlock.Callout -> listOf(callout(block))
        is PdfBlock.Box -> listOf(boxPiece(leadStyled(block.lines)))
        is PdfBlock.Table -> tablePieces(block)
        is PdfBlock.Formula -> listOf(formula(block.text))
    }

    private fun heading(title: String): Piece {
        val layout = layoutOf(title, headingPaint, columnWidth, maxHeight = maxColumnHeight * 0.5f)
        val ruleOffset = layout.height + 5f
        val rule = fillPaint(ink)
        return Piece(height = ruleOffset + 2.5f, spaceAfter = 10f, keepWithNext = true) { canvas, x, y ->
            drawLayout(canvas, layout, x, y)
            canvas.drawRect(x, y + ruleOffset, x + columnWidth, y + ruleOffset + 2.5f, rule)
        }
    }

    private fun subHeading(text: String): Piece {
        val styled = SpannableStringBuilder(text)
        styled.setSpan(StyleSpan(Typeface.BOLD), 0, styled.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        styled.setSpan(UnderlineSpan(), 0, styled.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val layout = layoutOf(styled, bodyPaint, columnWidth, maxHeight = maxColumnHeight * 0.4f)
        return Piece(height = layout.height.toFloat(), spaceAfter = bodySize * 0.28f, keepWithNext = true) { canvas, x, y ->
            drawLayout(canvas, layout, x, y)
        }
    }

    private fun paragraph(text: String): Piece {
        val layout = layoutOf(text, bodyPaint, columnWidth, maxHeight = maxColumnHeight)
        return Piece(
            height = layout.height.toFloat(),
            spaceAfter = bodySize * 0.5f,
            keepMin = firstLinesHeight(layout, 2)
        ) { canvas, x, y -> drawLayout(canvas, layout, x, y) }
    }

    /** Bold lead-in ("Division of Work") followed by the plain rest (" \u2014 specialization..."). */
    private fun withBoldLead(text: String): SpannableStringBuilder {
        val sb = SpannableStringBuilder()
        val split = ReviewerPdfRules.splitLeadIn(text)
        if (split == null) {
            sb.append(text)
        } else {
            sb.append(split.first)
            sb.setSpan(StyleSpan(Typeface.BOLD), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.append(split.second)
        }
        return sb
    }

    private fun leadStyled(lines: List<String>): SpannableStringBuilder {
        val sb = SpannableStringBuilder()
        lines.forEachIndexed { i, line ->
            if (i > 0) sb.append('\n')
            sb.append(withBoldLead(line))
        }
        return sb
    }

    private fun bulletPieces(block: PdfBlock.Bullets): List<Piece> {
        val indent = if (block.numbered) bodyPaint.measureText("00.") + 10f else 26f
        return block.items.mapIndexed { index, item ->
            val styled = withBoldLead(item)
            val hasLead = ReviewerPdfRules.splitLeadIn(item) != null
            val layout = layoutOf(styled, bodyPaint, columnWidth - indent, maxHeight = maxColumnHeight)
            val isLast = index == block.items.lastIndex
            val marker = if (block.numbered) "${index + 1}." else "\u2022"
            Piece(
                height = layout.height.toFloat(),
                spaceAfter = if (isLast) bodySize * 0.5f else bodySize * 0.2f,
                keepMin = firstLinesHeight(layout, 2)
            ) { canvas, x, y ->
                val markerPaint = if (block.numbered && hasLead) boldBodyPaint else bodyPaint
                canvas.drawText(marker, x + (if (block.numbered) 0f else 6f), y + layout.getLineBaseline(0), markerPaint)
                drawLayout(canvas, layout, x + indent, y)
            }
        }
    }

    private fun definition(term: String, meaning: String, paint: TextPaint, spaceAfter: Float): Piece {
        val label = "$term \u2014 "
        val text = SpannableStringBuilder(label).append(meaning)
        text.setSpan(StyleSpan(Typeface.BOLD), 0, term.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val layout = layoutOf(text, paint, columnWidth, maxHeight = maxColumnHeight)
        return Piece(
            height = layout.height.toFloat(),
            spaceAfter = spaceAfter,
            keepMin = firstLinesHeight(layout, 2)
        ) { canvas, x, y -> drawLayout(canvas, layout, x, y) }
    }

    /** Bordered gray box used for callouts, flow boxes and the cheat sheet. Never taller than one column. */
    private fun boxPiece(content: CharSequence): Piece {
        val pad = 12f
        val layout = layoutOf(content, bodyPaint, columnWidth - 2 * pad, maxHeight = maxColumnHeight - 2 * pad)
        val height = layout.height + 2 * pad
        val fill = fillPaint(boxFill)
        val border = strokePaint(gray, 2f)
        return Piece(height = height, spaceAfter = bodySize * 0.7f) { canvas, x, y ->
            canvas.drawRoundRect(x, y, x + columnWidth, y + height, 6f, 6f, fill)
            canvas.drawRoundRect(x, y, x + columnWidth, y + height, 6f, 6f, border)
            drawLayout(canvas, layout, x + pad, y + pad)
        }
    }

    private fun callout(block: PdfBlock.Callout): Piece {
        val content = SpannableStringBuilder()
        if (block.kind == CalloutKind.EXAMPLE) {
            content.append(withBoldLead(block.text))
        } else {
            val prefix = block.kind.label.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() } + ": "
            content.append(prefix)
            content.setSpan(StyleSpan(Typeface.BOLD), 0, prefix.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            content.append(block.text)
        }
        return boxPiece(content)
    }

    private fun formula(text: String): Piece {
        val pad = 10f
        val layout = layoutOf(text, formulaPaint, columnWidth - 2 * pad, maxHeight = maxColumnHeight - 2 * pad)
        val height = layout.height + 2 * pad
        val band = fillPaint(Color.rgb(0xEE, 0xEF, 0xF2))
        return Piece(height = height, spaceAfter = bodySize * 0.6f) { canvas, x, y ->
            canvas.drawRoundRect(x, y, x + columnWidth, y + height, 6f, 6f, band)
            drawLayout(canvas, layout, x + pad, y + pad)
        }
    }

    // ---- tables ---------------------------------------------------------------------------

    private fun tablePieces(table: PdfBlock.Table): List<Piece> {
        val tableColumns = maxOf(table.headers.size, table.rows.maxOfOrNull { it.size } ?: 0)
        if (tableColumns == 0) return emptyList()
        return if (ReviewerPdfRules.useTableGrid(columnWidth, tableColumns)) {
            gridTable(table, tableColumns)
        } else {
            table.rows.map { row -> tableRowAsLines(table.headers, row) }
        }
    }

    /** Narrow columns: every row becomes "Header: value" lines so nothing overflows. */
    private fun tableRowAsLines(headers: List<String>, row: List<String>): Piece {
        val pairs = ReviewerPdfRules.tableRowAsPairs(headers, row)
        val text = SpannableStringBuilder()
        pairs.forEachIndexed { i, (header, value) ->
            if (i > 0) text.append('\n')
            val start = text.length
            text.append(header).append(": ")
            text.setSpan(StyleSpan(Typeface.BOLD), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.append(value)
        }
        if (text.isEmpty()) text.append(" ")
        val layout = layoutOf(text, tableCellPaint, columnWidth, maxHeight = maxColumnHeight)
        return Piece(height = layout.height.toFloat(), spaceAfter = bodySize * 0.5f) { canvas, x, y ->
            drawLayout(canvas, layout, x, y)
        }
    }

    /** Dark header row with white text, light zebra rows, thin cell lines (like the sample reviewer). */
    private fun gridTable(table: PdfBlock.Table, tableColumns: Int): List<Piece> {
        val cellPad = 8f
        val colWidth = columnWidth / tableColumns
        val hasHeader = table.headers.any { it.isNotBlank() }

        fun cell(text: String?, paint: TextPaint) =
            layoutOf(text?.takeIf { it.isNotBlank() } ?: " ", paint, colWidth - 2 * cellPad, maxHeight = maxColumnHeight / 2)

        val headerLayouts = if (hasHeader) List(tableColumns) { c -> cell(table.headers.getOrNull(c), tableHeadPaint) } else emptyList()
        val headerHeight = if (hasHeader) headerLayouts.maxOf { it.height } + 2 * cellPad else 0f
        val rowLayouts = table.rows.map { row -> List(tableColumns) { c -> cell(row.getOrNull(c), tableCellPaint) } }
        val rowHeights = rowLayouts.map { cells -> cells.maxOf { it.height } + 2 * cellPad }

        val headerFill = fillPaint(ink)
        val zebraFill = fillPaint(zebra)
        val chunks = ReviewerPdfRules.chunkRowsByHeight(rowHeights, headerHeight, maxColumnHeight)
        val result = ArrayList<Piece>()
        for (range in chunks) {
            val rowsHeight = range.sumOf { rowHeights[it].toDouble() }.toFloat()
            val totalHeight = headerHeight + rowsHeight
            val isLastChunk = range.last == rowHeights.lastIndex
            result += Piece(height = totalHeight, spaceAfter = if (isLastChunk) bodySize * 0.7f else 0f) { canvas, x, y ->
                var cursor = y
                if (hasHeader) {
                    canvas.drawRect(x, cursor, x + columnWidth, cursor + headerHeight, headerFill)
                    headerLayouts.forEachIndexed { c, layout -> drawLayout(canvas, layout, x + c * colWidth + cellPad, cursor + cellPad) }
                    cursor += headerHeight
                }
                for (r in range) {
                    if (r % 2 == 1) canvas.drawRect(x, cursor, x + columnWidth, cursor + rowHeights[r], zebraFill)
                    rowLayouts[r].forEachIndexed { c, layout -> drawLayout(canvas, layout, x + c * colWidth + cellPad, cursor + cellPad) }
                    cursor += rowHeights[r]
                    canvas.drawLine(x, cursor, x + columnWidth, cursor, cellLinePaint)
                }
                for (c in 0..tableColumns) {
                    val lx = x + c * colWidth
                    canvas.drawLine(lx, y, lx, cursor, cellLinePaint)
                }
            }
        }
        return result
    }

    // ---- text helpers ---------------------------------------------------------------------

    /** Wraps [text] to [width]; if it would be taller than [maxHeight] it is cut with an ellipsis. */
    private fun layoutOf(
        text: CharSequence,
        paint: TextPaint,
        width: Float,
        maxHeight: Float? = null,
        align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): StaticLayout {
        val safeText: CharSequence = if (text.isEmpty()) " " else text
        val w = width.toInt().coerceAtLeast(40)
        fun build(maxLines: Int): StaticLayout =
            StaticLayout.Builder.obtain(safeText, 0, safeText.length, paint, w)
                .setAlignment(align)
                .setLineSpacing(0f, 1.16f)
                .setIncludePad(false)
                .setMaxLines(maxLines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()

        val full = build(Int.MAX_VALUE)
        if (maxHeight == null || full.height <= maxHeight || full.lineCount == 0) return full
        val lineHeight = full.height.toFloat() / full.lineCount
        return build((maxHeight / lineHeight).toInt().coerceAtLeast(1))
    }

    private fun firstLinesHeight(layout: StaticLayout, lines: Int): Float {
        if (layout.lineCount == 0) return layout.height.toFloat()
        return layout.getLineBottom(minOf(lines, layout.lineCount) - 1).toFloat()
    }

    private fun drawLayout(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }
}
