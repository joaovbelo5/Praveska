package br.praveska.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextFieldDefaults
import br.praveska.model.HelpContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/**
 * Botão de ajuda contextual: abre o tópico certo da ajuda embutida num
 * diálogo, sem sair da tela. Usado nas telas complexas.
 */
@Composable
fun HelpButton(topicId: String, label: String = "? Ajuda") {
    var open by remember { mutableStateOf(false) }
    val topic = HelpContent.byId(topicId)
    TextButton(
        onClick = { open = true },
        modifier = Modifier.heightIn(min = 48.dp),
    ) { Text(label) }
    if (open && topic != null) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(topic.title) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(topic.body, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text("Entendi") }
            },
        )
    }
}

/**
 * Busca em pílula (R1): campo arredondado com lupa e limpar, para as
 * telas de lista. Alvo de toque confortável e rótulo para leitor de tela.
 */
@Composable
fun SearchPill(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder) },
        leadingIcon = {
            Icon(PraveskaIcons.Search, contentDescription = null)
        },
        trailingIcon = if (value.isNotEmpty()) {
            {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(PraveskaIcons.Close, contentDescription = "Limpar busca")
                }
            }
        } else {
            null
        },
        singleLine = true,
        shape = PraveskaShapes.pill,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            disabledIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
        ),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
    )
}

/**
 * Botão flutuante estendido da ação principal da tela (R1): mostra o
 * rótulo no topo da lista e encolhe para só o ícone ao rolar, com a
 * mola da fundação. O rótulo continua acessível ao leitor de tela.
 */
@Composable
fun ShrinkingFab(
    label: String,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animated = PraveskaMotion.animationsEnabled()
    ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        shape = PraveskaShapes.pill,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Icon(PraveskaIcons.Add, contentDescription = label)
        AnimatedVisibility(
            visible = expanded,
            enter = if (animated) {
                expandHorizontally(PraveskaMotion.spatial()) + fadeIn(PraveskaMotion.effects())
            } else {
                expandHorizontally(androidx.compose.animation.core.tween(0)) +
                    fadeIn(androidx.compose.animation.core.tween(0))
            },
            exit = if (animated) {
                shrinkHorizontally(PraveskaMotion.spatial()) + fadeOut(PraveskaMotion.effects())
            } else {
                shrinkHorizontally(androidx.compose.animation.core.tween(0)) +
                    fadeOut(androidx.compose.animation.core.tween(0))
            },
        ) {
            Text(
                label,
                style = PraveskaType.labelLargeEmphasized,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/**
 * Estado vazio útil: forma-assinatura, explicação e ação direta (R1).
 */
@Composable
fun EmptyState(
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .background(
                    MaterialTheme.colorScheme.primaryContainer,
                    PraveskaShapes.cookie,
                ),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            Icon(
                PraveskaIcons.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = PraveskaType.titleMediumEmphasized)
        Spacer(Modifier.height(6.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onAction,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(actionLabel) }
        }
    }
}

@Composable
fun LabeledField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    hint: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = hint?.let { { Text(it) } },
        singleLine = singleLine,
        shape = PraveskaShapes.medium,
        modifier = modifier.fillMaxWidth(),
    )
}

/** Campo numérico que aceita vírgula decimal (pt-BR). */
@Composable
fun NumberField(
    label: String,
    value: Double,
    onChange: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by remember(value) {
        mutableStateOf(
            if (value == value.toLong().toDouble()) value.toLong().toString()
            else value.toString().replace('.', ','),
        )
    }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw
            raw.replace(',', '.').toDoubleOrNull()?.let(onChange)
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = PraveskaShapes.medium,
        modifier = modifier,
    )
}

/**
 * Stepper expressivo (R2): botões redondos grandes de −/+, valor em
 * pílula tabular no meio, alvo de toque de 48dp e descrição para leitor
 * de tela. Usado em linhas pautadas, dígitos da matrícula e afins.
 */
@Composable
fun IntStepper(
    label: String,
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        StepperButtons(
            valueText = value.toString(),
            label = label,
            minusEnabled = value > range.first,
            plusEnabled = value < range.last,
            onMinus = { onChange((value - 1).coerceIn(range)) },
            onPlus = { onChange((value + 1).coerceIn(range)) },
        )
    }
}

/** Stepper decimal (tamanho da fonte, entrelinha) com passo configurável. */
@Composable
fun DecimalStepper(
    label: String,
    value: Double,
    range: ClosedFloatingPointRange<Double>,
    step: Double,
    format: (Double) -> String,
    onChange: (Double) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        StepperButtons(
            valueText = format(value),
            label = label,
            minusEnabled = value > range.start + 1e-9,
            plusEnabled = value < range.endInclusive - 1e-9,
            onMinus = { onChange((value - step).coerceIn(range)) },
            onPlus = { onChange((value + step).coerceIn(range)) },
        )
    }
}

@Composable
private fun StepperButtons(
    valueText: String,
    label: String,
    minusEnabled: Boolean,
    plusEnabled: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepperButton("−", "Diminuir $label", minusEnabled, onMinus)
        Surface(
            shape = PraveskaShapes.pill,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.padding(horizontal = 6.dp),
        ) {
            Text(
                valueText,
                style = PraveskaType.tabularTitle,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    .semantics { contentDescription = "$label: $valueText" },
            )
        }
        StepperButton("+", "Aumentar $label", plusEnabled, onPlus)
    }
}

@Composable
private fun StepperButton(
    symbol: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = PraveskaShapes.pill,
        color = if (enabled) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        contentColor = if (enabled) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier.size(48.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(symbol, style = MaterialTheme.typography.titleLarge)
        }
    }
}

/**
 * Escolha segmentada expressiva (R2, substitui os chips soltos): botões
 * conectados em pílula, o escolhido em primaryContainer com ✓ e texto
 * enfatizado (cor + símbolo + texto, nunca só cor), alvo de 48dp e
 * papel de radio para leitor de tela. Quebra em várias linhas quando há
 * muitas opções (fontes, turmas, posições).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChoiceChips(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(vertical = 4.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected = selected == value
            Surface(
                shape = PraveskaShapes.pill,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                contentColor = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.heightIn(min = 48.dp)
                    .then(
                        if (isSelected) {
                            Modifier.border(
                                1.5.dp,
                                MaterialTheme.colorScheme.primary,
                                PraveskaShapes.pill,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                    ) { onSelect(value) },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    if (isSelected) {
                        Icon(
                            PraveskaIcons.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp).padding(end = 2.dp),
                        )
                    }
                    Text(
                        label,
                        style = if (isSelected) {
                            PraveskaType.labelLargeEmphasized
                        } else {
                            MaterialTheme.typography.labelLarge
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = PraveskaType.titleMediumEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
    )
}
