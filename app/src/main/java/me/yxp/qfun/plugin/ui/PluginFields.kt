package me.yxp.qfun.plugin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.yxp.qfun.R
import me.yxp.qfun.ui.components.atoms.ActionButton
import me.yxp.qfun.ui.components.atoms.ActionButtonStyle
import me.yxp.qfun.ui.components.atoms.ConfigButton
import me.yxp.qfun.ui.components.atoms.DialogTextField
import me.yxp.qfun.ui.components.atoms.LoadingIndicator
import me.yxp.qfun.ui.components.atoms.SocialButton
import me.yxp.qfun.ui.components.atoms.QFunCard
import me.yxp.qfun.ui.components.listitems.ActionItem
import me.yxp.qfun.ui.components.listitems.CommonActionCard
import me.yxp.qfun.ui.components.listitems.SelectionItem
import me.yxp.qfun.ui.components.listitems.SwitchActionCard
import me.yxp.qfun.ui.components.listitems.SwitchItem
import me.yxp.qfun.ui.components.molecules.AnimatedListItem
import me.yxp.qfun.ui.components.molecules.EmptyStateView
import kotlin.math.roundToInt
import me.yxp.qfun.ui.core.theme.AccentBlue
import me.yxp.qfun.ui.core.theme.AccentRed
import me.yxp.qfun.ui.core.theme.Dimens
import me.yxp.qfun.ui.core.theme.QFunTheme

