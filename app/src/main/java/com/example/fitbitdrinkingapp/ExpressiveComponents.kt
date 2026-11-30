package com.example.fitbitdrinkingapp

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.NumberFormat

/** Whether every label fits on one line, so a layout can stack instead of clipping text. */
@Composable
internal fun labelsFit(labels: List<String>, style: TextStyle, available: Dp): Boolean {
    val measurer = rememberTextMeasurer()
    val availablePx = with(LocalDensity.current) { available.roundToPx() }
    return labels.all {
        measurer.measure(it, style, softWrap = false, maxLines = 1).size.width <= availablePx
    }
}

internal class Choice<T>(val value: T, val label: String, val shortLabel: String = label)

/** A single-select connected button group that spans its container. */
@Composable
internal fun <T> ConnectedChoices(
    choices: List<Choice<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer
) {
    val itemPadding = 8.dp
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gaps = ButtonGroupDefaults.ConnectedSpaceBetween * (choices.size - 1)
        val labelWidth = (maxWidth - gaps) / choices.size - itemPadding * 2
        val fullLabels = labelsFit(
            choices.map { it.label }, MaterialTheme.typography.labelLarge, labelWidth
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            modifier = Modifier.fillMaxWidth().selectableGroup()
        ) {
            choices.forEachIndexed { index, choice ->
                ToggleButton(
                    checked = choice.value == selected,
                    onCheckedChange = { onSelect(choice.value) },
                    shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        choices.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    colors = ToggleButtonDefaults.colors(containerColor = containerColor),
                    contentPadding = PaddingValues(horizontal = itemPadding),
                    modifier = Modifier.weight(1f).semantics { role = Role.RadioButton }
                ) {
                    Text(
                        text = if (fullLabels) choice.label else choice.shortLabel,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.semantics { contentDescription = choice.label }
                    )
                }
            }
        }
    }
}

/** A list icon held in an expressive Material shape. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ShapedIcon(
    @DrawableRes icon: Int,
    containerColor: Color,
    contentColor: Color
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(44.dp)
            .clip(MaterialShapes.Cookie9Sided.toShape())
            .background(containerColor)
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
internal fun SectionHeader(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleMediumEmphasized,
        modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() }
    )
}

@Composable
internal fun formatNumber(value: Int): String {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    return formatter.format(value)
}

@Composable
internal fun volumeLabel(volumeMl: Int): String =
    stringResource(R.string.volume_ml, formatNumber(volumeMl))
