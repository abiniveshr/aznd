package com.ashrdev.aznd.ui.dashboard

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The row model's invariants on every default page and many screens: one gutter between every two neighbouring tiles,
 * rows (and stacks) as wide as the page, no overlaps, no cut text, one text scale per page, whole columns on the grid.
 */
class DashboardLayoutTest {
    private val m = object : DashMeasure {
        override fun width(text: String, sp: Float, bold: Boolean) = text.length * sp * (if (bold) 0.58f else 0.52f)
        override fun line(sp: Float) = sp * 1.3f
    }
    private val gap = DashMetrics.GAP

    private fun shapeOf(w: DashWidget): DashShape {
        val f = w.size.factor
        return when (w.type) {
            DashWidgetType.CALORIES -> DashboardShapes.calories(f)
            DashWidgetType.GRAPH -> DashboardShapes.graph(f)
            DashWidgetType.BODY_MODEL -> DashboardShapes.model(f)
            DashWidgetType.STREAK ->
                if (w.streakView.calendar) DashboardShapes.streakCalendar(w.streakView, f)
                else DashboardShapes.streak(StreakContent("Morning mobility routine", "128", "days"), m, f)
            DashWidgetType.LATEST_WORKOUT -> DashboardShapes.workout(
                WorkoutContent("Latest workout", "Pull Day", "6 days ago", listOf(WorkoutFigure("Duration", "50 min"), WorkoutFigure("Sets", "9"), WorkoutFigure("Volume", "5,265 kg"))), m, f
            )
            DashWidgetType.SHORTCUT -> DashboardShapes.shortcut(ShortcutContent("Workout history"), m, f)
            DashWidgetType.TOP_LIFT -> DashboardShapes.lift(LiftContent("Top lift #${w.rank}", "Barbell Bench Press", "112 kg", "100 kg x 5"), m, f)
            DashWidgetType.LOOKBACK -> DashboardShapes.lookback(
                LookbackContent(
                    "Past week", "Dec 8 - 14",
                    figures = listOf(LookFigure("Sessions", "4", "+1", 1), LookFigure("Volume", "18,200 kg", "-4%", -1), LookFigure("Sets", "62")),
                    strip = List(7) { it % 2 == 0 },
                    rows = listOf(LookRow("Best day", "Monday"), LookRow("Longest session", "1h 12m"), LookRow("Top lift", "Squat"))
                ), m, f
            )
        }
    }

    private fun tiles(ws: List<DashWidget>) = ws.map { it.id to shapeOf(it) }

    /** (width, height, largeDevice) as a screen; the page has side margins of 16 and room for a bottom bar. */
    private val screens = listOf(
        Triple(360f, 640f, false), Triple(411f, 891f, false), Triple(891f, 411f, false), Triple(1280f, 800f, false),
        Triple(1280f, 800f, true), Triple(1600f, 1000f, true)
    )

    private fun widgetSets(largeDevice: Boolean): List<Pair<String, List<DashWidget>>> =
        DashTemplate.entries.map { it.label to DashDefaults.widgetsOf(it, largeDevice) } + listOf(
            "Year" to listOf(DashWidget(1, DashWidgetType.STREAK, streakView = DashStreakView.YEAR)) + DashDefaults.widgets(largeDevice).drop(1).mapIndexed { i, w -> w.copy(id = i + 2) },
            "Week" to listOf(DashWidget(1, DashWidgetType.STREAK, streakView = DashStreakView.WEEK)) + DashDefaults.widgets(largeDevice).drop(1).mapIndexed { i, w -> w.copy(id = i + 2) },
            "Month" to listOf(DashWidget(1, DashWidgetType.STREAK, streakView = DashStreakView.MONTH), DashWidget(2, DashWidgetType.STREAK, streakView = DashStreakView.YEAR), DashWidget(3, DashWidgetType.CALORIES))
        )

    private fun everyPage(check: (String, DashArranged, Map<Int, DashShape>, Int) -> Unit) {
        for ((sw, sh, largeDevice) in screens) for ((name, widgets) in widgetSets(largeDevice)) {
            val width = sw - 32f
            val viewport = sh - 96f
            val columns = if (largeDevice) BENTO_COLUMNS else 0
            val t = tiles(widgets)
            val a = DashboardLayout.arrange(t, width, viewport, gap, columns)
            check("$name at ${sw.toInt()}x${sh.toInt()}${if (largeDevice) " largeDevice" else ""}", a, t.toMap(), columns)
        }
    }

    private fun overlap(a0: Float, a1: Float, b0: Float, b1: Float) = min(a1, b1) - max(a0, b0)

    @Test
    fun everyWidgetIsPlacedAndNothingOverlaps() = everyPage { name, a, _, _ ->
        assertTrue(a.cells.isNotEmpty(), name)
        for (c in a.cells) for (d in a.cells) if (c.id < d.id) {
            assertTrue(overlap(c.x, c.x + c.w, d.x, d.x + d.w) <= 0.01f || overlap(c.y, c.y + c.h, d.y, d.y + d.h) <= 0.01f, "$name: ${c.id} overlaps ${d.id}")
        }
    }