@Composable
internal fun PluginFields(
    fields: List<DialogItem>,
    state: FormState,
    choose: (DialogAction) -> Unit,
    edit: (String, Any) -> Unit,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(0.dp)
) {
    val values = state.values
    LazyColumn(modifier.fillMaxWidth(), contentPadding = padding) {
        var index = 0
        while (index < fields.size) {
            val position = index++
            when (val field = fields[position]) {
                is DialogItem.Choice -> {
                    if (field.label.isNotBlank()) item { SectionTitle(field.label) }
                    itemsIndexed(field.options) { option, label ->
                        val value = values.getValue(field.key)
                        val checked = if (value is Set<*>) option in value else option == value
                        SelectionItem(
                            title = label, subtitle = "", isSelected = checked,
                            modifier = Modifier.semantics {
                                selected = checked
                                role = if (field.multiple) Role.Checkbox else Role.RadioButton
                            },
                            onClick = {
                                val current = values.getValue(field.key)
                                edit(field.key, if (current is Set<*>) {
                                    if (option in current) current - option else current + option
                                } else option)
                            }
                        )
                    }
                }
                is DialogItem.Icon -> {
                    val icons = mutableListOf(field)
                    while (fields.getOrNull(index) is DialogItem.Icon) {
                        icons += fields[index++] as DialogItem.Icon
                    }
                    item {
                        FlowRow(
                            Modifier.fillMaxWidth().padding(vertical = Dimens.PaddingSmall),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            for (icon in icons) {
                                SocialButton(icon.icon.resource(), icon.action.label, { choose(icon.action) })
                            }
                        }
                    }
                }
                is DialogItem.Text -> item {
                    Text(
                        field.message, fontSize = 15.sp, lineHeight = 22.sp,
                        color = QFunTheme.colors.textSecondary,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                is DialogItem.Section -> item { SectionTitle(field.title) }
                DialogItem.Divider -> item {
                    HorizontalDivider(
                        Modifier.padding(vertical = Dimens.PaddingSmall),
                        color = QFunTheme.colors.textSecondary.copy(alpha = 0.15f)
                    )
                }
                is DialogItem.Input -> item(key = field.key) {
                    DialogTextField(
                        value = values.getValue(field.key) as String,
                        onValueChange = { edit(field.key, it) },
                        keyboardType = field.kind.keyboard(), singleLine = field.kind != InputKind.MULTILINE,
                        label = field.label, hint = field.hint,
                        modifier = Modifier.padding(vertical = Dimens.PaddingSmall)
                    )
                }
                is DialogItem.Toggle -> item {
                    val checked = values.getValue(field.key) as Boolean
                    val change: (Boolean) -> Unit = { edit(field.key, it) }
                    if (field.card) {
                        SwitchActionCard(
                            field.label, checked, change, subtitle = field.description,
                            modifier = Modifier.padding(vertical = 5.dp)
                        )
                    } else {
                        SwitchItem(
                            field.label, checked, change, description = field.description
                        )
                    }
                }
                is DialogItem.Slider -> item(key = field.key) {
                    val value = values.getValue(field.key) as Int
                    MetricCard(field.label, "$value${field.unit}") {
                        Slider(
                            value = ((value.toLong() - field.min).toDouble() / field.step / field.count).toFloat(),
                            onValueChange = {
                                val index = (it * field.count).roundToInt().coerceIn(0, field.count)
                                edit(field.key, (field.min + index.toLong() * field.step).toInt())
                            },
                            steps = if (field.count <= 20) field.count - 1 else 0,
                            colors = SliderDefaults.colors(thumbColor = AccentBlue, activeTrackColor = AccentBlue)
                        )
                    }
                }
                is DialogItem.Status -> item(key = field.key) {
                    CommonActionCard(
                        title = field.label, subtitle = values.getValue(field.key) as String,
                        modifier = Modifier.padding(vertical = 5.dp)
                    )
                }
                is DialogItem.Progress -> item(key = field.key) {
                    val percent = values.getValue(field.key) as Int
                    MetricCard(field.label, "$percent%") {
                        LinearProgressIndicator(
                            progress = { percent / 100f }, color = AccentBlue,
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp)
                        )
                    }
                }
                is DialogItem.Action -> item {
                    ActionItem(field.button.label, { choose(field.button) }, description = field.description)
                }
                is DialogItem.Card -> item {
                    AnimatedListItem(position) {
                        CommonActionCard(
                            field.title, subtitle = field.description,
                            modifier = Modifier.padding(vertical = 5.dp),
                            onClick = field.action?.let { { choose(it) } }
                        )
                    }
                }
                is DialogItem.Button -> item {
                    val button = field.action
                    val modifier = Modifier.padding(vertical = 5.dp)
                    if (field.style == ButtonStyle.CONFIG) {
                        ConfigButton(button.label, { choose(button) }, modifier)
                    } else {
                        val style = when (field.style) {
                            ButtonStyle.SUCCESS -> ActionButtonStyle.Success
                            ButtonStyle.DANGER -> ActionButtonStyle.Danger
                            else -> ActionButtonStyle.Primary
                        }
                        ActionButton(button.label, { choose(button) }, modifier, style)
                    }
                }
                is DialogItem.Loading -> item {
                    LoadingIndicator(Modifier.height(140.dp), field.message)
                }
                is DialogItem.Empty -> item {
                    EmptyStateView(
                        field.message, Modifier.height(140.dp),
                        onClick = field.action?.let { { choose(it) } }
                    )
                }
            }
            val error = fields[position].key?.let(state.errors::get)
            if (error != null) item {
                Text(error, fontSize = 13.sp, color = AccentRed, modifier = Modifier.padding(bottom = 6.dp))
            }
        }
    }
}

@Composable
private fun MetricCard(title: String, value: String, content: @Composable () -> Unit) {
    QFunCard(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text(title, Modifier.weight(1f), color = QFunTheme.colors.textPrimary, fontSize = 15.sp)
                Text(value, color = AccentBlue, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
            content()
        }
    }
}

private fun InputKind.keyboard() = when (this) {
    InputKind.NUMBER -> KeyboardType.Number
    InputKind.DECIMAL -> KeyboardType.Decimal
    InputKind.PHONE -> KeyboardType.Phone
    InputKind.EMAIL -> KeyboardType.Email
    InputKind.URL -> KeyboardType.Uri
    else -> KeyboardType.Text
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = QFunTheme.colors.textSecondary,
        modifier = Modifier.padding(top = Dimens.PaddingMedium, bottom = 4.dp)
    )
}

internal fun ButtonIcon.resource() = when (this) {
    ButtonIcon.SETTINGS -> R.drawable.ic_settings_gear
    ButtonIcon.REFRESH -> R.drawable.ic_dex_refresh
    ButtonIcon.ADD -> R.drawable.ic_add_circle
    ButtonIcon.IMPORT -> R.drawable.ic_file_import
    ButtonIcon.EXPORT -> R.drawable.ic_file_export
    ButtonIcon.SEARCH -> R.drawable.ic_search
    ButtonIcon.QQ -> R.drawable.ic_logo_qq
    ButtonIcon.GITHUB -> R.drawable.ic_logo_github
    ButtonIcon.TELEGRAM -> R.drawable.ic_logo_telegram
}
