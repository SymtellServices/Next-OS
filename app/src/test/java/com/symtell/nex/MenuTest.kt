package com.symtell.nex

import androidx.compose.ui.unit.*
import org.junit.Assert.*
import org.junit.Test

class MenuTest {
    @Test
    fun contextsClampToEdgesAndUseSpaceAboveOrBelow() {
        val area = IntSize(380, 700)
        val menu = IntSize(270, 180)
        fun at(anchor: IntRect) = menuOffset(area, menu, anchor, 8, MenuPlacement.Context)
        assertEquals(IntOffset(0, 62), at(IntRect(0, 6, 50, 54)))
        assertEquals(IntOffset(110, 462), at(IntRect(330, 650, 380, 698)))
        assertEquals(IntOffset(55, 520), menuOffset(area, menu, null, 8, MenuPlacement.Sheet))
        assertEquals(IntOffset(55, 260), menuOffset(area, menu, null, 8, MenuPlacement.Dialog))
        val short = IntSize(380, 208)
        assertEquals(
            IntOffset(0, 28),
            menuOffset(short, menu, IntRect(35, 56, 86, 112), 8, MenuPlacement.Context),
        )
    }

    @Test
    fun pinMovesRespectDormantSlotsAndBoundaries() {
        val saved = listOf("a", "hidden", "b", "missing", "c", "d")
        val visible = setOf("a", "b", "c", "d")
        fun move(id: String, delta: Int) = reorderedPins(saved, visible, id, delta)
        assertEquals(saved, move("a", -1))
        assertEquals(saved, move("d", 1))
        assertEquals(saved, move("missing", -1))
        assertEquals(listOf("b", "hidden", "c", "missing", "a", "d"), move("a", 2))
        assertEquals(listOf("d", "hidden", "a", "missing", "b", "c"), move("d", -8))
        assertEquals(listOf("a", "hidden", "c", "missing", "b", "d"), move("c", -1))
    }

    @Test
    fun reducedMotionAndConservationModesAreStatic() {
        assertFalse(menuMotion(false, "Performance"))
        assertFalse(menuMotion(true, "Ultra Saver"))
        assertFalse(menuMotion(true, "Efficiency"))
        assertTrue(menuMotion(true, "Adaptive"))
        assertTrue(menuMotion(true, "Performance"))
    }
}
