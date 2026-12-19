package com.readen.reader

import com.readen.reader.model.Branch
import com.readen.reader.model.Scene
import com.readen.reader.model.TocEntry
import com.readen.reader.state.ReaderNavigation
import com.readen.reader.state.ReaderState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderNavigationTest {

    @Test
    fun returnFromNestedBranchesAlignsLinearBackToPrecedingTrunk() {
        val scenes = mapOf(
            "trunk_before_a" to Scene(id = "trunk_before_a", title = "Before A", blocks = emptyList(), next = "trunk_a"),
            "trunk_a" to Scene(
                id = "trunk_a",
                title = "Trunk A",
                blocks = emptyList(),
                next = "trunk_b",
                branches = listOf(Branch(label = "B1", target = "branch_1")),
            ),
            "trunk_b" to Scene(id = "trunk_b", title = "Trunk B", blocks = emptyList(), isEnding = true),
            "branch_1" to Scene(
                id = "branch_1",
                title = "Branch 1",
                blocks = emptyList(),
                branches = listOf(Branch(label = "B2", target = "branch_2")),
            ),
            "branch_2" to Scene(id = "branch_2", title = "Branch 2", blocks = emptyList(), next = "trunk_b"),
        )
        val toc = listOf(
            TocEntry("trunk_before_a", "Before A", 0, "trunk"),
            TocEntry("trunk_a", "Trunk A", 0, "trunk"),
            TocEntry("trunk_b", "Trunk B", 0, "terminal"),
            TocEntry("branch_1", "Branch 1", 1, "branch"),
            TocEntry("branch_2", "Branch 2", 2, "convergent", "trunk_b"),
        )

        // Simulate: trunk_before_a -> trunk_a -> branch_1 -> branch_2
        val atBranch2 = ReaderState(
            currentSceneId = "branch_2",
            historyStack = listOf("trunk_before_a", "trunk_a", "branch_1", "branch_2"),
            branchStack = listOf("trunk_a", "branch_1"),
            visitedScenes = setOf("trunk_before_a", "trunk_a", "branch_1", "branch_2"),
            flags = emptySet(),
            entityStates = emptyMap(),
            freeMode = false,
        )

        // Tap "Voltar ao tronco" chip
        val (returnedId, afterReturn) = ReaderNavigation.returnToTrunk(
            state = atBranch2,
            entrySceneId = "trunk_before_a",
            scenesById = scenes,
            toc = toc,
        )!!
        assertEquals("trunk_a", returnedId)
        assertTrue(afterReturn.branchStack.isEmpty())
        assertEquals(listOf("trunk_before_a", "trunk_a"), afterReturn.historyStack)

        // Tap left 20% linear-back zone -> must go to trunk_before_a, NOT branch_2
        val (backId, afterBack) = ReaderNavigation.stepBack(afterReturn)!!
        assertEquals("trunk_before_a", backId)
        assertEquals(listOf("trunk_before_a"), afterBack.historyStack)
    }
}
