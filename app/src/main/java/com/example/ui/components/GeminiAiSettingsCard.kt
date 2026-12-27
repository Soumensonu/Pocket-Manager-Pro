package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.aiimport.ApiKeyReadResult
import com.example.domain.aiimport.GeminiAiConfigStore
import com.example.domain.aiimport.GeminiApiClient
import com.example.domain.aiimport.GeminiApiError
import com.example.domain.aiimport.GeminiModelsResult
import com.example.domain.aiimport.GeminiTestResult
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import kotlinx.coroutines.launch

internal fun formatGeminiError(context: Context, error: GeminiApiError): String = when (error) {
    GeminiApiError.MissingApiKey -> context.getString(R.string.gemini_err_missing_key)
    GeminiApiError.MissingModel -> context.getString(R.string.gemini_err_missing_model)
    GeminiApiError.InvalidModelId -> context.getString(R.string.gemini_err_invalid_model)
    GeminiApiError.RateLimited -> context.getString(R.string.gemini_err_rate_limit)
    GeminiApiError.NetworkUnavailable -> context.getString(R.string.gemini_err_network)
    GeminiApiError.Timeout -> context.getString(R.string.gemini_err_timeout)
    is GeminiApiError.HttpError -> {
        val msg = error.serverMessage?.takeIf { it.isNotBlank() }
        if (error.code == 404 && msg != null) {
            context.getString(R.string.gemini_err_http_404_hint, msg)
        } else if (msg != null) {
            context.getString(R.string.gemini_err_http, error.code, msg)
        } else {
            context.getString(R.string.gemini_err_http_generic, error.code)
        }
    }
    is GeminiApiError.MaxTokens -> context.getString(R.string.gemini_err_max_tokens)
    is GeminiApiError.BlockedOrEmpty -> context.getString(R.string.gemini_err_blocked, error.reason)
    is GeminiApiError.Generic -> context.getString(R.string.gemini_err_generic, error.message)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeminiAiSettingsCard(
    onConfigChanged: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val configStore = remember(context) { GeminiAiConfigStore(context) }

    var hasSavedKey by remember { mutableStateOf(configStore.hasApiKey()) }
    var keyInvalidated by remember { mutableStateOf(configStore.isKeyInvalidated()) }
    var keyHint by remember { mutableStateOf(configStore.getApiKeyHint()) }
    var selectedModelId by remember { mutableStateOf(configStore.getSelectedModelId()) }
    var cachedModels by remember { mutableStateOf(configStore.getCachedModels()) }

    var apiKeyInput by remember { mutableStateOf("") }
    var showKeyPlain by remember { mutableStateOf(false) }
    var showRemoveConfirm by remember { mutableStateOf(false) }
    var modelMenuExpanded by remember { mutableStateOf(false) }

    var isLoadingModels by remember { mutableStateOf(false) }
    var modelsFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // message to isError

    var isTestingConnection by remember { mutableStateOf(false) }
    var testFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    var keyFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    fun refreshStoreState() {
        hasSavedKey = configStore.hasApiKey()
        keyInvalidated = configStore.isKeyInvalidated()
        keyHint = configStore.getApiKeyHint()
        selectedModelId = configStore.getSelectedModelId()
        cachedModels = configStore.getCachedModels()
        onConfigChanged()
    }

    val isConfigured = hasSavedKey && selectedModelId.isNotEmpty() && !keyInvalidated
    val badgeText = when {
        keyInvalidated -> stringResource(R.string.gemini_badge_reenter)
        isConfigured -> stringResource(R.string.gemini_badge_configured)
        else -> stringResource(R.string.gemini_badge_not_configured)
    }
    val badgeColor = when {
        keyInvalidated -> AiHubAmber
        isConfigured -> AiHubMint
        else -> AiHubMuted
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AiHubBg)
            .border(1.dp, AiHubBorder, RoundedCornerShape(18.dp))
            .padding(16.dp)
            .testTag("gemini_settings_card"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + Status Badge
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                    text = stringResource(R.string.gemini_settings_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = AiHubText
                )
                Text(
                    text = when {
                        keyInvalidated -> stringResource(R.string.gemini_status_invalidated)
                        hasSavedKey && !keyHint.isNullOrBlank() -> stringResource(R.string.gemini_status_saved_hint, keyHint.orEmpty())
                        else -> stringResource(R.string.gemini_settings_sub)
                    },
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.5.sp,
                    color = if (keyInvalidated) AiHubAmber else AiHubMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(badgeColor.copy(alpha = 0.16f))
                    .border(1.dp, badgeColor.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = badgeText,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    color = badgeColor,
                    maxLines = 1
                )
            }
        }

        HorizontalDivider(color = AiHubBorder)

        // API Key Input Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(AiHubCard)
                .border(1.dp, AiHubBorder, RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, tint = AiHubMint, modifier = Modifier.size(16.dp))
                Text(
                    text = stringResource(R.string.gemini_api_key_label),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    color = AiHubText
                )
            }
            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = {
                    apiKeyInput = it
                    keyFeedback = null
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.gemini_api_key_ph),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.sp,
                        color = AiHubMuted.copy(alpha = 0.6f)
                    )
                },
                singleLine = true,
                visualTransformation = if (showKeyPlain) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(
                        onClick = { showKeyPlain = !showKeyPlain },
                        modifier = Modifier.testTag("gemini_toggle_key_visibility_btn")
                    ) {
                        Icon(
                            imageVector = if (showKeyPlain) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = stringResource(
                                if (showKeyPlain) R.string.gemini_hide_key_cd else R.string.gemini_show_key_cd
                            ),
                            tint = AiHubMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = AiHubBg,
                    unfocusedContainerColor = AiHubBg,
                    focusedBorderColor = AiHubMint,
                    unfocusedBorderColor = AiHubBorder,
                    focusedTextColor = AiHubText,
                    unfocusedTextColor = AiHubText,
                    cursorColor = AiHubMint
                ),
                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gemini_api_key_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = {
                        val trimmed = apiKeyInput.trim()
                        if (trimmed.isEmpty()) {
                            keyFeedback = context.getString(R.string.gemini_key_blank_err) to true
                        } else {
                            val ok = configStore.saveApiKey(trimmed)
                            if (ok) {
                                apiKeyInput = ""
                                showKeyPlain = false
                                keyFeedback = context.getString(R.string.gemini_key_saved_toast) to false
                                testFeedback = null
                                refreshStoreState()
                            } else {
                                keyFeedback = context.getString(R.string.gemini_key_save_err) to true
                            }
                        }
                    },
                    enabled = apiKeyInput.isNotBlank(),
                    shape = RoundedCornerShape(10.dp),
                    color = if (apiKeyInput.isNotBlank()) AiHubMint else AiHubCardElevated,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("gemini_save_key_btn")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(
                            text = stringResource(R.string.gemini_save_key_btn),
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = if (apiKeyInput.isNotBlank()) AiHubMintDark else AiHubMuted
                        )
                    }
                }
                if (hasSavedKey || keyInvalidated) {
                    Surface(
                        onClick = { showRemoveConfirm = true },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Transparent,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .border(1.dp, AiHubCoral.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .testTag("gemini_remove_key_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = AiHubCoral, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.gemini_remove_key_btn),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = AiHubCoral
                            )
                        }
                    }
                }
            }

            keyFeedback?.let { (msg, isErr) ->
                GeminiStatusBanner(message = msg, isError = isErr)
            }
        }

        // Model Loader & Dropdown Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(AiHubCard)
                .border(1.dp, AiHubBorder, RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.gemini_model_label),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    color = AiHubText
                )
                Surface(
                    onClick = {
                        if (isLoadingModels) return@Surface
                        when (val keyRes = configStore.readApiKeyResult()) {
                            ApiKeyReadResult.Missing -> {
                                modelsFeedback = context.getString(R.string.gemini_err_missing_key) to true
                                refreshStoreState()
                            }
                            ApiKeyReadResult.Invalidated -> {
                                modelsFeedback = context.getString(R.string.gemini_status_invalidated) to true
                                refreshStoreState()
                            }
                            is ApiKeyReadResult.Success -> {
                                isLoadingModels = true
                                modelsFeedback = null
                                scope.launch {
                                    when (val res = GeminiApiClient.fetchAvailableModels(keyRes.apiKey)) {
                                        is GeminiModelsResult.Success -> {
                                            configStore.saveCachedModels(res.models)
                                            cachedModels = res.models
                                            if (res.models.isEmpty()) {
                                                modelsFeedback = context.getString(R.string.gemini_no_models_found) to true
                                            } else {
                                                modelsFeedback = context.getString(R.string.gemini_loaded_models_count, res.models.size) to false
                                                // If previously selected model disappeared, keep user aware by clearing only if empty
                                                if (selectedModelId.isEmpty() || res.models.none { it.id == selectedModelId }) {
                                                    modelMenuExpanded = true
                                                }
                                            }
                                            refreshStoreState()
                                        }
                                        is GeminiModelsResult.Failure -> {
                                            modelsFeedback = formatGeminiError(context, res.error) to true
                                        }
                                    }
                                    isLoadingModels = false
                                }
                            }
                        }
                    },
                    enabled = !isLoadingModels,
                    shape = RoundedCornerShape(10.dp),
                    color = AiHubCardElevated,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .border(1.dp, AiHubMint.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .testTag("gemini_load_models_btn")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        if (isLoadingModels) {
                            CircularProgressIndicator(
                                color = AiHubMint,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.gemini_loading_models),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                color = AiHubMint
                            )
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = AiHubMint, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.gemini_load_models_btn),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                color = AiHubMint
                            )
                        }
                    }
                }
            }

            val selectedDisplay = remember(selectedModelId, cachedModels) {
                cachedModels.firstOrNull { it.id == selectedModelId }?.displayName ?: selectedModelId
            }

            ExposedDropdownMenuBox(
                expanded = modelMenuExpanded,
                onExpandedChange = {
                    if (cachedModels.isNotEmpty()) {
                        modelMenuExpanded = !modelMenuExpanded
                    }
                }
            ) {
                OutlinedTextField(
                    value = selectedDisplay,
                    onValueChange = {},
                    readOnly = true,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.gemini_model_placeholder),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 12.sp,
                            color = AiHubMuted.copy(alpha = 0.7f)
                        )
                    },
                    supportingText = if (selectedModelId.isNotEmpty() && selectedDisplay != selectedModelId) {
                        {
                            Text(
                                text = selectedModelId,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
                                color = AiHubMuted
                            )
                        }
                    } else null,
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = modelMenuExpanded)
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = AiHubBg,
                        unfocusedContainerColor = AiHubBg,
                        focusedBorderColor = AiHubMint,
                        unfocusedBorderColor = AiHubBorder,
                        focusedTextColor = AiHubText,
                        unfocusedTextColor = AiHubText
                    ),
                    textStyle = TextStyle(fontFamily = PlusJakartaFontFamily, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = cachedModels.isNotEmpty())
                        .fillMaxWidth()
                        .testTag("gemini_model_dropdown")
                )

                ExposedDropdownMenu(
                    expanded = modelMenuExpanded,
                    onDismissRequest = { modelMenuExpanded = false },
                    modifier = Modifier.background(AiHubCardElevated)
                ) {
                    cachedModels.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = option.displayName,
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = if (option.id == selectedModelId) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 12.5.sp,
                                        color = if (option.id == selectedModelId) AiHubMint else AiHubText
                                    )
                                    Text(
                                        text = option.id,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.5.sp,
                                        color = AiHubMuted
                                    )
                                }
                            },
                            onClick = {
                                configStore.setSelectedModelId(option.id)
                                selectedModelId = configStore.getSelectedModelId()
                                modelMenuExpanded = false
                                testFeedback = null
                                refreshStoreState()
                            }
                        )
                    }
                }
            }

            if (cachedModels.isEmpty()) {
                Text(
                    text = stringResource(R.string.gemini_model_hint_fetch),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = AiHubMuted
                )
            }

            modelsFeedback?.let { (msg, isErr) ->
                GeminiStatusBanner(message = msg, isError = isErr)
            }
        }

        // Test Connection Button
        Surface(
            onClick = {
                if (isTestingConnection) return@Surface
                val keyRes = configStore.readApiKeyResult()
                when {
                    keyRes is ApiKeyReadResult.Missing -> {
                        testFeedback = context.getString(R.string.gemini_err_missing_key) to true
                        refreshStoreState()
                    }
                    keyRes is ApiKeyReadResult.Invalidated -> {
                        testFeedback = context.getString(R.string.gemini_status_invalidated) to true
                        refreshStoreState()
                    }
                    selectedModelId.isBlank() -> {
                        testFeedback = context.getString(R.string.gemini_err_missing_model) to true
                    }
                    keyRes is ApiKeyReadResult.Success -> {
                        isTestingConnection = true
                        testFeedback = null
                        scope.launch {
                            when (val res = GeminiApiClient.testConnection(keyRes.apiKey, selectedModelId)) {
                                is GeminiTestResult.Success -> {
                                    testFeedback = context.getString(R.string.gemini_test_connected_ms, res.latencyMs) to false
                                }
                                is GeminiTestResult.Failure -> {
                                    testFeedback = formatGeminiError(context, res.error) to true
                                }
                            }
                            isTestingConnection = false
                        }
                    }
                }
            },
            enabled = !isTestingConnection && hasSavedKey && selectedModelId.isNotEmpty() && !keyInvalidated,
            shape = RoundedCornerShape(12.dp),
            color = if (isConfigured) AiHubMint else AiHubCardElevated,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("gemini_test_conn_btn")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                if (isTestingConnection) {
                    CircularProgressIndicator(
                        color = if (isConfigured) AiHubMintDark else AiHubMint,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.gemini_testing_conn),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = if (isConfigured) AiHubMintDark else AiHubMint
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.WifiTethering,
                        contentDescription = null,
                        tint = if (isConfigured) AiHubMintDark else AiHubMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.gemini_test_conn_btn),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = if (isConfigured) AiHubMintDark else AiHubMuted
                    )
                }
            }
        }

        testFeedback?.let { (msg, isErr) ->
            GeminiStatusBanner(message = msg, isError = isErr)
        }

        // Privacy Note
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = AiHubMuted, modifier = Modifier.padding(top = 2.dp).size(14.dp))
            Text(
                text = stringResource(R.string.gemini_privacy_note),
                fontFamily = PlusJakartaFontFamily,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = AiHubMuted
            )
        }
    }

    if (showRemoveConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirm = false },
            containerColor = AiHubCardElevated,
            titleContentColor = AiHubText,
            textContentColor = AiHubText,
            title = {
                Text(
                    text = stringResource(R.string.gemini_remove_key_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = AiHubText
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.gemini_remove_key_msg),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 13.sp,
                    color = AiHubMuted
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        configStore.clearApiKey()
                        apiKeyInput = ""
                        showKeyPlain = false
                        showRemoveConfirm = false
                        testFeedback = null
                        modelsFeedback = null
                        keyFeedback = context.getString(R.string.gemini_key_removed_toast) to false
                        refreshStoreState()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.gemini_remove_key_btn),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = AiHubCoral
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showRemoveConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp)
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
}

@Composable
internal fun GeminiStatusBanner(
    message: String,
    isError: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = if (isError) AiHubCoral else AiHubMint
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = message,
            fontFamily = PlusJakartaFontFamily,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            color = AiHubText
        )
    }
}
