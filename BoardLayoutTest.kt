package com.trace.game.presentation.game.components

import com.trace.game.domain.model.Direction
import com.trace.game.presentation.game.EdgeSlotUi
import org.junit.Assert.assertEquals
import org.junit.Test

class BoardLayoutTest {

    @Test fun leftSlot_isInLeftRing_atItsRow() {
        assertEquals(GridPoint(0, 3), EdgeSlotUi(Direction.LEFT, 2).toPaddedPoint(rows = 5, columns = 4))
    }

    @Test fun rightSlot_isInRightRing() {
        assertEquals(GridPoint(5, 1), EdgeSlotUi(Direction.RIGHT, 0).toPaddedPoint(rows = 5, columns = 4))
    }

    @Test fun upSlot_isInTopRing_atItsColumn() {
        assertEquals(GridPoint(4, 0), EdgeSlotUi(Direction.UP, 3).toPaddedPoint(rows = 5, columns = 4))
    }

    @Test fun downSlot_isInBottomRing() {
        assertEquals(GridPoint(1, 6), EdgeSlotUi(Direction.DOWN, 0).toPaddedPoint(rows = 5, columns = 4))
    }

    @Test fun arrowsPointIntoTheGrid() {
        assertEquals(0f, Direction.LEFT.inwardArrowRotation(), 0f)
        assertEquals(180f, Direction.RIGHT.inwardArrowRotation(), 0f)
        assertEquals(90f, Direction.UP.inwardArrowRotation(), 0f)
        assertEquals(270f, Direction.DOWN.inwardArrowRotation(), 0f)
    }

    @Test fun timerFraction_isClampedAndSafe() {
        assertEquals(0.5f, timerFraction(5_000, 10_000), 0.0001f)
        assertEquals(0f, timerFraction(-100, 10_000), 0f)
        assertEquals(1f, timerFraction(20_000, 10_000), 0f)
        assertEquals(0f, timerFraction(1_000, 0), 0f)
    }

    @Test fun secondsLeft_roundsUp() {
        assertEquals(1, secondsLeft(200))
        assertEquals(3, secondsLeft(3_000))
        assertEquals(0, secondsLeft(0))
        assertEquals(0, secondsLeft(-50))
    }
}
