package com.calcsuite.ui.tools.electrical

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.electrical.CalculatorResult
import com.calcsuite.engine.electrical.ElectricalCalculators
import com.calcsuite.engine.electrical.ElectricalUnits
import com.calcsuite.engine.electrical.ResistorNetwork
import com.calcsuite.ui.components.ActionButton
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import java.math.BigDecimal

/**
 * Practical bounds for a mixed network. A pasted or deeply nested tree must
 * not be allowed to grow until walking it exhausts the stack or the heap.
 */
object NetworkLimits {
    const val MAX_ITEMS_PER_LEVEL = 20
    const val MAX_TOTAL_ITEMS = 60
    const val MAX_DEPTH = 4

    /** Whether another part may be added at this depth. */
    fun canAdd(depth: Int, levelSize: Int, total: Int): Boolean =
        depth < MAX_DEPTH && levelSize < MAX_ITEMS_PER_LEVEL && total < MAX_TOTAL_ITEMS

    /** Counts resistors and groups in a whole tree. */
    fun count(items: List<NetworkItem>): Int = items.sumOf { item ->
        if (item is NetworkGroup) 1 + count(item.children) else 1
    }
}

/**
 * One resistor in the list.
 *
 * The name it is given never changes, so that removing one resistor does
 * not rename the others. The value is immutable: edits replace the object in
 * the list, so a remembered derivation cannot keep looking at a stale item.
 */
data class ResistorInput(val label: String, val value: String)

/**
 * 16-F16: every row parsed, or null. One blank/invalid row used to be
 * silently dropped by mapNotNull and the total recomputed over the
 * remaining resistors as if that were the intended circuit; now the
 * panel shows its fill-values note instead. Empty also maps to null.
 */
internal fun allResistorValuesOrNull(resistors: List<ResistorInput>): List<Pair<String, BigDecimal>>? {
    if (resistors.isEmpty()) return null
    val parsed = resistors.map { resistor -> Num.parseOrNull(resistor.value)?.let { resistor.label to it } }
    return if (parsed.any { it == null }) null else parsed.filterNotNull()
}

/** 16-F12: the resistor list survives recreation like the saveable voltage already did. */
private val ResistorInputListSaver = listSaver<SnapshotStateList<ResistorInput>, String>(
    save = { list -> list.flatMap { listOf(it.label, it.value) } },
    restore = { tokens ->
        mutableStateListOf<ResistorInput>().apply {
            tokens.chunked(2).forEach { pair -> if (pair.size == 2) add(ResistorInput(pair[0], pair[1])) }
        }
    },
)

/**
 * 16-F12: flat token encoding of a whole mixed-network tree (R/label/value
 * for resistors, G/label/kind ... E for groups), so the tree can ride in a
 * list saver. Tokens are separate strings, so user text needs no escaping.
 */
internal fun encodeNetworkItems(items: List<NetworkItem>): List<String> {
    val out = mutableListOf<String>()
    fun walk(list: List<NetworkItem>) {
        for (item in list) {
            when (item) {
                is NetworkResistor -> {
                    out += "R"
                    out += item.label
                    out += item.value
                }
                is NetworkGroup -> {
                    out += "G"
                    out += item.label
                    out += item.kind.name
                    walk(item.children)
                    out += "E"
                }
            }
        }
    }
    walk(items)
    return out
}

/** Inverse of [encodeNetworkItems]; truncated/unknown tokens are tolerated. */
internal fun decodeNetworkItems(tokens: List<String>): List<NetworkItem> {
    var pos = 0
    fun parseList(): List<NetworkItem> {
        val out = mutableListOf<NetworkItem>()
        while (pos < tokens.size) {
            when (tokens[pos]) {
                "R" -> {
                    if (pos + 2 >= tokens.size) {
                        pos = tokens.size
                    } else {
                        out += NetworkResistor(tokens[pos + 1], tokens[pos + 2])
                        pos += 3
                    }
                }
                "G" -> {
                    if (pos + 2 >= tokens.size) {
                        pos = tokens.size
                    } else {
                        val label = tokens[pos + 1]
                        val kind = GroupKind.entries.firstOrNull { it.name == tokens[pos + 2] } ?: GroupKind.SERIES
                        pos += 3
                        val children = parseList()
                        out += NetworkGroup(
                            label,
                            kind,
                            mutableStateListOf<NetworkItem>().apply { addAll(children) },
                        )
                    }
                }
                "E" -> {
                    pos++
                    return out
                }
                else -> pos++
            }
        }
        return out
    }
    return parseList()
}

/** 16-F12: the mixed tree (including nested group children) survives recreation. */
private val NetworkItemListSaver = listSaver<SnapshotStateList<NetworkItem>, String>(
    save = { encodeNetworkItems(it) },
    restore = { tokens -> mutableStateListOf<NetworkItem>().apply { addAll(decodeNetworkItems(tokens)) } },
)

/**
 * The list of resistors of a series or parallel calculation.
 *
 * The list grows up to [NetworkLimits.MAX_ITEMS_PER_LEVEL] entries (16-F17:
 * the cap is enforced by the Add button and the comment now says so), and
 * every resistor can be taken away again.
 */
