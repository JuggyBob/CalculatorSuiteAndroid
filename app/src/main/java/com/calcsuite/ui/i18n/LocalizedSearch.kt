package com.calcsuite.ui.i18n

/**
 * Merge of canonical English search results and matches against the localized
 * tool labels. Pure Kotlin: no Android or Compose dependency, so the ranking
 * can be unit-tested on the JVM.
 *
 * ToolRegistry stays canonical and pure; this helper only reorders *ids*. The
 * caller resolves the returned ids back to tools through `ToolRegistry.byId`
 * (or an equivalent lookup) and renders the localized text as usual.
 */
object LocalizedSearch {

    /** The current-locale text searchable for one tool. */
    data class Labels(
        val title: String,
        val description: String,
        val category: String,
        /** Localized synonyms that are not part of the visible title/description. */
        val keywords: List<String> = emptyList(),
    )

    private const val TIER_EXACT_TITLE = 3
    private const val TIER_PREFIX = 2
    private const val TIER_CONTAINS = 1
    private const val TIER_CANONICAL = 0

    /** Whole-query contains matches rank above all-words-only matches. */
    private const val SUB_KEYWORD = 3
    private const val SUB_ALL_WORDS = 4

    private val WHITESPACE = Regex("\\s+")

    /** Filler appended to tool names in several locales; never required (27-F3). */
    private val FILLER_WORDS = setOf(
        "calculator", "calculators", "converter", "tool", "tools", "app",
        "calculatrice", "calculadora", "calcolatrice", "rechner",
    )

    /** Lowercases and strips diacritics (27-F4). */
    private fun fold(text: String): String =
        java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")

    private class Hit(
        val tier: Int,
        /** Ordering inside a tier: 0 = title, 1 = description, 2 = category. */
        val sub: Int,
        /** Position in the canonical result list, used by the canonical tier. */
        val canonicalIndex: Int,
    )

    /**
     * Returns tool ids in display order.
     *
     * The tiers, best first, are: localized exact title, localized title prefix,
     * localized contains (title, then description, then category, then a
     * localized synonym, then the all-words-only match), then the canonical
     * English results in the exact
     * order ToolRegistry returned them.
     * A tool present in both lists appears once, at its best tier; a canonical
     * match is never pushed down by a weaker localized one, and canonical order
     * is preserved inside every tier.
     *
     * @param query the raw user query.
     * @param canonicalIds ids from `ToolRegistry.search(query)`, in its order.
     * @param allIds every known tool id, in catalogue order.
     * @param labels localized text by tool id; ids absent here are English-only.
     */
    fun search(
        query: String,
        canonicalIds: List<String>,
        allIds: List<String>,
        labels: Map<String, Labels>,
    ): List<String> {
        val q = fold(query.trim())
        if (q.isEmpty()) return emptyList()

        val canonicalOrder = LinkedHashMap<String, Int>()
        canonicalIds.forEachIndexed { index, id ->
            canonicalOrder.putIfAbsent(id, index)
        }

        // Seed with canonical hits so a localized match can only bump a tool
        // upward, never displace a canonical exact-title match.
        val hits = LinkedHashMap<String, Hit>()
        canonicalOrder.forEach { (id, index) ->
            hits[id] = Hit(TIER_CANONICAL, 0, index)
        }

        allIds.forEach { id ->
            val label = labels[id] ?: return@forEach
            val title = fold(label.title)
            val description = fold(label.description)
            val category = fold(label.category)
            val keywords = label.keywords.map { fold(it) }
            // Multi-word localized queries are searched the same way as
            // ToolRegistry.search: the whole phrase is tried first, then every
            // whitespace-separated word must appear somewhere in the localized
            // title, description or category.
            val words = q.split(WHITESPACE).filter { it.isNotEmpty() }
            val (tier, sub) = when {
                title == q -> TIER_EXACT_TITLE to 0
                title.startsWith(q) -> TIER_PREFIX to 0
                title.contains(q) -> TIER_CONTAINS to 0
                description.contains(q) -> TIER_CONTAINS to 1
                category.contains(q) -> TIER_CONTAINS to 2
                keywords.any { it.contains(q) } -> TIER_CONTAINS to SUB_KEYWORD
                words.size > 1 && run {
                    // 27-F3: partial credit instead of the all-words veto.
                    // Filler words never count as required; at least half of
                    // the remaining words (and at least one) must appear.
                    val content = words.filter { it !in FILLER_WORDS }
                    val needed = content.ifEmpty { words }
                    val matched = needed.count { w ->
                        title.contains(w) || description.contains(w) ||
                            category.contains(w) || keywords.any { it.contains(w) }
                    }
                    matched >= 1 && matched * 2 >= needed.size
                } -> TIER_CONTAINS to SUB_ALL_WORDS
                else -> return@forEach
            }
            val previous = hits[id]
            if (previous == null || tier > previous.tier || (tier == previous.tier && sub < previous.sub)) {
                hits[id] = Hit(tier, sub, canonicalOrder[id] ?: Int.MAX_VALUE)
            }
        }

        return hits.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Hit>> { it.value.tier }
                    .thenBy { it.value.sub }
                    .thenBy { it.value.canonicalIndex },
            )
            .map { it.key }
    }
}
