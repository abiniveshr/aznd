package com.ashrdev.aznd.ui.dashboard

import com.ashrdev.aznd.platform.DesktopSettingsFactory
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a fresh dashboard shows, and what resetting restores. */
class DashboardDefaultsTest {
    private fun fresh(largeDevice: Boolean = false) = DashboardStore(DesktopSettingsFactory(Files.createTempDirectory("aznd-dash").toFile()), largeDevice)

    private val names = listOf("Overview", "Statistics", "Lookback", "Nutrition", "Strength", "Body", "Minimal")

    @Test
    fun aFreshStoreHasSevenPresetsAndThreeActivePagesInOrder() {
        val s = fresh()
        assertEquals(names, s.presets.map { it.name })
        assertEquals(s.presets.take(3).map { it.id }, s.active)
        assertEquals(listOf("overview", "statistics", "lookback", "nutrition", "strength", "body", "minimal"), s.presets.map { it.template })
        assertTrue(s.presets.all { it.layout == null })
    }

    @Test
    fun overviewHasCaloriesStreakLatestWorkoutAndTwoShortcuts() {
        val w = fresh().presets[0].widgets
        assertEquals(
            listOf(DashWidgetType.CALORIES, DashWidgetType.STREAK, DashWidgetType.LATEST_WORKOUT, DashWidgetType.SHORTCUT, DashWidgetType.SHORTCUT),
            w.map { it.type }
        )
        assertEquals(1, w[1].rank)
        assertEquals(listOf(DashShortcut.WORKOUTS, DashShortcut.LOG_FOOD), w.filter { it.type == DashWidgetType.SHORTCUT }.map { it.shortcut })
        assertEquals(DashStreakView.NUMBER, w[1].streakView)
    }

    @Test
    fun statisticsHasThreeGraphsAndTwoTopLifts() {
        val w = fresh().presets[1].widgets
        assertEquals(
            listOf(DashboardSeries.BODYWEIGHT, DashboardSeries.VOLUME, DashboardSeries.BODY_FAT),
            w.filter { it.type == DashWidgetType.GRAPH }.map { it.variables.single() }
        )
        assertEquals(listOf(1, 2), w.filter { it.type == DashWidgetType.TOP_LIFT }.map { it.rank })
    }

    @Test
    fun lookbackIsTheRecentWeeksRecapOverThePastWeek() {
        val w = fresh().presets[2].widgets
        assertEquals(1, w.size)
        assertEquals(DashWidgetType.LOOKBACK, w[0].type)
        assertEquals(DashLookbackMode.RECENT, w[0].lookback)
        assertEquals(DashLookbackSpan.WEEK, w[0].span)
    }

    @Test
    fun theExtraPresetsAreNotPages() {
        val s = fresh()
        val extra = s.presets.drop(3)
        assertTrue(extra.none { it.id in s.active })
        val nutrition = extra[0].widgets
        assertEquals(listOf(DashWidgetType.CALORIES, DashWidgetType.GRAPH, DashWidgetType.SHORTCUT), nutrition.map { it.type })
        assertEquals(listOf(DashboardSeries.CALORIES), nutrition[1].variables)
        assertEquals(DashShortcut.LOG_FOOD, nutrition[2].shortcut)
        val strength = extra[1].widgets
        assertEquals(listOf(1, 2, 3, 4), strength.filter { it.type == DashWidgetType.TOP_LIFT }.map { it.rank })
        assertEquals(listOf(DashboardSeries.VOLUME), strength.single { it.type == DashWidgetType.GRAPH }.variables)
        assertEquals(DashShortcut.WORKOUTS, strength.single { it.type == DashWidgetType.SHORTCUT }.shortcut)
        val body = extra[2].widgets
        assertEquals(DashModel.STRENGTH, body[0].model)
        assertEquals(listOf(DashboardSeries.BODY_FAT), body[1].variables)
        assertEquals(listOf(DashboardSeries.BODYWEIGHT), body[2].variables)
        assertEquals(listOf(DashWidgetType.CALORIES, DashWidgetType.STREAK), extra[3].widgets.map { it.type })
    }

    @Test
    fun everyDefaultGraphVariableIsOneTheGraphsHave() {
        val known = DashboardSeries.modes(emptyList(), emptyList(), emptyList(), emptyList(), emptyMap()).map { it.id }
        for (largeDevice in listOf(false, true)) for (p in DashDefaults.presets(largeDevice)) for (w in p.widgets) for (v in w.variables) assertTrue(v in known, v)
    }

