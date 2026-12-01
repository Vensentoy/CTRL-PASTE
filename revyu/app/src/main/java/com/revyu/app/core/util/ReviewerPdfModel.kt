package com.revyu.app.core.util

/**
 * Pure layout helpers for the structured reviewer PDF.
 * No Android imports on purpose, so everything in here is unit-testable on the JVM.
 */

/** One measured thing to place in the columns (heading, paragraph, bullet, table chunk, ...). */
data class FlowItem(
    val height: Float,
    val spaceAfter: Float = 0f,
    /** A heading sets this so it never sits alone at the bottom of a column. */
    val keepWithNext: Boolean = false,
    /** How much of the NEXT item must also fit under a keep-with-next item (e.g. its first two lines). */
    val keepMinHeight: Float = height
)

data class FlowSlot(val page: Int, val column: Int, val y: Float)

data class FlowGeometry(
    val columnCount: Int,
    /** Y where columns start on page 0 (below the big header block). */
    val firstPageTop: Float,
    /** Y where columns start on pages 1+ (below the running header). */
    val otherPageTop: Float,
    /** Lowest Y content may reach on any page. */
    val bottom: Float
)

object ReviewerFlow {

    /**
     * Places [items] into columns, left to right, page after page.
     * An item that does not fit in the rest of a column moves to the next column.
     * An item taller than a whole column is still placed at the top of a column (the renderer clips it).
     */
    fun flow(items: List<FlowItem>, geometry: FlowGeometry): List<FlowSlot> {
        val columnCount = geometry.columnCount.coerceAtLeast(1)
        val slots = ArrayList<FlowSlot>(items.size)
        var page = 0
        var column = 0

        fun topOf(p: Int) = if (p == 0) geometry.firstPageTop else geometry.otherPageTop

        var y = topOf(0)

        fun advance() {
            column++
            if (column >= columnCount) {
                column = 0
                page++
            }
            y = topOf(page)
        }

        for (index in items.indices) {
            val item = items[index]
            var needed = item.height
            if (item.keepWithNext && index + 1 < items.size) {
                val next = items[index + 1]
                needed += item.spaceAfter + minOf(next.keepMinHeight, next.height)
            }
            val atTopOfColumn = y <= topOf(page) + 0.5f
            if (!atTopOfColumn && y + needed > geometry.bottom) {
                advance()
            }
            slots += FlowSlot(page, column, y)
            y += item.height + item.spaceAfter
        }
        return slots
    }

    fun pageCount(slots: List<FlowSlot>): Int = (slots.maxOfOrNull { it.page } ?: 0) + 1
}

enum class CalloutKind(val label: String) {
    REMEMBER("REMEMBER"),
    TIP("TIP"),
    WARNING("WARNING"),
    EXAMPLE("EXAMPLE")
}

object ReviewerPdfRules {
    const val MIN_GRID_COLUMN_WIDTH = 420f
    const val MAX_GRID_TABLE_COLUMNS = 3

    /** Grid only when the column is wide enough and the table is narrow enough; otherwise "Header: value" lines. */
    fun useTableGrid(columnWidth: Float, tableColumns: Int): Boolean =
        columnWidth >= MIN_GRID_COLUMN_WIDTH && tableColumns in 1..MAX_GRID_TABLE_COLUMNS

    fun calloutKind(raw: String?): CalloutKind =
        CalloutKind.entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: CalloutKind.REMEMBER

    private val leadSeparators = listOf(" — ", " – ", " → ", ": ")
    private val summaryHeading = Regex("quick[- ]?fire|summary table|recap", RegexOption.IGNORE_CASE)

    /**
     * Splits "Division of Work — specialization..." into the lead-in ("Division of Work", drawn bold)
     * and the rest (" — specialization...", drawn plain). Also handles "Input → Materials" and
     * "Sugar example: ...". Returns null when there is no short lead-in (so ordinary sentences stay plain).
     */
    fun splitLeadIn(text: String, maxLeadChars: Int = 60): Pair<String, String>? {
        var best = -1
        for (sep in leadSeparators) {
            val i = text.indexOf(sep)
            if (i > 0 && (best == -1 || i < best)) best = i
        }
        if (best <= 0) return null
        val lead = text.substring(0, best).trim()
        if (lead.isEmpty() || lead.length > maxLeadChars) return null
        if (lead.endsWith(".")) return null
        if (lead.split(Regex("\\s+")).size > 8) return null
        return lead to text.substring(best)
    }

    /** The closing "Quick-Fire Summary Table" section is not listed in the page-1 topic line. */
    fun isSummaryHeading(heading: String): Boolean = summaryHeading.containsMatchIn(heading)

    private val spacedHyphen = Regex("(?<=\\S) - (?=\\S)")

    /**
     * Turns the plain-ASCII symbols the AI is asked to write into print symbols:
     * "->" becomes an arrow and a spaced hyphen " - " becomes an em dash. Not applied to formulas.
     */
    fun typographic(raw: String): String =
        raw.replace("->", "\u2192").replace(spacedHyphen, " \u2014 ")

    private val markdownEmphasis = Regex("""(\*\*|__|`)""")
    private val leadingHeadingMarks = Regex("""^#{1,6}\s+""")
    private val leadingListMark = Regex("""^\s*(?:[•\u2022\-*]|\d{1,2}[.)])\s+""")

    /** Removes stray Markdown markers the model may still emit. Keeps line breaks. */
    fun cleanText(raw: String?): String =
        (raw ?: "")
            .replace("\r", "")
            .lines()
            .joinToString("\n") { line ->
                line.replace(markdownEmphasis, "").replace(leadingHeadingMarks, "").trimEnd()
            }
            .trim()

    /** Same as [cleanText], and also drops a leading bullet / "1." marker because the renderer draws its own. */
    fun cleanListItem(raw: String?): String =
        cleanText(raw).replace(leadingListMark, "").trim()

    /** Turns one table row into "Header: value" pairs (used when the table is too wide for a grid). */
    fun tableRowAsPairs(headers: List<String>, row: List<String>): List<Pair<String, String>> =
        row.mapIndexedNotNull { i, cell ->
            val value = cleanText(cell)
            if (value.isBlank()) {
                null
            } else {
                val header = headers.getOrNull(i)?.let(::cleanText)?.takeIf { it.isNotBlank() } ?: "Column ${i + 1}"
                header to value
            }
        }

    /**
     * Splits table rows into chunks that each fit in [maxHeight] together with the header row,
     * so a long table continues in the next column with its header repeated. At least one row per chunk.
     */
    fun chunkRowsByHeight(rowHeights: List<Float>, headerHeight: Float, maxHeight: Float): List<IntRange> {
        if (rowHeights.isEmpty()) return emptyList()
        val chunks = ArrayList<IntRange>()
        var start = 0
        var used = headerHeight
        for (i in rowHeights.indices) {
            val rowH = rowHeights[i]
            if (i > start && used + rowH > maxHeight) {
                chunks += start until i
                start = i
                used = headerHeight
            }
            used += rowH
        }
        chunks += start until rowHeights.size
        return chunks
    }
}
