package com.calcsuite.ui.screens

import com.calcsuite.ui.i18n.LocalizedSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Batch J (27-F5/F6/F14): ranked-order preservation, catalogue-ordered
 * favourites, and searchable Scientific/AI destinations. The destination
 * rows are Compose; the merge/ranking they rely on is the pure
 * [LocalizedSearch], exercised here with the same label shape the
 * destinationSearchLabels() composable builds.
 */
class BatchJToolsSearchTest {

    // ---- 27-F14: favourites strip order ----

    @Test fun favouritesFollowCatalogueOrderNotSetOrder27_F14() {
        val catalogue = listOf("a.one", "b.two", "c.three", "d.four")
        assertEquals(
            listOf("a.one", "c.three", "d.four"),
            favouritesInCatalogueOrder(setOf("d.four", "a.one", "c.three"), catalogue),
        )
    }

    @Test fun unknownFavouritesAreDroppedAndEmptyStaysEmpty27_F14() {
        val catalogue = listOf("a.one", "b.two")
        assertEquals(emptyList<String>(), favouritesInCatalogueOrder(emptySet(), catalogue))
        assertEquals(
            listOf("b.two"),
            favouritesInCatalogueOrder(setOf("gone.tool", "b.two"), catalogue),
        )
        assertEquals(emptyList<String>(), favouritesInCatalogueOrder(setOf("x"), emptyList()))
    }

    // ---- 27-F5: synthetic destinations in the merged search ----

    private fun destinationLabels(): Map<String, LocalizedSearch.Labels> = mapOf(
        SCIENTIFIC_DESTINATION_ID to LocalizedSearch.Labels(
            title = "Scientific calculator",
            description = "The full scientific keypad with trigonometry, powers, logs and constants",
            category = "",
            keywords = listOf("scientific", "scientific calculator"),
        ),
        AI_DESTINATION_ID to LocalizedSearch.Labels(
            title = "AI problem solver",
            description = "Photo \u2192 correct tool",
            category = "",
            keywords = listOf("ai", "ai solver", "ai problem solver", "photo solver", "solve photo"),
        ),
        "finance.loan" to LocalizedSearch.Labels(
            title = "Loan calculator",
            description = "Payments and interest",
            category = "Finance",
        ),
    )

    private fun searchIds(query: String): List<String> = LocalizedSearch.search(
        query = query,
        canonicalIds = listOf("finance.loan"),
        allIds = listOf("finance.loan", SCIENTIFIC_DESTINATION_ID, AI_DESTINATION_ID),
        labels = destinationLabels(),
    )

    @Test fun scientificDestinationIsFoundByItsNames27_F5() {
        assertTrue(searchIds("scientific").contains(SCIENTIFIC_DESTINATION_ID))
        assertTrue(searchIds("scientific calculator").contains(SCIENTIFIC_DESTINATION_ID))
    }

    @Test fun aiDestinationIsFoundByItsNames27_F5() {
        assertTrue(searchIds("ai solver").contains(AI_DESTINATION_ID))
        assertTrue(searchIds("ai").contains(AI_DESTINATION_ID))
        assertTrue(searchIds("photo solver").contains(AI_DESTINATION_ID))
        assertTrue(searchIds("solve photo").contains(AI_DESTINATION_ID))
    }

    @Test fun ordinaryQueriesStillFindTools27_F5() {
        assertTrue(searchIds("loan").contains("finance.loan"))
        assertFalse(searchIds("loan").contains(AI_DESTINATION_ID))
    }

    // ---- 27-F6: no category regrouping in Tools search ----

    @Test fun toolsSearchKeepsRankedOrderWithHeaders27_F6() {
        val source = File(sourceRoot(), "ui/screens/ToolsScreen.kt").readText()
        assertFalse(
            "results must not be re-grouped by category",
            source.contains("groupBy { it.category }"),
        )
        assertTrue(source.contains("ToolsRow.Header(tool.category, occurrence)"))
        assertTrue(source.contains("favouritesInCatalogueOrder(favorites"))
        assertTrue(source.contains("destinationSearchLabels()"))
    }

    @Test fun legacySearchScreenAlsoOffersDestinations27_F5() {
        val source = File(sourceRoot(), "ui/screens/SearchScreen.kt").readText()
        assertTrue(source.contains("onOpenScientific"))
        assertTrue(source.contains("SCIENTIFIC_DESTINATION_ID"))
        assertTrue(source.contains("destinationSearchLabels()"))
    }

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }
}