    @Test
    fun everyGapIsTheGutterAndEveryEdgeAligns() = everyPage { name, a, _, _ ->
        val right = a.cells.maxOf { it.x + it.w }
        val bottom = a.cells.maxOf { it.y + it.h }
        val top = a.cells.minOf { it.y }
        assertEquals(0f, a.cells.minOf { it.x }, 0.5f, "$name left edge")
        assertEquals(a.width, right, 0.5f, "$name right edge")
        for (c in a.cells) {
            if (c.x > 0.5f) {
                val n = a.cells.filter { it.id != c.id && overlap(c.y, c.y + c.h, it.y, it.y + it.h) > 0.5f && abs(it.x + it.w - (c.x - gap)) <= 0.5f }
                assertTrue(n.isNotEmpty(), "$name: tile ${c.id} has no neighbour a gutter to its left (x=${c.x})")
            }
            if (c.x + c.w < right - 0.5f) {
                val n = a.cells.filter { it.id != c.id && overlap(c.y, c.y + c.h, it.y, it.y + it.h) > 0.5f && abs(it.x - (c.x + c.w + gap)) <= 0.5f }
                assertTrue(n.isNotEmpty(), "$name: tile ${c.id} has no neighbour a gutter to its right")
            }
            if (c.y > top + 0.5f) {
                val n = a.cells.filter { it.id != c.id && overlap(c.x, c.x + c.w, it.x, it.x + it.w) > 0.5f && abs(it.y + it.h - (c.y - gap)) <= 0.5f }
                assertTrue(n.isNotEmpty(), "$name: tile ${c.id} has no neighbour a gutter above (y=${c.y})")
            }
            if (c.y + c.h < bottom - 0.5f) {
                val n = a.cells.filter { it.id != c.id && overlap(c.x, c.x + c.w, it.x, it.x + it.w) > 0.5f && abs(it.y - (c.y + c.h + gap)) <= 0.5f }
                assertTrue(n.isNotEmpty(), "$name: tile ${c.id} has no neighbour a gutter below")
            }
        }
    }

    @Test
    fun noTextIsCutAndThePageHasOneTextScale() = everyPage { name, a, shapes, _ ->
        assertEquals(0, a.cuts, "$name has cut tiles")
        assertEquals(1, a.cells.map { it.scale }.distinct().size, "$name: one text scale")
        for (c in a.cells) {
            val st = (shapes[c.id] as? DashShape.Stat)?.shape ?: continue
            val k = st.columns.indexOf(c.columns)
            assertTrue(k >= 0, "$name: tile ${c.id} layout")
            assertTrue(st.widths[k] * c.scale <= c.w + 0.5f, "$name: tile ${c.id} narrower than its content (${c.w} < ${st.widths[k] * c.scale})")
            assertTrue(st.heights[k] * c.scale <= c.h + 0.5f, "$name: tile ${c.id} shorter than its content (${c.h} < ${st.heights[k] * c.scale})")
        }
    }

    @Test
    fun theGridUsesWholeColumnsThatAddUpToTwelve() = everyPage { name, a, _, columns ->
        if (columns == 0) return@everyPage
        val colW = (a.width - gap * (columns - 1)) / columns
        for (c in a.cells) {
            val span = (c.w + gap) / (colW + gap)
            val start = c.x / (colW + gap)
            assertEquals(Math.round(span).toFloat(), span, 0.01f, "$name: tile ${c.id} spans whole columns")
            assertEquals(Math.round(start).toFloat(), start, 0.01f, "$name: tile ${c.id} starts on a column")
            assertTrue(Math.round(start) + Math.round(span) <= columns, "$name: tile ${c.id} inside the grid")
        }
        // Each row of tiles that share a top fills its width.
        for ((_, row) in a.cells.groupBy { Math.round(it.y) }) {
            val sum = row.sumOf { Math.round((it.w + gap) / (colW + gap)) }
            val x0 = row.minOf { it.x }
            val x1 = row.maxOf { it.x + it.w }
            if (x0 < 0.5f && abs(x1 - a.width) < 0.5f) assertEquals(columns, sum, "$name: row spans")
        }
    }

    @Test
    fun theYearHeatmapHasARowOfItsOwnThatIsWideAndShort() {
        for ((sw, sh, largeDevice) in screens) {
            val widgets = widgetSets(largeDevice).first { it.first == "Year" }.second
            val a = DashboardLayout.arrange(tiles(widgets), sw - 32f, sh - 96f, gap, if (largeDevice) BENTO_COLUMNS else 0)
            val year = a.cell(1)!!
            assertEquals(a.width, year.w, 0.5f, "year heatmap is full width at $sw x $sh")
            assertTrue(year.w / year.h >= 4f, "year heatmap aspect ${year.w / year.h} at $sw x $sh")
            assertTrue(a.cells.none { it.id != 1 && overlap(it.y, it.y + it.h, year.y, year.y + year.h) > 0.5f }, "nothing beside the year heatmap")
        }
    }

