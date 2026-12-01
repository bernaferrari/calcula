package com.bernaferrari.calculator.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.bernaferrari.calculator.domain.library.CONSTANTS
import com.bernaferrari.calculator.domain.library.Constant
import com.bernaferrari.calculator.domain.library.ConstantGroup
import com.bernaferrari.calculator.domain.math.Decimal
import com.bernaferrari.calculator.domain.math.NumberFormatter
import com.bernaferrari.calculator.ui.calculator.DisplayFormatter
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import com.bernaferrari.calculator.resources.*

// Constant values never change; format them once instead of parsing on every recomposition.
private val FormattedConstants: Map<String, String> = CONSTANTS.associate {
    it.id to NumberFormatter.format(Decimal(it.value.replace('−', '-')), 10)
}

@Composable
internal fun ConstantsTab(formatter: DisplayFormatter, onPick: (Constant) -> Unit) {
    var query by remember { mutableStateOf("") }
    val names = CONSTANTS.associate { it.id to stringResource(it.name()) }
    val shown = CONSTANTS.filter {
        query.isBlank() || names.getValue(it.id).contains(query.trim(), ignoreCase = true) || it.symbol.contains(query.trim(), ignoreCase = true)
    }
    Column {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text(stringResource(Res.string.library_search)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            ConstantGroup.entries.forEach { group ->
                val items = shown.filter { it.group == group }
                if (items.isEmpty()) return@forEach
                item(key = group) { GroupHeader(stringResource(group.title())) }
                items(items, key = { it.id }) { c ->
                    ListItem(
                        supportingContent = {
                            Text(
                                formatter.number(FormattedConstants.getValue(c.id)) + if (c.unit.isEmpty()) "" else "  ${c.unit}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        leadingContent = { Symbol(c.symbol) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { onPick(c) },
                    ) { Text(names.getValue(c.id)) }
                }
            }
        }
    }
}

internal fun ConstantGroup.title(): StringResource = when (this) {
    ConstantGroup.MATH -> Res.string.constants_math
    ConstantGroup.PHYSICS -> Res.string.constants_physics
    ConstantGroup.CHEMISTRY -> Res.string.constants_chemistry
    ConstantGroup.ASTRONOMY -> Res.string.constants_astronomy
}

fun Constant.name(): StringResource = when (id) {
    "pi" -> Res.string.constant_pi
    "e" -> Res.string.constant_e
    "phi" -> Res.string.constant_phi
    "sqrt2" -> Res.string.constant_sqrt2
    "gamma" -> Res.string.constant_gamma
    "c" -> Res.string.constant_c
    "g" -> Res.string.constant_g
    "gconst" -> Res.string.constant_gconst
    "h" -> Res.string.constant_h
    "hbar" -> Res.string.constant_hbar
    "qe" -> Res.string.constant_qe
    "me" -> Res.string.constant_me
    "mp" -> Res.string.constant_mp
    "kb" -> Res.string.constant_kb
    "eps0" -> Res.string.constant_eps0
    "mu0" -> Res.string.constant_mu0
    "sigma" -> Res.string.constant_sigma
    "na" -> Res.string.constant_na
    "r" -> Res.string.constant_r
    "f" -> Res.string.constant_f
    "u" -> Res.string.constant_u
    "atm" -> Res.string.constant_atm
    "au" -> Res.string.constant_au
    "ly" -> Res.string.constant_ly
    "pc" -> Res.string.constant_pc
    "msun" -> Res.string.constant_msun
    "mearth" -> Res.string.constant_mearth
    else -> Res.string.constant_rearth
}
