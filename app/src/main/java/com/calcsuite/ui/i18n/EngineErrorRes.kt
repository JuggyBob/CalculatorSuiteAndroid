package com.calcsuite.ui.i18n

/**
 * Contract implemented by every per-category engine error registry.
 *
 * Category agents only edit their own `EngineErrorRes<Category>.kt` file and
 * append to their own `strings_errors_<category>.xml`; they never touch this
 * file. Keeping the contract here lets the facade merge all categories and
 * lets the JVM test verify each registry independently.
 */
interface EngineErrorCategoryRegistry {
    /** Stable key -> generated resource id. */
    val IDS: Map<String, Int>

    val keys: Set<String>

    fun idFor(key: String): Int?
}

/**
 * Composite, read-only resource-id registry for engine error messages.
 *
 * [IDS] merges the maps of all nine category registries; [keys] and [idFor]
 * are unchanged from the original single-file API, so existing call sites
 * (for example `EngineErrorText`) and the two migrated geometry errors keep
 * working byte-for-byte. Ids are referenced directly (never via
 * `Resources.getIdentifier`) so lint and the JVM parity test can see them.
 * This object is pure Kotlin: no Context and no Android runtime is needed to
 * read a key or its id.
 */
object EngineErrorRes {
    /** One category registry together with its file/resource suffix. */
    data class Category(val name: String, val registry: EngineErrorCategoryRegistry)

    /**
     * Every category in merge order. Exposed for the JVM tests that check
     * duplicate ownership and per-category parity.
     */
    val categories: List<Category> = listOf(
        Category("geometry", EngineErrorResGeometry),
        Category("datetime", EngineErrorResDatetime),
        Category("other", EngineErrorResOther),
        Category("health", EngineErrorResHealth),
        Category("finance", EngineErrorResFinance),
        Category("electrical", EngineErrorResElectrical),
        Category("convert", EngineErrorResConvert),
        Category("algebra", EngineErrorResAlgebra),
        Category("calculus", EngineErrorResCalculus),
    )

    val IDS: Map<String, Int> = categories.fold(emptyMap<String, Int>()) { all, category ->
        all + category.registry.IDS
    }

    val keys: Set<String> get() = IDS.keys

    fun idFor(key: String): Int? = IDS[key]
}
