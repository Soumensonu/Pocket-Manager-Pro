package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.aiimport.AiImportModule
import com.example.domain.aiimport.AiPromptMode
import com.example.domain.aiimport.AiPromptPreset
import com.example.domain.aiimport.EncodedAiImage
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily

@Composable
internal fun AiImportModuleChipRow(
    selectedModule: AiImportModule,
    enabled: Boolean = true,
    onSelectModule: (AiImportModule) -> Unit
) {
    val modules = listOf(
        AiImportModule.ALL to R.string.ai_import_module_all,
        AiImportModule.CHECKLISTS to R.string.ai_import_module_checklists,
        AiImportModule.TRANSACTIONS to R.string.ai_import_module_transactions,
        AiImportModule.NOTES to R.string.ai_import_module_notes,
        AiImportModule.REMINDERS to R.string.ai_import_module_reminders,
        AiImportModule.BUDGETS to R.string.ai_import_module_budgets,
        AiImportModule.DEBTS to R.string.ai_import_module_debts
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        modules.forEach { (mod, labelRes) ->
            val isSel = selectedModule == mod
            Surface(
                onClick = { onSelectModule(mod) },
                enabled = enabled,
                shape = RoundedCornerShape(10.dp),
                color = if (isSel) AiHubMint else AiHubCard,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .border(
                        1.dp,
                        if (isSel) AiHubMint else AiHubBorder,
                        RoundedCornerShape(10.dp)
                    )
                    .testTag("ai_import_chip_${mod.name.lowercase()}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = stringResource(labelRes),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        color = if (isSel) AiHubMintDark else AiHubText
                    )
                }
            }
        }
    }
}

