package com.example.dots

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DotsRulesEngineTest {

    @Test
    fun edgeKeyValidationRespectsGridBoundsAndEnumeratesAllEdges() {
        for (grid in DotsGridSize.entries) {
            val allKeys = DotsRulesEngine.allEdgeKeys(grid)
            assertEquals(grid.totalEdges, allKeys.size)
            assertEquals(grid.totalEdges, allKeys.toSet().size)
            assertTrue(allKeys.all { DotsRulesEngine.isValidEdgeKey(it, grid) })
        }

        assertFalse(DotsRulesEngine.isValidEdgeKey("h_5_0", DotsGridSize.QUICK_4X4))
        assertFalse(DotsRulesEngine.isValidEdgeKey("v_0_5", DotsGridSize.QUICK_4X4))
        assertFalse(DotsRulesEngine.isValidEdgeKey("x_0_0", DotsGridSize.CLASSIC_5X5))
        assertFalse(DotsRulesEngine.isValidEdgeKey("invalid", DotsGridSize.CLASSIC_5X5))
    }

    @Test
    fun completingSingleOrDoubleBoxReturnsExactBoxesAndSkipsExisting() {
        val grid = DotsGridSize.QUICK_4X4

        // Set up 3 sides of box b_0_0 and 3 sides of adjacent box b_0_1 sharing edge v_0_1
        val edges = mapOf(
            "h_0_0" to "u1",
            "h_1_0" to "u2",
            "v_0_0" to "u1",
            "h_0_1" to "u2",
            "h_1_1" to "u1",
            "v_0_2" to "u2"
        )
        // Before drawing v_0_1, an unrelated edge completes nothing
        val partial = edges + ("h_2_0" to "u1")
        assertTrue(
            DotsRulesEngine.findCompletedBoxesForEdge("h_2_0", partial, emptyMap(), grid).isEmpty()
        )

        // Drawing shared vertical edge v_0_1 completes BOTH b_0_0 and b_0_1 simultaneously (double box!)
        val completedDouble = DotsRulesEngine.findCompletedBoxesForEdge(
            edgeKey = "v_0_1",
            updatedEdges = edges + ("v_0_1" to "u1"),
            existingBoxes = emptyMap(),
            grid = grid
        )
        assertEquals(listOf("b_0_0", "b_0_1"), completedDouble)

        // If b_0_0 was already claimed, only b_0_1 is newly returned
        val completedRemaining = DotsRulesEngine.findCompletedBoxesForEdge(
            edgeKey = "v_0_1",
            updatedEdges = edges + ("v_0_1" to "u1"),
            existingBoxes = mapOf("b_0_0" to "u1"),
            grid = grid
        )
        assertEquals(listOf("b_0_1"), completedRemaining)
    }
}