    @Test
    fun onAPhoneEveryPictureHasTheWholeWidth() = everyPage { name, a, shapes, _ ->
        if (a.width >= 500f) return@everyPage
        for (c in a.cells) if (shapes[c.id] is DashShape.Picture) assertEquals(a.width, c.w, 0.5f, "$name: picture ${c.id} is full width")
    }

    @Test
    fun aShortPageOnALargeDeviceGrowsItsPicturesToTheWindow() {
        for ((w, h) in listOf(1888f to 950f, 1248f to 700f)) for (t in listOf(DashTemplate.OVERVIEW, DashTemplate.NUTRITION, DashTemplate.MINIMAL, DashTemplate.BODY, DashTemplate.LOOKBACK)) {
            val widgets = DashDefaults.widgetsOf(t, true)
            val tl = tiles(widgets)
            val a = DashboardLayout.arrange(tl, w, h, gap, BENTO_COLUMNS)
            val name = "${t.label} at ${w.toInt()}x${h.toInt()}"
            assertEquals(0f, a.top, 0.01f, "$name starts at the top")
            assertEquals(0f, a.cells.minOf { it.y }, 0.01f, "$name has no band above")
            val bottom = a.cells.maxOf { it.y + it.h }
            // Either the page fills the window, or (when it needs more) it scrolls.
            assertTrue(bottom >= h - 1f, "$name leaves ${h - bottom} unfilled")
            // Text tiles stay near their content: nothing is a hollow bar.
            for (c in a.cells) {
                val st = (tl.toMap()[c.id] as? DashShape.Stat)?.shape ?: continue
                val k = st.columns.indexOf(c.columns).coerceAtLeast(0)
                assertTrue(c.h <= st.heights[k] * c.scale * 1.6f + 1f, "$name: text tile ${c.id} is ${c.h} tall for ${st.heights[k] * c.scale}")
            }
        }
    }

    @Test
    fun aPictureIsNeverBesideAHollowStackOnALargeDevice() {
        val a = DashboardLayout.arrange(tiles(DashDefaults.widgets(true)), 1248f, 700f, gap, BENTO_COLUMNS)
        val ring = a.cell(1)!!
        val graph = a.cell(2)!!
        assertEquals(ring.y, graph.y, 0.5f)
        assertEquals(ring.h, graph.h, 0.5f)
    }

    @Test
    fun aHandMadeTilingKeepsItsShapeAndTheSameInvariants() {
        val widgets = DashDefaults.widgets()
        val t = tiles(widgets)
        val ids = widgets.map { it.id }
        val tree = com.ashrdev.aznd.ui.common.tiling.TileGroup(
            true,
            listOf(
                com.ashrdev.aznd.ui.common.tiling.TileGroup(false, listOf(ids[0], ids[1]).map { com.ashrdev.aznd.ui.common.tiling.TileLeaf(it) }, listOf(0f, 0f)),
                com.ashrdev.aznd.ui.common.tiling.TileLeaf(ids[2]),
                com.ashrdev.aznd.ui.common.tiling.TileGroup(false, ids.drop(3).map { com.ashrdev.aznd.ui.common.tiling.TileLeaf(it) }, ids.drop(3).map { 0f })
            ),
            listOf(0f, 0f, 0f)
        )
        for ((w, h) in listOf(859f to 330f, 1248f to 700f)) {
            val a = DashboardLayout.arrangeTree(tree, t, w, h, gap)
            assertEquals(0, a.cuts)
            assertEquals(ids.toSet(), a.cells.map { it.id }.toSet())
            val one = a.cell(ids[0])!!
            val two = a.cell(ids[1])!!
            assertEquals(one.x + one.w + gap, two.x, 0.5f)
            assertEquals(one.y, two.y, 0.5f)
            assertEquals(one.h, two.h, 0.5f)
            val wide = a.cell(ids[2])!!
            assertEquals(a.width, wide.w, 0.5f)
            assertEquals(one.y + one.h + gap, wide.y, 0.5f)
            val last = a.cells.filter { it.id in ids.drop(3) }
            assertEquals(a.width, last.maxOf { it.x + it.w }, 0.5f)
        }
    }

    @Test
    fun aUsersSizeMultipliesTheSharedScale() {
        val sized = DashDefaults.widgets().mapIndexed { i, w -> if (i == 1) w.copy(size = DashSize.LARGE) else if (i == 3) w.copy(size = DashSize.SMALL) else w }
        val t = tiles(sized)
        val big = (t[1].second as DashShape.Stat).shape
        val plain = (tiles(DashDefaults.widgets())[1].second as DashShape.Stat).shape
        assertEquals(DashSize.LARGE.factor, big.widths[0] / plain.widths[0], 0.01f)
        val a = DashboardLayout.arrange(t, 1248f, 700f, gap, BENTO_COLUMNS)
        assertEquals(1, a.cells.map { it.scale }.distinct().size)
        assertEquals(0, a.cuts)
    }
}