@Composable
fun ResistorListPanel(
    title: String,
    parallel: Boolean,
    initial: List<Pair<String, String>> = listOf("100" to "100", "200" to "200"),
) {
    var voltage by rememberSaveable { mutableStateOf("12") }
    var prefix by rememberSaveable { mutableStateOf("none") }
    // 16-F12: saveable, matching the voltage/prefix fields above.
    val resistors = rememberSaveable(saver = ResistorInputListSaver) {
        mutableStateListOf<ResistorInput>().apply {
            initial.forEach { add(ResistorInput(it.first, it.second)) }
        }
    }
    var next by rememberSaveable { mutableStateOf(initial.size + 1) }

    val v = ElectricalUnits.toBaseOrNull(Num.parseOrNull(voltage), prefix)
    // 16-F16: any blank/invalid row suppresses the result (fill-values
    // note below) instead of computing over a silently reduced subset.
    val values = allResistorValuesOrNull(resistors)
    val result: CalcResult<CalculatorResult>? = remember(resistors.size, values, v, parallel) {
        if (v == null || values == null) {
            null
        } else if (parallel) {
            ElectricalCalculators.parallel(values, v)
        } else {
            ElectricalCalculators.series(values, v)
        }
    }

    SectionCard(title = title) {
        NumberField(
            label = stringResource(R.string.tools_electrical_source_voltage_label),
            value = voltage,
            onValueChange = { voltage = it },
        )
        SegmentedChoice(
            label = stringResource(R.string.tools_electrical_si_prefix),
            options = ElectricalUnits.prefixes.map { it.id to it.shortLabel },
            selected = prefix,
            onSelect = { prefix = it },
        )
        for (index in resistors.indices) {
            val resistor = resistors[index]
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NumberField(
                    label = stringResource(R.string.tools_electrical_resistor_label, resistor.label),
                    value = resistor.value,
                    onValueChange = { resistors[index] = ResistorInput(resistor.label, it) },
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { resistors.removeAt(index) },
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.tools_electrical_take_away_cd, resistor.label),
                    )
                }
            }
        }
        ActionButton(
            text = stringResource(R.string.tools_electrical_add_resistor),
            onClick = {
                resistors.add(ResistorInput("R$next", "100"))
                next++
            },
            icon = Icons.Filled.Add,
            enabled = resistors.size < NetworkLimits.MAX_ITEMS_PER_LEVEL,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    when (result) {
        null -> InfoNote(stringResource(R.string.tools_electrical_fill_values))
        is CalcResult.Err -> InfoNote(localizedElectricalError(result.error))
        is CalcResult.Ok -> CalculatorResultCard(result.value)
    }
}

/**
 * How the parts of a mixed network are joined.
 */
enum class GroupKind(@StringRes val labelRes: Int, @StringRes val shortLabelRes: Int) {
    SERIES(R.string.tools_electrical_group_in_series, R.string.tools_electrical_group_series),
    PARALLEL(R.string.tools_electrical_group_in_parallel, R.string.tools_electrical_group_parallel),
}

/**
 * One part of a mixed network: a resistor, or a group of parts.
 */
sealed interface NetworkItem {
    val label: String
}

/** One resistor of a mixed network. Edits replace it in the owning list. */
data class NetworkResistor(override val label: String, val value: String) : NetworkItem

/** A group of parts, joined in series or in parallel. */
class NetworkGroup(
    override val label: String,
    val kind: GroupKind,
    val children: SnapshotStateList<NetworkItem>,
) : NetworkItem

/**
 * The mixed network: a tree of resistors and groups.
 *
 * The user says how the parts are joined, by making a series group or a
 * parallel group, and the groups may hold other groups.
 */