@Composable
internal fun AiGenerateSetupCard(
    keyInvalidated: Boolean,
    onOpenAiSettings: () -> Unit,
    onUseOfflinePrompt: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AiHubCard)
            .border(1.dp, AiHubBorder, RoundedCornerShape(16.dp))
            .padding(16.dp)
            .testTag("ai_gen_setup_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AiHubMint.copy(alpha = 0.16f))
                    .border(1.dp, AiHubMint.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AiHubMint, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.ai_gen_setup_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = AiHubText
                )
                if (keyInvalidated) {
                    Text(
                        text = stringResource(R.string.gemini_status_invalidated),
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        color = AiHubAmber
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.ai_gen_setup_body),
            fontFamily = PlusJakartaFontFamily,
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
            color = AiHubMuted
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = onOpenAiSettings,
                shape = RoundedCornerShape(12.dp),
                color = AiHubMint,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("ai_gen_open_settings_btn")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, tint = AiHubMintDark, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.ai_gen_open_settings_btn),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = AiHubMintDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                onClick = onUseOfflinePrompt,
                shape = RoundedCornerShape(12.dp),
                color = AiHubCardElevated,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .border(1.dp, AiHubBorder, RoundedCornerShape(12.dp))
                    .testTag("ai_gen_use_offline_btn")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                    Text(
                        text = stringResource(R.string.ai_gen_use_offline_btn),
                        fontFamily = SoraFontFamily,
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
internal fun AiGenerateConfiguredContent(
    selectedModelId: String,
    selectedModule: AiImportModule,
    promptMode: AiPromptMode,
    customInstructions: String,
    presets: List<AiPromptPreset>,
    activePresetId: String?,
    isActivePresetModified: Boolean,
    presetFeedbackRes: Int?,
    inputText: String,
    attachedImage: EncodedAiImage?,
    isEncodingImage: Boolean,
    isGenerating: Boolean,
    errorMessage: String?,
    rawOutputFallback: String?,
    rawCopied: Boolean,
    onSelectModule: (AiImportModule) -> Unit,
    onSelectPromptMode: (AiPromptMode) -> Unit,
    onCustomInstructionsChange: (String) -> Unit,
    onSavePresetClick: () -> Unit,
    onUpdatePresetClick: () -> Unit,
    onSaveNewPresetClick: () -> Unit,
    onClearCustomInstructions: () -> Unit,
    onSelectPreset: (AiPromptPreset) -> Unit,
    onManagePreset: (AiPromptPreset) -> Unit,
    onInputTextChange: (String) -> Unit,
    onPickGallery: () -> Unit,
    onTakePhoto: () -> Unit,
    onRemoveImage: () -> Unit,
    onCopyRawOutput: () -> Unit,
    onOpenRawInImport: () -> Unit
) {
    val editable = !isGenerating

    // Active model pill
    if (selectedModelId.isNotBlank()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(AiHubCard)
                .border(1.dp, AiHubBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AiHubMint, modifier = Modifier.size(14.dp))
            Text(
                text = stringResource(R.string.ai_gen_active_model_badge, selectedModelId),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = AiHubMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    // Module chip row (reused)
    AiImportModuleChipRow(
        selectedModule = selectedModule,
        enabled = editable,
        onSelectModule = onSelectModule
    )

    // Compact prompt-style selector: Ready | Custom Schema
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AiHubCard)
            .border(1.dp, AiHubBorder, RoundedCornerShape(12.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        HubTabBtn(
            label = stringResource(R.string.ai_gen_style_ready),
            selected = promptMode == AiPromptMode.READY,
            onClick = { if (editable) onSelectPromptMode(AiPromptMode.READY) },
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("ai_gen_style_ready_btn")
        )
        HubTabBtn(
            label = stringResource(R.string.ai_gen_style_custom),
            selected = promptMode == AiPromptMode.CUSTOM_BASE,
            onClick = { if (editable) onSelectPromptMode(AiPromptMode.CUSTOM_BASE) },
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("ai_gen_style_custom_btn")
        )
    }

    // Reuse Custom Schema instructions + saved preset chips
    if (promptMode == AiPromptMode.CUSTOM_BASE) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(AiHubCard)
                .border(1.dp, AiHubBorder, RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AiPromptPresetHeaderActions(
                canSave = editable && customInstructions.isNotBlank(),
                canClear = editable && customInstructions.isNotEmpty(),
                isActiveModified = isActivePresetModified && editable,
                feedbackRes = presetFeedbackRes,
                onSaveClick = onSavePresetClick,
                onUpdateClick = onUpdatePresetClick,
                onSaveNewClick = onSaveNewPresetClick,
                onClearClick = onClearCustomInstructions
            )
            AiPromptPresetChipRow(
                presets = presets,
                activePresetId = activePresetId,
                onSelectPreset = { if (editable) onSelectPreset(it) },
                onManagePreset = { if (editable) onManagePreset(it) }
            )
            OutlinedTextField(
                value = customInstructions,
                onValueChange = { if (editable) onCustomInstructionsChange(it) },
                enabled = editable,
                placeholder = {
                    Text(
                        text = stringResource(R.string.ai_import_custom_instructions_ph),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.sp,
                        color = AiHubMuted.copy(alpha = 0.6f)
                    )
                },
                minLines = 2,
                maxLines = 5,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = AiHubBg,
                    unfocusedContainerColor = AiHubBg,
                    disabledContainerColor = AiHubBg.copy(alpha = 0.6f),
                    focusedBorderColor = AiHubMint,
                    unfocusedBorderColor = AiHubBorder,
                    disabledBorderColor = AiHubBorder.copy(alpha = 0.5f),
                    focusedTextColor = AiHubText,
                    unfocusedTextColor = AiHubText,
                    disabledTextColor = AiHubMuted,
                    cursorColor = AiHubMint
                ),
                textStyle = TextStyle(fontFamily = PlusJakartaFontFamily, fontSize = 12.sp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_gen_custom_instr_input")
            )
        }
    }

    // Input text box
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.ai_gen_input_label),
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                color = AiHubText
            )
            if (inputText.isNotEmpty() && editable) {
                IconButton(
                    onClick = { onInputTextChange("") },
                    modifier = Modifier.testTag("ai_gen_clear_input_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.ai_import_clear_cd),
                        tint = AiHubMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        OutlinedTextField(
            value = inputText,
            onValueChange = { if (editable) onInputTextChange(it) },
            enabled = editable,
            placeholder = {
                Text(
                    text = stringResource(R.string.ai_gen_input_ph),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 12.sp,
                    color = AiHubMuted.copy(alpha = 0.6f)
                )
            },
            minLines = 4,
            maxLines = 8,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = AiHubCard,
                unfocusedContainerColor = AiHubCard,
                disabledContainerColor = AiHubCard.copy(alpha = 0.6f),
                focusedBorderColor = AiHubMint,
                unfocusedBorderColor = AiHubBorder,
                disabledBorderColor = AiHubBorder.copy(alpha = 0.5f),
                focusedTextColor = AiHubText,
                unfocusedTextColor = AiHubText,
                disabledTextColor = AiHubMuted,
                cursorColor = AiHubMint
            ),
            textStyle = TextStyle(fontFamily = PlusJakartaFontFamily, fontSize = 13.sp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_gen_input_text")
        )
    }

    // Optional single image attachment row
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            onClick = onPickGallery,
            enabled = editable && !isEncodingImage,
            shape = RoundedCornerShape(12.dp),
            color = AiHubCardElevated,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .border(1.dp, AiHubBorder, RoundedCornerShape(12.dp))
                .testTag("ai_gen_gallery_btn")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = AiHubMint, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.ai_gen_gallery_btn),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    color = AiHubText
                )
            }
        }
        Surface(
            onClick = onTakePhoto,
            enabled = editable && !isEncodingImage,
            shape = RoundedCornerShape(12.dp),
            color = AiHubCardElevated,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .border(1.dp, AiHubBorder, RoundedCornerShape(12.dp))
                .testTag("ai_gen_camera_btn")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = AiHubMint, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.ai_gen_camera_btn),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    color = AiHubText
                )
            }
        }
    }

    if (isEncodingImage) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(AiHubCard)
                .border(1.dp, AiHubBorder, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(color = AiHubMint, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            Text(
                text = stringResource(R.string.gemini_img_processing),
                fontFamily = PlusJakartaFontFamily,
                fontSize = 12.sp,
                color = AiHubMuted
            )
        }
    } else if (attachedImage != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(AiHubCard)
                .border(1.dp, AiHubMint.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                .padding(8.dp)
                .testTag("ai_gen_image_preview_card"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                bitmap = attachedImage.thumbnail.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, AiHubBorder, RoundedCornerShape(8.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(
                        R.string.ai_gen_image_meta,
                        attachedImage.width,
                        attachedImage.height,
                        attachedImage.sizeKb
                    ),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp,
                    color = AiHubMint
                )
            }
            IconButton(
                onClick = onRemoveImage,
                enabled = editable,
                modifier = Modifier.testTag("ai_gen_remove_image_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.ai_gen_image_remove_cd),
                    tint = AiHubMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    // Inline generating status
    if (isGenerating) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(AiHubMint.copy(alpha = 0.12f))
                .border(1.dp, AiHubMint.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(color = AiHubMint, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Text(
                text = stringResource(R.string.ai_gen_sending),
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.5.sp,
                color = AiHubMint
            )
        }
    }

    // Error Alert Card (+ optional Copy Raw Output / Open in Import)
    if (!errorMessage.isNullOrBlank()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(AiHubCoral.copy(alpha = 0.14f))
                .border(1.dp, AiHubCoral.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                .padding(12.dp)
                .testTag("ai_gen_error_card"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AiHubCoral, modifier = Modifier.padding(top = 1.dp).size(18.dp))
                Text(
                    text = errorMessage,
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = AiHubText
                )
            }
            if (!rawOutputFallback.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = onCopyRawOutput,
                        shape = RoundedCornerShape(9.dp),
                        color = AiHubBg,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .border(1.dp, AiHubBorder, RoundedCornerShape(9.dp))
                            .testTag("ai_gen_copy_raw_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Icon(
                                imageVector = if (rawCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                tint = AiHubMint,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = stringResource(
                                    if (rawCopied) R.string.ai_gen_raw_copied_hint else R.string.ai_gen_copy_raw_btn
                                ),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                color = AiHubText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        onClick = onOpenRawInImport,
                        shape = RoundedCornerShape(9.dp),
                        color = AiHubCardElevated,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .border(1.dp, AiHubBorder, RoundedCornerShape(9.dp))
                            .testTag("ai_gen_open_import_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = AiHubMint, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.ai_gen_open_import_btn),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                color = AiHubText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
