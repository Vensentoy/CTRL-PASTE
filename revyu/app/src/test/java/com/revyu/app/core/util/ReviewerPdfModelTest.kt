package com.revyu.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewerPdfModelTest {

    private val geometry = FlowGeometry(columnCount = 2, firstPageTop = 200f, otherPageTop = 100f, bottom = 1000f)

    @Test
    fun itemsFillColumnThenMoveToNextColumn() {
        val items = List(5) { FlowItem(height = 300f) }
        val slots = ReviewerFlow.flow(items, geometry)
        // page 0 starts at 200: 200, 500, 800(ends 1100 > 1000 so moves)
        assertEquals(FlowSlot(0, 0, 200f), slots[0])
        assertEquals(FlowSlot(0, 0, 500f), slots[1])
        assertEquals(FlowSlot(0, 1, 200f), slots[2])
        assertEquals(FlowSlot(0, 1, 500f), slots[3])
        assertEquals(FlowSlot(1, 0, 100f), slots[4])
        assertEquals(2, ReviewerFlow.pageCount(slots))
    }

    @Test
    fun secondColumnOnLaterPagesStartsAtRunningHeaderOffset() {
        val items = List(6) { FlowItem(height = 800f) }
        val slots = ReviewerFlow.flow(items, geometry)
        // page 0: col0 @200 (ends 1000), col1 @200. Page 1: col0 @100, col1 @100.
        assertEquals(FlowSlot(0, 1, 200f), slots[1])
        assertEquals(FlowSlot(1, 0, 100f), slots[2])
        assertEquals(FlowSlot(1, 1, 100f), slots[3])
    }

    @Test
    fun headingNeverSitsAloneAtBottomOfColumn() {
        // Column 0 has 150px left after the first item. Heading (40) + its next item's min height (120) = 160 > 150.
        val items = listOf(
            FlowItem(height = 650f),
            FlowItem(height = 40f, spaceAfter = 8f, keepWithNext = true),
            FlowItem(height = 400f, keepMinHeight = 120f)
        )
        val slots = ReviewerFlow.flow(items, geometry)
        assertEquals(FlowSlot(0, 0, 200f), slots[0])
        // heading moved to the next column together with its body
        assertEquals(FlowSlot(0, 1, 200f), slots[1])
        assertEquals(FlowSlot(0, 1, 248f), slots[2])
    }

    @Test
    fun headingStaysWhenItsFirstLinesFit() {
        val items = listOf(
            FlowItem(height = 600f),
            FlowItem(height = 40f, spaceAfter = 8f, keepWithNext = true),
            FlowItem(height = 400f, keepMinHeight = 120f)
        )
        val slots = ReviewerFlow.flow(items, geometry)
        // 800 + 40 + 8 + 120 = 968 <= 1000, so heading stays in column 0
        assertEquals(FlowSlot(0, 0, 800f), slots[1])
        // the body itself (400 tall) does not fit and flows to the next column
        assertEquals(FlowSlot(0, 1, 200f), slots[2])
    }

    @Test
    fun oversizedItemIsStillPlacedAtTopOfAColumn() {
        val slots = ReviewerFlow.flow(listOf(FlowItem(height = 5000f), FlowItem(height = 50f)), geometry)
        assertEquals(FlowSlot(0, 0, 200f), slots[0])
        assertEquals(FlowSlot(0, 1, 200f), slots[1])
    }

    @Test
    fun emptyInputGivesOnePage() {
        val slots = ReviewerFlow.flow(emptyList(), geometry)
        assertTrue(slots.isEmpty())
        assertEquals(1, ReviewerFlow.pageCount(slots))
    }

    @Test
    fun singleColumnLayoutOnlyAdvancesPages() {
        val single = geometry.copy(columnCount = 1)
        // page 0 has room for 200..1000 = two 300px items; page 1 (starts at 100) fits two more
        val slots = ReviewerFlow.flow(List(4) { FlowItem(height = 300f) }, single)
        assertEquals(listOf(0, 0, 1, 1), slots.map { it.page })
        assertTrue(slots.all { it.column == 0 })
    }

    @Test
    fun tableGridOnlyWhenWideAndNarrowEnough() {
        assertTrue(ReviewerPdfRules.useTableGrid(500f, 3))
        assertFalse(ReviewerPdfRules.useTableGrid(419f, 2))
        assertFalse(ReviewerPdfRules.useTableGrid(600f, 4))
        assertFalse(ReviewerPdfRules.useTableGrid(600f, 0))
    }

    @Test
    fun tableRowFallsBackToHeaderValuePairs() {
        val pairs = ReviewerPdfRules.tableRowAsPairs(listOf("Term", "Meaning"), listOf("ATP", "Energy currency", "extra"))
        assertEquals(listOf("Term" to "ATP", "Meaning" to "Energy currency", "Column 3" to "extra"), pairs)
    }

    @Test
    fun rowChunksRepeatHeaderBudgetAndKeepAtLeastOneRow() {
        val chunks = ReviewerPdfRules.chunkRowsByHeight(listOf(100f, 100f, 100f, 100f), headerHeight = 50f, maxHeight = 260f)
        // 50 + 100 + 100 = 250 fits, a third row would reach 350
        assertEquals(listOf(0..1, 2..3), chunks)
        val tall = ReviewerPdfRules.chunkRowsByHeight(listOf(900f, 900f), headerHeight = 50f, maxHeight = 300f)
        assertEquals(listOf(0..0, 1..1), tall)
        assertTrue(ReviewerPdfRules.chunkRowsByHeight(emptyList(), 50f, 300f).isEmpty())
    }

    @Test
    fun cleanTextStripsMarkdownMarkers() {
        assertEquals("Mitochondria are key", ReviewerPdfRules.cleanText("**Mitochondria** are `key`"))
        assertEquals("Title", ReviewerPdfRules.cleanText("## Title"))
        assertEquals("", ReviewerPdfRules.cleanText(null))
    }

    @Test
    fun cleanListItemDropsOwnMarkers() {
        assertEquals("First step", ReviewerPdfRules.cleanListItem("1. First step"))
        assertEquals("A point", ReviewerPdfRules.cleanListItem("• A point"))
        assertEquals("Dash point", ReviewerPdfRules.cleanListItem("- Dash point"))
        assertEquals("2024 was the year", ReviewerPdfRules.cleanListItem("2024 was the year"))
    }

    @Test
    fun calloutKindDefaultsToRemember() {
        assertEquals(CalloutKind.WARNING, ReviewerPdfRules.calloutKind("warning"))
        assertEquals(CalloutKind.TIP, ReviewerPdfRules.calloutKind(" Tip "))
        assertEquals(CalloutKind.REMEMBER, ReviewerPdfRules.calloutKind("nonsense"))
        assertEquals(CalloutKind.REMEMBER, ReviewerPdfRules.calloutKind(null))
    }

    @Test
    fun splitLeadInBoldsTermBeforeDash() {
        val r = ReviewerPdfRules.splitLeadIn("Division of Work \u2014 specialization increases efficiency.")
        assertEquals("Division of Work", r?.first)
        assertEquals(" \u2014 specialization increases efficiency.", r?.second)
    }

    @Test
    fun splitLeadInHandlesArrowsAndColons() {
        assertEquals("Input", ReviewerPdfRules.splitLeadIn("Input \u2192 Materials, Energy")?.first)
        assertEquals("Sugar example (sector flow)", ReviewerPdfRules.splitLeadIn("Sugar example (sector flow): Primary \u2014 farmer grows")?.first)
    }

    @Test
    fun splitLeadInPicksEarliestSeparator() {
        val r = ReviewerPdfRules.splitLeadIn("Plan \u2014 decide: then act")
        assertEquals("Plan", r?.first)
    }

    @Test
    fun splitLeadInLeavesPlainSentencesAlone() {
        assertEquals(null, ReviewerPdfRules.splitLeadIn("Create an employee handbook"))
        assertEquals(null, ReviewerPdfRules.splitLeadIn("This is a very long opening clause that keeps going and going well past the limit \u2014 then more"))
        assertEquals(null, ReviewerPdfRules.splitLeadIn("It ends here. \u2014 and continues"))
        assertEquals(null, ReviewerPdfRules.splitLeadIn(" \u2014 starts with a dash"))
    }

    @Test
    fun summaryHeadingDetection() {
        assertTrue(ReviewerPdfRules.isSummaryHeading("Quick-Fire Summary Table"))
        assertTrue(ReviewerPdfRules.isSummaryHeading("Quick Fire Recap"))
        assertFalse(ReviewerPdfRules.isSummaryHeading("Human Resource Management"))
    }

    @Test
    fun typographicConvertsAsciiArrowsAndSpacedHyphens() {
        assertEquals("Input \u2192 Materials", ReviewerPdfRules.typographic("Input -> Materials"))
        assertEquals("Division of Work \u2014 specialization", ReviewerPdfRules.typographic("Division of Work - specialization"))
        assertEquals("well-known and 10-20 words", ReviewerPdfRules.typographic("well-known and 10-20 words"))
        assertEquals("a \u2192 b \u2192 c", ReviewerPdfRules.typographic("a -> b -> c"))
    }
}