@Composable
fun MixedNetworkPanel() {
    var voltage by rememberSaveable { mutableStateOf("12") }
    var next by rememberSaveable { mutableStateOf(1) }
    // 16-F12: saveable tree, matching the voltage field above.
    val items = rememberSaveable(saver = NetworkItemListSaver) {
        mutableStateListOf<NetworkItem>().apply {
            add(NetworkResistor("R1", "100"))
            add(NetworkResistor("R2", "200"))
        }
    }
    // Editing a resistor inside a group leaves the top-level item count and
    // contents unchanged, so a remembered derivation keyed on those used to
    // stay stale. Every edit anywhere in the tree bumps this revision.
    var revision by remember { mutableStateOf(0) }
    val onChanged: () -> Unit = { revision++ }

    val network = remember(revision) { toNetwork(items) }
    val v = Num.parseOrNull(voltage)
    val result = remember(network, v) {
        if (network == null) null else ElectricalCalculators.network(network, v)
    }

    SectionCard(title = stringResource(R.string.tools_electrical_mixed_network_title)) {
        Text(
            stringResource(R.string.tools_electrical_mixed_network_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        NetworkItems(
            items = items,
            next = next,
            onNext = { next = it },
            onChanged = onChanged,
            modifier = Modifier.padding(top = 8.dp),
        )
        NumberField(
            label = stringResource(R.string.tools_electrical_source_voltage_label),
            value = voltage,
            onValueChange = { voltage = it },
            modifier = Modifier.padding(top = 8.dp),
        )
    }

    when (result) {
        null -> InfoNote(stringResource(R.string.tools_electrical_fill_values))
        is CalcResult.Err -> InfoNote(localizedElectricalError(result.error))
        is CalcResult.Ok -> CalculatorResultCard(result.value)
    }
}

/**
 * The list of parts of a mixed network, and the groups inside it.
 */
@Composable
private fun NetworkItems(
    items: SnapshotStateList<NetworkItem>,
    next: Int,
    onNext: (Int) -> Unit,
    onChanged: () -> Unit,
    depth: Int = 0,
    modifier: Modifier = Modifier,
    // 16-F17: whole-tree total for the add-time cap. Defaults to counting
    // this level's tree (correct at the root); nested calls receive the
    // root total threaded through GroupBox.
    totalItems: Int = NetworkLimits.count(items),
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (index in items.indices) {
            when (val item = items[index]) {
                is NetworkResistor -> Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NumberField(
                        label = stringResource(R.string.tools_electrical_resistor_label, item.label),
                        value = item.value,
                        onValueChange = {
                            items[index] = item.copyValue(it)
                            onChanged()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = {
                        items.removeAt(index)
                        onChanged()
                    }) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.tools_electrical_take_away_cd, item.label),
                        )
                    }
                }
                is NetworkGroup -> GroupBox(
                    group = item,
                    next = next,
                    onNext = onNext,
                    onChanged = onChanged,
                    depth = depth + 1,
                    totalItems = totalItems,
                    onRemove = {
                        items.removeAt(index)
                        onChanged()
                    },
                )
            }
        }
        // 16-F17: the third argument is the whole-tree total, not the level
        // size again; a group adds two items (itself plus its first
        // resistor), so its gate asks for total + 1 headroom.
        val canAdd = NetworkLimits.canAdd(depth, items.size, totalItems)
        val canAddGroup = NetworkLimits.canAdd(depth, items.size, totalItems + 1)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(
                text = stringResource(R.string.tools_electrical_add_resistor),
                onClick = {
                    items.add(NetworkResistor("R$next", "100"))
                    onNext(next + 1)
                    onChanged()
                },
                icon = Icons.Filled.Add,
                enabled = canAdd,
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(
                text = stringResource(R.string.tools_electrical_add_series_group),
                onClick = {
                    items.add(
                        NetworkGroup(
                            label = "G$next",
                            kind = GroupKind.SERIES,
                            children = mutableStateListOf<NetworkItem>().apply {
                                add(NetworkResistor("R${next + 1}", "100"))
                            },
                        ),
                    )
                    onNext(next + 1)
                    onChanged()
                },
                icon = Icons.Filled.Add,
                enabled = canAddGroup,
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                text = stringResource(R.string.tools_electrical_add_parallel_group),
                onClick = {
                    items.add(
                        NetworkGroup(
                            label = "G$next",
                            kind = GroupKind.PARALLEL,
                            children = mutableStateListOf<NetworkItem>().apply {
                                add(NetworkResistor("R${next + 1}", "100"))
                            },
                        ),
                    )
                    onNext(next + 1)
                    onChanged()
                },
                icon = Icons.Filled.Add,
                enabled = canAddGroup,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * One group of a mixed network, and the parts inside it.
 */
@Composable
private fun GroupBox(
    group: NetworkGroup,
    next: Int,
    onNext: (Int) -> Unit,
    onChanged: () -> Unit,
    depth: Int = 1,
    onRemove: () -> Unit,
    totalItems: Int = NetworkLimits.count(group.children),
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(
                    R.string.tools_electrical_group_header,
                    group.label,
                    stringResource(group.kind.labelRes),
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = stringResource(R.string.tools_electrical_take_away_cd, group.label),
                )
            }
        }
        NetworkItems(
            items = group.children,
            next = next,
            onNext = onNext,
            onChanged = onChanged,
            depth = depth,
            totalItems = totalItems,
        )
    }
}

/**
 * A new resistor object with the new value. Returning a new instance (rather
 * than mutating and returning `this`) lets the list observe the change.
 */
private fun NetworkResistor.copyValue(value: String): NetworkResistor =
    NetworkResistor(label, value)

/**
 * The list of parts, as the network the engine works with.
 */
private fun toNetwork(items: List<NetworkItem>): ResistorNetwork? {
    if (items.isEmpty() || NetworkLimits.count(items) > NetworkLimits.MAX_TOTAL_ITEMS) return null
    val parts = items.map { item ->
        when (item) {
            is NetworkResistor -> {
                val value = Num.parseOrNull(item.value) ?: return null
                ResistorNetwork.Resistor(item.label, value as BigDecimal)
            }
            is NetworkGroup -> {
                val inside = toNetwork(item.children) ?: return null
                when (item.kind) {
                    GroupKind.SERIES -> ResistorNetwork.Series(listOf(inside))
                    GroupKind.PARALLEL -> ResistorNetwork.Parallel(listOf(inside))
                }
            }
        }
    }
    return ResistorNetwork.Series(parts)
}
