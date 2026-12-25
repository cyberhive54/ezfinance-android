package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.model.PriorityRow
import com.ezfinance.app.data.repository.validatePriorityName
import com.ezfinance.app.ui.common.AppleConfirmModal
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.ColorSwatchPickerRow
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.FlagIcon
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.common.resolvePlanningColor
import com.ezfinance.app.ui.theme.LocalAppColors

/**
 * Priorities sub-screen: rank-ordered list with up/down reordering, custom color swatch picker,
 * add/edit bottom sheet, and modal delete confirmation. Used across Goals & Savings.
 */
@Composable
fun PrioritiesSettingsScreen(viewModel: TaxonomyViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val colors = LocalAppColors.current
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PriorityRow?>(null) }
    var deleting by remember { mutableStateOf<PriorityRow?>(null) }

    val sortedPriorities = remember(state.priorities) {
        state.priorities.sortedBy { it.rank }
    }

    SettingsList(modifier) {
        state.error?.let { message ->
            item {
                SettingsInsetCard {
                    Text(message, color = colors.destructive, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        item {
            SettingsGroupLabel("Your priorities (${sortedPriorities.size})")
        }
        item {
            when {
                state.isLoading -> SettingsInsetCard {
                    Text(
                        "Loading priorities…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                sortedPriorities.isEmpty() -> SettingsInsetCard {
                    Text(
                        "No priorities yet. Add your first priority below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> SettingsCardGroup {
                    sortedPriorities.forEachIndexed { index, priority ->
                        if (index > 0) SettingsDivider(startInset = 64.dp)
                        val tint = resolvePlanningColor(priority.color, colors.warning)
                        PriorityReorderRow(
                            priority = priority,
                            tint = tint,
                            canMoveUp = index > 0,
                            canMoveDown = index < sortedPriorities.lastIndex,
                            onMoveUp = { viewModel.movePriority(priority.id, -1) },
                            onMoveDown = { viewModel.movePriority(priority.id, +1) },
                            onClick = { editing = priority },
                        )
                    }
                }
            }
        }
        item {
            EZButton(
                text = "Add priority",
                onClick = { showAdd = true },
                modifier = Modifier.testTag("priorities_add_button"),
            )
        }
        item {
            SettingsFootnote(
                "Priorities order your Goals & Savings Pots. Use the arrows to reorder ranks or tap any priority to edit its name & color.",
            )
        }
    }

    if (showAdd) {
        PriorityEditorSheet(
            title = "New priority",
            subtitle = "Rank #${(sortedPriorities.maxOfOrNull { it.rank } ?: 0) + 1}",
            initialName = "",
            initialColor = "#0A84FF",
            confirmLabel = "Add priority",
            onDismiss = { showAdd = false },
            onSave = { name, color ->
                viewModel.addPriority(name, color)
                showAdd = false
            },
        )
    }

    editing?.let { priority ->
        PriorityEditorSheet(
            title = "Edit priority",
            subtitle = "Rank #${priority.rank}",
            initialName = priority.name,
            initialColor = priority.color ?: "#FF9F0A",
            confirmLabel = "Save changes",
            onDismiss = { editing = null },
            onSave = { name, color ->
                viewModel.updatePriorityDetails(priority.id, name, priority.rank, color)
                editing = null
            },
            onRequestDelete = {
                editing = null
                deleting = priority
            },
        )
    }

    deleting?.let { priority ->
        AppleConfirmModal(
            title = "Delete “${priority.name}”?",
            message = "Goals and Savings Pots using this priority will stay intact with their priority cleared.",
            confirmLabel = "Delete priority",
            destructive = true,
            onConfirm = {
                viewModel.deletePriority(priority.id)
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun PriorityReorderRow(
    priority: PriorityRow,
    tint: androidx.compose.ui.graphics.Color,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppleIconBadge(
            icon = FlagIcon,
            tint = tint,
            containerColor = tint.copy(alpha = 0.14f),
        )
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = priority.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(tint.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "#${priority.rank}",
                        style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = tint,
                    )
                }
                Text(
                    text = "Tap to edit",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onMoveUp,
                enabled = canMoveUp,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowUp,
                    contentDescription = "Move priority up",
                    tint = if (canMoveUp) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.30f),
                )
            }
            IconButton(
                onClick = onMoveDown,
                enabled = canMoveDown,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Move priority down",
                    tint = if (canMoveDown) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.30f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PriorityEditorSheet(
    title: String,
    subtitle: String,
    initialName: String,
    initialColor: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onSave: (name: String, color: String) -> Unit,
    onRequestDelete: (() -> Unit)? = null,
) {
    var name by remember(title, initialName) { mutableStateOf(initialName) }
    var selectedColor by remember(title, initialColor) { mutableStateOf(initialColor) }
    var error by remember(title, initialName) { mutableStateOf<String?>(null) }
    val sound = rememberFeedbackSound()
    val colors = LocalAppColors.current
    val resolvedColor = resolvePlanningColor(selectedColor, colors.warning)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(
                title = title,
                subtitle = subtitle,
                onClose = onDismiss,
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppleIconBadge(
                    icon = FlagIcon,
                    tint = resolvedColor,
                    containerColor = resolvedColor.copy(alpha = 0.16f),
                    size = 48.dp,
                    iconSize = 24.dp,
                )
                EZField(
                    label = "Priority name",
                    value = name,
                    onValueChange = { name = it; error = null },
                    placeholder = "e.g. Urgent, Must-have, Someday",
                    error = error,
                    modifier = Modifier.weight(1f),
                )
            }

            ColorSwatchPickerRow(
                selectedHex = selectedColor,
                onSelect = { selectedColor = it },
            )

            Spacer(Modifier.height(4.dp))
            EZButton(
                text = confirmLabel,
                onClick = {
                    val problem = validatePriorityName(name)
                    if (problem != null) {
                        error = problem
                        sound(FeedbackSound.Error)
                    } else {
                        onSave(name.trim(), selectedColor)
                    }
                },
            )
            if (onRequestDelete != null) {
                AppleDestructiveButton(
                    text = "Delete priority",
                    onClick = onRequestDelete,
                    outlined = true,
                )
            }
        }
    }
}
