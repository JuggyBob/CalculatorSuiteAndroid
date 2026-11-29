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
 * The list of resistors of a series or parallel calculation.
 *
 * The list is as long as the user needs: there is no limit on it, and every
 * resistor can be taken away again.
 */
@Composable
fun ResistorListPanel(
    title: String,
    parallel: Boolean,
    initial: List<Pair<String, String>> = listOf("100" to "100", "200" to "200"),
) {
    var voltage by rememberSaveable { mutableStateOf("12") }
    var prefix by rememberSaveable { mutableStateOf("none") }
    val resistors = remember {
        mutableStateListOf<ResistorInput>().apply {
            initial.forEach { add(ResistorInput(it.first, it.second)) }
        }
    }
    var next by remember { mutableStateOf(initial.size + 1) }

    val v = ElectricalUnits.toBaseOrNull(Num.parseOrNull(voltage), prefix)
    val values = resistors.mapNotNull { resistor ->
        Num.parseOrNull(resistor.value)?.let { resistor.label to it }
    }
    val result: CalcResult<CalculatorResult>? = remember(resistors.size, values, v, parallel) {
        if (v == null || values.isEmpty()) {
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
    var next by remember { mutableStateOf(1) }
    val items = remember {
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
                    onRemove = {
                        items.removeAt(index)
                        onChanged()
                    },
                )
            }
        }
        val canAdd = NetworkLimits.canAdd(depth, items.size, items.size)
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
                enabled = canAdd,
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
                enabled = canAdd,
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
