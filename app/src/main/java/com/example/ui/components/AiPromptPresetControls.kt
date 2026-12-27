package com.example.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.aiimport.AiPromptPreset
import com.example.domain.aiimport.AiPromptPresetStore
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily

@Composable
internal fun AiPromptPresetHeaderActions(
    canSave: Boolean,
    canClear: Boolean,
    isActiveModified: Boolean,
    @StringRes feedbackRes: Int?,
    onSaveClick: () -> Unit,
    onUpdateClick: () -> Unit,
    onSaveNewClick: () -> Unit,
    onClearClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.ai_import_custom_instructions_label),
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = AiHubText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (!isActiveModified) {
                TextButton(
                    onClick = onSaveClick,
                    enabled = canSave,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ai_preset_save_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = null,
                        tint = if (canSave) AiHubMint else AiHubMuted.copy(alpha = 0.45f),
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.ai_preset_save_btn),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = if (canSave) AiHubMint else AiHubMuted.copy(alpha = 0.45f)
                    )
                }
            }
            if (canClear) {
                IconButton(
                    onClick = onClearClick,
                    modifier = Modifier.testTag("ai_import_custom_instr_clear_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.ai_import_custom_instructions_clear_cd),
                        tint = AiHubMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (isActiveModified || feedbackRes != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (feedbackRes != null) {
                    Text(
                        text = stringResource(feedbackRes),
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        color = AiHubMint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Box(modifier = Modifier.weight(1f))
                }

                if (isActiveModified) {
                    Surface(
                        onClick = onUpdateClick,
                        shape = RoundedCornerShape(8.dp),
                        color = AiHubMint,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ai_preset_update_btn")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.ai_preset_update_btn),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                color = AiHubMintDark,
                                maxLines = 1
                            )
                        }
                    }
                    Surface(
                        onClick = onSaveNewClick,
                        shape = RoundedCornerShape(8.dp),
                        color = AiHubBg,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .border(1.dp, AiHubBorder, RoundedCornerShape(8.dp))
                            .testTag("ai_preset_save_new_btn")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.ai_preset_save_new_btn),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                color = AiHubText,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AiPromptPresetChipRow(
    presets: List<AiPromptPreset>,
    activePresetId: String?,
    onSelectPreset: (AiPromptPreset) -> Unit,
    onManagePreset: (AiPromptPreset) -> Unit
) {
    if (presets.isEmpty()) {
        Text(
            text = stringResource(R.string.ai_preset_empty_hint),
            fontFamily = PlusJakartaFontFamily,
            fontSize = 11.5.sp,
            color = AiHubMuted,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
                .testTag("ai_preset_empty_hint")
        )
        return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("ai_preset_chip_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        presets.forEach { preset ->
            val isSelected = preset.id == activePresetId
            if (isSelected) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(AiHubMint)
                        .border(1.dp, AiHubMint, RoundedCornerShape(10.dp))
                        .combinedClickable(
                            onClick = { onSelectPreset(preset) },
                            onLongClick = { onManagePreset(preset) }
                        )
                        .padding(start = 12.dp)
                        .testTag("ai_preset_chip_${preset.id}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = preset.name,
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = AiHubMintDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(
                        onClick = { onManagePreset(preset) },
                        modifier = Modifier.testTag("ai_preset_manage_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.ai_preset_manage_cd),
                            tint = AiHubMintDark,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(AiHubBg)
                        .border(1.dp, AiHubBorder, RoundedCornerShape(10.dp))
                        .combinedClickable(
                            onClick = { onSelectPreset(preset) },
                            onLongClick = { onManagePreset(preset) }
                        )
                        .padding(horizontal = 12.dp)
                        .testTag("ai_preset_chip_${preset.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = preset.name,
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = AiHubText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun AiPromptPresetSaveDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Int?
) {
    var nameInput by remember(initialName) { mutableStateOf(initialName) }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    val maxLen = AiPromptPresetStore.MAX_PRESET_NAME_LENGTH

    val submit: () -> Unit = {
        val err = onConfirm(nameInput)
        if (err != null) {
            errorRes = err
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AiHubCardElevated,
        titleContentColor = AiHubText,
        textContentColor = AiHubText,
        title = {
            Text(
                text = title,
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = AiHubText
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { updated ->
                        nameInput = updated.take(maxLen)
                        if (errorRes != null) errorRes = null
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.ai_preset_name_label),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 12.sp
                        )
                    },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.ai_preset_name_ph),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 12.5.sp,
                            color = AiHubMuted.copy(alpha = 0.6f)
                        )
                    },
                    singleLine = true,
                    isError = errorRes != null,
                    supportingText = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val currentErr = errorRes
                            if (currentErr != null) {
                                Text(
                                    text = if (currentErr == R.string.ai_preset_err_limit) {
                                        stringResource(currentErr, AiPromptPresetStore.MAX_PRESETS_PER_MODULE)
                                    } else {
                                        stringResource(currentErr)
                                    },
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.sp,
                                    color = AiHubCoral,
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                Box(modifier = Modifier.weight(1f))
                            }
                            Text(
                                text = stringResource(R.string.ai_preset_char_count, nameInput.length, maxLen),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.sp,
                                color = AiHubMuted
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = AiHubBg,
                        unfocusedContainerColor = AiHubBg,
                        focusedBorderColor = AiHubMint,
                        unfocusedBorderColor = AiHubBorder,
                        errorBorderColor = AiHubCoral,
                        focusedTextColor = AiHubText,
                        unfocusedTextColor = AiHubText,
                        focusedLabelColor = AiHubMint,
                        unfocusedLabelColor = AiHubMuted,
                        errorLabelColor = AiHubCoral,
                        cursorColor = AiHubMint
                    ),
                    textStyle = TextStyle(fontFamily = PlusJakartaFontFamily, fontSize = 13.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_preset_name_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = submit,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("ai_preset_dialog_save_btn")
            ) {
                Text(
                    text = stringResource(R.string.ai_preset_save_btn),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = AiHubMint
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("ai_preset_dialog_cancel_btn")
            ) {
                Text(
                    text = stringResource(R.string.ai_import_cancel),
                    fontFamily = PlusJakartaFontFamily,
                    color = AiHubMuted
                )
            }
        }
    )
}

@Composable
internal fun AiPromptPresetManageDialog(
    preset: AiPromptPreset,
    onDismiss: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AiHubCardElevated,
        titleContentColor = AiHubText,
        textContentColor = AiHubText,
        title = {
            Text(
                text = stringResource(R.string.ai_preset_manage_title, preset.name),
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = AiHubText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = onRenameClick,
                    shape = RoundedCornerShape(10.dp),
                    color = AiHubBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .border(1.dp, AiHubBorder, RoundedCornerShape(10.dp))
                        .testTag("ai_preset_rename_action")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = AiHubMint,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.ai_preset_rename_action),
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = AiHubText
                        )
                    }
                }
                Surface(
                    onClick = onDeleteClick,
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .border(1.dp, AiHubCoral.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                        .testTag("ai_preset_delete_action")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = AiHubCoral,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.ai_preset_delete_action),
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = AiHubCoral
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("ai_preset_manage_cancel_btn")
            ) {
                Text(
                    text = stringResource(R.string.ai_import_cancel),
                    fontFamily = PlusJakartaFontFamily,
                    color = AiHubMuted
                )
            }
        }
    )
}

@Composable
internal fun AiPromptPresetDeleteConfirmDialog(
    preset: AiPromptPreset,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AiHubCardElevated,
        titleContentColor = AiHubText,
        textContentColor = AiHubText,
        title = {
            Text(
                text = stringResource(R.string.ai_preset_delete_confirm_title),
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = AiHubText
            )
        },
        text = {
            Text(
                text = stringResource(R.string.ai_preset_delete_confirm_msg, preset.name),
                fontFamily = PlusJakartaFontFamily,
                fontSize = 13.sp,
                color = AiHubMuted
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirmDelete,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("ai_preset_delete_confirm_btn")
            ) {
                Text(
                    text = stringResource(R.string.ai_preset_delete_action),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = AiHubCoral
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("ai_preset_delete_cancel_btn")
            ) {
                Text(
                    text = stringResource(R.string.ai_import_cancel),
                    fontFamily = PlusJakartaFontFamily,
                    color = AiHubMuted
                )
            }
        }
    )
}
