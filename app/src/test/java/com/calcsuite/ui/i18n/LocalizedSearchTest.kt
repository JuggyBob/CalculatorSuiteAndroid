package com.calcsuite.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Test

/** JVM tests for the pure merge/ranking helper behind localized tool search. */
class LocalizedSearchTest {

    private fun labels() = mapOf(
        "exact" to LocalizedSearch.Labels("Pourcentage", "Compute a share", "Algèbre"),
        "prefix" to LocalizedSearch.Labels("Pourcentage calculé", "A tool", "Algèbre"),
        "contains" to LocalizedSearch.Labels("Calculer un pourcentage", "A tool", "Algèbre"),
        "description" to LocalizedSearch.Labels("Part", "Express a pourcentage", "Algèbre"),
        "category" to LocalizedSearch.Labels("Autre", "A tool", "Pourcentage"),
        "unrelated" to LocalizedSearch.Labels("Somme", "Add numbers", "Algèbre"),
    )

    private val allIds = listOf("exact", "prefix", "contains", "description", "category", "unrelated")

    @Test
    fun localizedExactPrefixAndContainsRankInTiers() {
        val result = LocalizedSearch.search(
            query = "pourcentage",
            canonicalIds = emptyList(),
            allIds = allIds,
            labels = labels(),
        )
        assertEquals(listOf("exact", "prefix", "contains", "description", "category"), result)
    }

    @Test
    fun englishFallbackUsesCanonicalResultsUnchanged() {
        val canonical = listOf("unrelated", "exact", "description")
        val result = LocalizedSearch.search(
            query = "something english",
            canonicalIds = canonical,
            allIds = allIds,
            labels = emptyMap(),
        )
        assertEquals(canonical, result)
    }

    @Test
    fun duplicateIdsAreMergedAndBumpedToTheirBestTier() {
        // "description" was a weak canonical hit but has a localized title
        // match, so it moves up; "unrelated" has no localized match at all.
        val result = LocalizedSearch.search(
            query = "pourcentage",
            canonicalIds = listOf("unrelated", "description"),
            allIds = allIds,
            labels = labels(),
        )
        assertEquals(
            listOf("exact", "prefix", "contains", "description", "category", "unrelated"),
            result,
        )
    }

    @Test
    fun canonicalOrderIsPreservedInsideOneTier() {
        val result = LocalizedSearch.search(
            query = "pourcentage",
            canonicalIds = listOf("description", "category", "unrelated"),
            allIds = allIds,
            labels = labels(),
        )
        // Both localized matches are "contains" (description before category),
        // and the canonical-only entry stays last.
        assertEquals(
            listOf("exact", "prefix", "contains", "description", "category", "unrelated"),
            result,
        )
    }

    @Test
    fun matchingIsCaseInsensitiveAndTrimsTheQuery() {
        val result = LocalizedSearch.search(
            query = "  POURCENTAGE  ",
            canonicalIds = emptyList(),
            allIds = allIds,
            labels = labels(),
        )
        assertEquals(listOf("exact", "prefix", "contains", "description", "category"), result)
    }

    @Test
    fun emptyQueryReturnsNoResults() {
        val result = LocalizedSearch.search(
            query = "   ",
            canonicalIds = listOf("exact"),
            allIds = allIds,
            labels = labels(),
        )
        assertEquals(emptyList<String>(), result)
    }

    @Test
    fun noMatchReturnsNoResults() {
        val result = LocalizedSearch.search(
            query = "nothing matches this",
            canonicalIds = emptyList(),
            allIds = allIds,
            labels = labels(),
        )
        assertEquals(emptyList<String>(), result)
    }

    @Test
    fun localizedSynonymsFindNestedToolsSuchAsTheItalianTriangle() {
        // "Triangolo" is a shape inside the 2D Shapes tool, not its title.
        val italian = mapOf(
            "geometry.shapes" to LocalizedSearch.Labels(
                title = "Figure 2D",
                description = "Area, perimetro e diagonali di 11 figure piane",
                category = "Geometria",
                keywords = listOf("Square", "Triangolo", "Rombo"),
            ),
            "other.tool" to LocalizedSearch.Labels("Altro", "Niente", "Geometria"),
        )
        val ids = listOf("geometry.shapes", "other.tool")

        assertEquals(
            listOf("geometry.shapes"),
            LocalizedSearch.search("Triangolo", emptyList(), ids, italian),
        )
        // A localized synonym promotes a tool above canonical-only hits but
        // never pushes those hits out of the result list.
        assertEquals(
            listOf("geometry.shapes", "other.tool"),
            LocalizedSearch.search("triangolo", listOf("other.tool"), ids, italian),
        )
        assertEquals(
            emptyList<String>(),
            LocalizedSearch.search("triangolooo", emptyList(), ids, italian),
        )
    }

    @Test
    fun unaccentedQueryMatchesAccentedTitle() {
        // 27-F4: French labels searched without typing the accent.
        val french = mapOf(
            "calculus.integrals" to LocalizedSearch.Labels(
                title = "Int\u00E9grales", description = "Calcul int\u00E9gral", category = "Calcul",
            ),
        )
        val result = LocalizedSearch.search(
            query = "integrale", emptyList(), listOf("calculus.integrals"), french,
        )
        assertEquals(listOf("calculus.integrals"), result)
    }

    @Test
    fun multiWordQueryGivesPartialCredit() {
        // 27-F3: the filler word calculatrice must not veto the IMC match.
        val french = mapOf(
            "health.bmi" to LocalizedSearch.Labels(
                title = "IMC", description = "Indice de masse corporelle", category = "Sant\u00E9",
            ),
        )
        val result = LocalizedSearch.search(
            query = "imc calculatrice", emptyList(), listOf("health.bmi"), french,
        )
        assertEquals(listOf("health.bmi"), result)
    }

    @Test
    fun idsWithoutLabelsAreIgnoredUnlessCanonicallyMatched() {
        val result = LocalizedSearch.search(
            query = "pourcentage",
            canonicalIds = listOf("legacy.id"),
            allIds = allIds + "ghost",
            labels = labels(),
        )
        assertEquals(
            listOf("exact", "prefix", "contains", "description", "category", "legacy.id"),
            result,
        )
    }
}
