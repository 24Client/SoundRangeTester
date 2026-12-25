package org.polyfrost.soundrangetester.test

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.polyfrost.soundrangetester.ElevationMode
import org.polyfrost.soundrangetester.TestScenario
import org.polyfrost.soundrangetester.TesterPresets

class TesterLogicTest {
    @Test
    fun `next cycles through all scenarios and wraps cleanly`() {
        var current = TestScenario.entries.first()
        for (i in 1 until TestScenario.entries.size) {
            current = current.next()
            assertEquals(TestScenario.entries[i], current)
        }
        assertEquals(TestScenario.entries.first(), current.next())
    }

    @Test
    fun `every scenario has a unique GUI slot and id lookup`() {
        val slots = TestScenario.entries.map { it.guiSlot }.toSet()
        assertEquals(TestScenario.entries.size, slots.size)
        for (scenario in TestScenario.entries) {
            assertEquals(scenario, TestScenario.byId(scenario.id))
            assertEquals(scenario, TestScenario.byGuiSlot(scenario.guiSlot))
        }
        assertNull(TestScenario.byId("nonexistent"))
        assertNull(TestScenario.byGuiSlot(0))
    }

    @Test
    fun `distance presets clamp and cycle accurately`() {
        assertEquals(TesterPresets.MIN_DISTANCE, TesterPresets.clampDistance(-10))
        assertEquals(16, TesterPresets.clampDistance(16))
        assertEquals(TesterPresets.MAX_DISTANCE, TesterPresets.clampDistance(999))

        assertEquals(10, TesterPresets.nextDistancePreset(4))
        assertEquals(16, TesterPresets.nextDistancePreset(15))
        assertEquals(24, TesterPresets.nextDistancePreset(16))
        assertEquals(4, TesterPresets.nextDistancePreset(180))
        assertEquals(4, TesterPresets.nextDistancePreset(250))

        assertNotNull(ElevationMode.ABOVE)
        assertEquals(6, ElevationMode.ABOVE.yOffset)
        assertEquals(0, ElevationMode.LEVEL.yOffset)
        assertEquals(-6, ElevationMode.BELOW.yOffset)
    }
}