    @Test
    fun newPresetFromDefaultsIsTheOverviewSetWithNoTemplate() {
        val s = fresh()
        val id = s.newPreset("Another", DashPresetStart.DEFAULTS)!!
        assertEquals(DashDefaults.widgets(), s.preset(id)!!.widgets)
        assertNull(s.preset(id)!!.template)
    }

    @Test
    fun resetDashboardRestoresTheSevenPresetsAndThreePages() {
        val s = fresh()
        s.removePage(0)
        s.addWidget(s.presets[1].id, DashWidgetType.SHORTCUT)
        s.deletePreset(7)
        s.newPreset("Mine", DashPresetStart.EMPTY)
        s.resetDashboard()
        assertEquals(names, s.presets.map { it.name })
        assertEquals(s.presets.take(3).map { it.id }, s.active)
        assertEquals(DashDefaults.presets().map { it.widgets }, s.presets.map { it.widgets })
    }

    @Test
    fun resetPageRestoresThatPresetsTemplate() {
        val s = fresh()
        s.removeWidget(2, 1)
        s.arrange(2, com.ashrdev.aznd.ui.common.tiling.TileTree.autoTree(s.preset(2)!!.widgets.map { it.id }, wide = false)!!)
        s.rename(2, "My stats")
        s.resetPreset(2)
        assertEquals(DashDefaults.widgetsOf(DashTemplate.STATISTICS), s.preset(2)!!.widgets)
        assertNull(s.preset(2)!!.layout)
        assertEquals("My stats", s.preset(2)!!.name)
        assertEquals("statistics", s.preset(2)!!.template)
    }

    @Test
    fun resetPageOfAHandMadePresetGivesTheOverviewSet() {
        val s = fresh()
        val id = s.newPreset("Mine", DashPresetStart.EMPTY)!!
        s.addWidget(id, DashWidgetType.TOP_LIFT)
        s.resetPreset(id)
        assertEquals(DashDefaults.widgets(), s.preset(id)!!.widgets)
        assertNull(s.preset(id)!!.template)
        assertTrue(DashDefaults.resetNote(s.preset(id)!!).contains("Overview"))
    }

    @Test
    fun theTemplateAndNewOptionsSurviveASaveAndLoad() {
        val dir = Files.createTempDirectory("aznd-dash").toFile()
        val a = DashboardStore(DesktopSettingsFactory(dir), false)
        a.editWidget(1, 2) { it.copy(streakView = DashStreakView.YEAR) }
        a.editWidget(1, 5) { it.copy(meal = DashMeal.DINNER) }
        a.editWidget(3, 1) { it.copy(lookback = DashLookbackMode.RECENT, span = DashLookbackSpan.FOUR_WEEKS) }
        a.newPreset("Mine", DashPresetStart.EMPTY)
        a.flush()
        Thread.sleep(800)
        val b = DashboardStore(DesktopSettingsFactory(dir), false)
        assertEquals(a.presets.map { it.template }, b.presets.map { it.template })
        assertEquals(DashStreakView.YEAR, b.preset(1)!!.widgets[1].streakView)
        assertEquals(DashMeal.DINNER, b.preset(1)!!.widgets[4].meal)
        assertEquals(DashLookbackSpan.FOUR_WEEKS, b.preset(3)!!.widgets[0].span)
        assertNull(b.presets.last().template)
    }

    @Test
    fun largeDeviceGetsRicherPagesWithinTheWidgetLimit() {
        val s = fresh(largeDevice = true)
        assertEquals(names, s.presets.map { it.name })
        assertEquals(s.presets.take(3).map { it.id }, s.active)
        assertTrue(s.presets.all { it.widgets.size <= DashDefaults.MAX_WIDGETS })
        assertTrue(s.presets[0].widgets.size > DashDefaults.widgets().size)
        assertEquals(4, s.presets[1].widgets.count { it.type == DashWidgetType.TOP_LIFT })
        assertEquals(
            listOf(DashLookbackMode.RECENT, DashLookbackMode.MONTH_VS_MONTH, DashLookbackMode.RECORDS),
            s.presets[2].widgets.filter { it.type == DashWidgetType.LOOKBACK }.map { it.lookback }
        )
        assertEquals(listOf(DashWidgetType.STREAK, DashWidgetType.GRAPH), s.presets[2].widgets.filter { it.type != DashWidgetType.LOOKBACK }.map { it.type })
        s.resetDashboard()
        assertEquals(DashDefaults.presets(true).map { it.widgets }, s.presets.map { it.widgets })
    }

    @Test
    fun phonesKeepThePhoneSet() {
        assertEquals(DashDefaults.presets(false).map { it.widgets }, fresh(largeDevice = false).presets.map { it.widgets })
    }
}
