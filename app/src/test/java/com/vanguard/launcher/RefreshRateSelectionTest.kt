package com.vanguard.launcher

import com.vanguard.launcher.data.model.RefreshRateMode
import com.vanguard.launcher.domain.display.DisplayModeSpec
import com.vanguard.launcher.domain.display.RefreshRateSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RefreshRateSelectionTest {

    private val ltpoModes = listOf(
        DisplayModeSpec(modeId = 1, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 10f),
        DisplayModeSpec(modeId = 2, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 60f),
        DisplayModeSpec(modeId = 3, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 90f),
        DisplayModeSpec(modeId = 4, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 120f),
        DisplayModeSpec(modeId = 5, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 144f),
        // Different resolution mode that MUST be ignored when active is 1080x2400
        DisplayModeSpec(modeId = 99, physicalWidth = 1440, physicalHeight = 3120, refreshRate = 165f)
    )

    @Test
    fun systemDefaultReturnsNull() {
        val chosen = RefreshRateSelector.selectMode(
            modes = ltpoModes,
            activeWidth = 1080,
            activeHeight = 2400,
            refreshRateMode = RefreshRateMode.SYSTEM_DEFAULT,
            isLauncherActive = true
        )
        assertNull(chosen)
    }

    @Test
    fun forced60And120AndPeakSelectExactMatchingResolutionModes() {
        val m60 = RefreshRateSelector.selectMode(ltpoModes, 1080, 2400, RefreshRateMode.FORCED_60, true)
        val m120 = RefreshRateSelector.selectMode(ltpoModes, 1080, 2400, RefreshRateMode.FORCED_120, true)
        val mPeak = RefreshRateSelector.selectMode(ltpoModes, 1080, 2400, RefreshRateMode.PEAK, false)

        assertEquals(2, m60?.modeId)
        assertEquals(4, m120?.modeId)
        assertEquals(5, mPeak?.modeId)
    }

    @Test
    fun adaptiveModeDropsToLowestWhenIdleAndBoostsToPeakWhenActive() {
        val idle = RefreshRateSelector.selectMode(
            modes = ltpoModes,
            activeWidth = 1080,
            activeHeight = 2400,
            refreshRateMode = RefreshRateMode.ADAPTIVE_IDLE_LOWEST,
            isLauncherActive = false
        )
        val active = RefreshRateSelector.selectMode(
            modes = ltpoModes,
            activeWidth = 1080,
            activeHeight = 2400,
            refreshRateMode = RefreshRateMode.ADAPTIVE_IDLE_LOWEST,
            isLauncherActive = true
        )

        assertEquals(1, idle?.modeId)
        assertEquals(10f, idle?.refreshRate)
        assertEquals(5, active?.modeId)
        assertEquals(144f, active?.refreshRate)
    }

    @Test
    fun minAndMaxHzRespectsActiveResolution() {
        val range = RefreshRateSelector.minAndMaxHz(ltpoModes, 1080, 2400)
        assertEquals(10 to 144, range)
    }
}
