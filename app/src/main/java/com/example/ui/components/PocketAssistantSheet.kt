package com.example.ui.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.R
import com.example.domain.aiimport.AiImageEncodeResult
import com.example.domain.aiimport.AiImageEncoder
import com.example.domain.aiimport.AiImportModule
import com.example.domain.aiimport.AiPromptPreset
import com.example.domain.aiimport.AiPromptPresetStore
import com.example.domain.aiimport.ApiKeyReadResult
import com.example.domain.aiimport.AssistantChatMessage
import com.example.domain.aiimport.AssistantCommand
import com.example.domain.aiimport.AssistantCommandEntry
import com.example.domain.aiimport.AssistantCommandOutcome
import com.example.domain.aiimport.AssistantCommandStatus
import com.example.domain.aiimport.AssistantCommandUndo
import com.example.domain.aiimport.AssistantMessageRole
import com.example.domain.aiimport.EncodedAiImage
import com.example.domain.aiimport.GeminiAiConfigStore
import com.example.domain.aiimport.GeminiApiClient
import com.example.domain.aiimport.GeminiApiError
import com.example.domain.aiimport.GeminiGenerateResult
import com.example.domain.aiimport.ImportedBatchIds
import com.example.domain.aiimport.PocketAssistantContextBuilder
import com.example.domain.aiimport.PocketAssistantResponseParser
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import com.example.viewmodel.AppUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PocketAssistantSheet(
    open: Boolean,
    state: AppUiState,
    messages: List<AssistantChatMessage>,
    onAppendMessage: (AssistantChatMessage) -> Unit,
    onUpdateMessage: (String, (AssistantChatMessage) -> AssistantChatMessage) -> Unit,
    onClearChat: () -> Unit,
    onSaveBatch: (SelectedAiImportPayload, (ImportedBatchIds) -> Unit) -> Unit,
    onUndoBatch: (ImportedBatchIds, () -> Unit) -> Unit,
    onExecuteCommand: (AssistantCommand, Int?, (AssistantCommandOutcome) -> Unit) -> Unit = { _, _, cb ->
        cb(AssistantCommandOutcome.Failed(""))
    },
    onUndoCommand: (AssistantCommandUndo, (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onReviewInImportHub: (String) -> Unit,
    onOpenImportHub: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!open) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val configStore = remember(context) { GeminiAiConfigStore(context) }
    val presetStore = remember(context) {
        AiPromptPresetStore(
            context.applicationContext.getSharedPreferences(
                AiPromptPresetStore.PREFS_NAME,
                Context.MODE_PRIVATE
            )
        )
    }

    var geminiReady by remember(open) { mutableStateOf(configStore.isReadyForGeneration()) }
    var activeModelId by remember(open) { mutableStateOf(configStore.getSelectedModelId()) }
    var keyInvalidated by remember(open) { mutableStateOf(configStore.isKeyInvalidated()) }
    var autoSaveLowRisk by remember(open) { mutableStateOf(configStore.isAutoSaveLowRiskEnabled()) }
    var shareLiveAmounts by remember(open) { mutableStateOf(configStore.isShareLiveAmountsEnabled()) }

    val availablePresets = remember(open) {
        (presetStore.loadPresets(AiImportModule.CHECKLISTS) +
            presetStore.loadPresets(AiImportModule.ALL))
            .distinctBy { it.id }
    }
    var activeRulePreset by remember(open) { mutableStateOf<AiPromptPreset?>(null) }

    var inputText by remember { mutableStateOf("") }
    var attachedImage by remember { mutableStateOf<EncodedAiImage?>(null) }
    var isEncodingImage by remember { mutableStateOf(false) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var isGenerating by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var transientBanner by remember { mutableStateOf<String?>(null) }
    var copiedMessageId by remember { mutableStateOf<String?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val isExecutingCommand = remember(messages) {
        messages.any { msg -> msg.commands.any { it.status == AssistantCommandStatus.RUNNING } }
    }
    val hasUnsavedActionCard = remember(messages) {
        messages.any { msg ->
            (msg.actionBatch != null && msg.savedBatchIds == null && !msg.isUndone) ||
                msg.commands.any { it.status == AssistantCommandStatus.PENDING }
        }
    }
    val hasUnsavedInput = remember(inputText, attachedImage) {
        inputText.isNotBlank() || attachedImage != null
    }

    val activeAccEntities = remember(state.accounts) {
        state.accounts.map { it.entity }.filter { !it.isArchived }
    }
    val fallbackAccountId = remember(activeAccEntities) {
        activeAccEntities.firstOrNull()?.id
    }
    val existingTxEntities = remember(state.txs) { state.txs.map { it.entity } }
    val existingBudgetEntities = remember(state.budgets) { state.budgets.map { it.entity } }
    val existingDebtEntities = remember(state.debts) { state.debts.map { it.entity } }
    val existingPeopleEntities = remember(state.people) { state.people.map { it.entity } }

    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, isGenerating) {
        val targetIndex = messages.size + (if (isGenerating) 1 else 0) - 1
        if (targetIndex >= 0) {
            listState.animateScrollToItem(targetIndex)
        }
    }

    LaunchedEffect(copiedMessageId) {
        if (copiedMessageId != null) {
            delay(1500)
            copiedMessageId = null
        }
    }

    LaunchedEffect(transientBanner) {
        if (transientBanner != null) {
            delay(2800)
            transientBanner = null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeJob?.cancel()
            activeJob = null
            AiImageEncoder.cleanupCameraCaptures(context)
        }
    }

    val requestClose: () -> Unit = {
        when {
            isExecutingCommand -> Unit
            isGenerating -> {
                activeJob?.cancel()
                activeJob = null
                isGenerating = false
            }
            hasUnsavedActionCard || hasUnsavedInput -> {
                showDiscardDialog = true
            }
            else -> onDismiss()
        }
    }

    BackHandler(enabled = true) {
        requestClose()
    }

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target ->
            !(isGenerating || isExecutingCommand || hasUnsavedActionCard || hasUnsavedInput) || target != SheetValue.Hidden
        }
    )

    val processImageUri: (Uri, File?) -> Unit = { uri, cameraTemp ->
        isEncodingImage = true
        transientBanner = null
        scope.launch {
            val res = AiImageEncoder.encodeUri(context, uri)
            isEncodingImage = false
            AiImageEncoder.deleteFileQuietly(cameraTemp)
            when (res) {
                is AiImageEncodeResult.Success -> attachedImage = res.image
                AiImageEncodeResult.Unreadable -> {
                    transientBanner = context.getString(R.string.gemini_img_err_unreadable)
                }
                AiImageEncodeResult.TooLarge -> {
                    transientBanner = context.getString(R.string.gemini_img_err_too_large)
                }
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) processImageUri(uri, null)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (ok && file != null && file.exists()) {
            val uri = runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }.getOrNull()
            if (uri != null) {
                processImageUri(uri, file)
            } else {
                AiImageEncoder.deleteFileQuietly(file)
                transientBanner = context.getString(R.string.gemini_img_err_unreadable)
            }
        } else {
            AiImageEncoder.deleteFileQuietly(file)
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotEmpty()) {
                inputText = if (inputText.isBlank()) spoken else "${inputText.trimEnd()} $spoken"
            }
        }
    }

    val launchVoiceInput: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, context.getString(R.string.assistant_voice_prompt))
        }
        try {
            voiceLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            transientBanner = context.getString(R.string.assistant_voice_unavailable)
        }
    }

    val sendPrompt: (String, EncodedAiImage?) -> Unit = { rawText, image ->
        val cleanText = rawText.trim()
        if ((cleanText.isNotEmpty() || image != null) && !isGenerating) {
            focusManager.clearFocus()
            keyboardController?.hide()

            when (val keyRes = configStore.readApiKeyResult()) {
                ApiKeyReadResult.Missing -> {
                    geminiReady = false
                    transientBanner = context.getString(R.string.assistant_setup_title)
                }
                ApiKeyReadResult.Invalidated -> {
                    geminiReady = false
                    keyInvalidated = true
                    transientBanner = context.getString(R.string.gemini_status_invalidated)
                }
                is ApiKeyReadResult.Success -> {
                    val modelId = configStore.getSelectedModelId()
                    if (modelId.isBlank()) {
                        geminiReady = false
                        transientBanner = context.getString(R.string.assistant_model_unset)
                    } else {
                        activeModelId = modelId
                        val historySnapshot = messages.toList()
                        val photoLabel = if (image != null) {
                            context.getString(R.string.assistant_attached_photo)
                        } else null

                        onAppendMessage(
                            AssistantChatMessage(
                                id = UUID.randomUUID().toString(),
                                role = AssistantMessageRole.USER,
                                text = cleanText,
                                attachedImageLabel = photoLabel
                            )
                        )
                        inputText = ""
                        attachedImage = null
                        isGenerating = true
                        transientBanner = null

                        val job = scope.launch {
                            try {
                                val prompt = PocketAssistantContextBuilder.buildAssistantPrompt(
                                    state = state,
                                    shareLiveAmounts = shareLiveAmounts,
                                    activeChecklistPreset = activeRulePreset,
                                    chatHistory = historySnapshot,
                                    userMessage = cleanText,
                                    hasAttachedImage = image != null
                                )
                                val apiResult = GeminiApiClient.generateAssistantReply(
                                    apiKey = keyRes.apiKey,
                                    modelId = modelId,
                                    promptText = prompt,
                                    attachedImageBase64 = image?.base64,
                                    attachedMimeType = image?.mimeType ?: "image/jpeg"
                                )
                                when (apiResult) {
                                    is GeminiGenerateResult.Success -> {
                                        val parsed = PocketAssistantResponseParser.parse(
                                            rawResponse = apiResult.text,
                                            activeAccounts = activeAccEntities,
                                            categories = state.allCategoriesFlat,
                                            existingTransactions = existingTxEntities,
                                            existingReminders = state.reminders,
                                            existingBudgets = existingBudgetEntities,
                                            existingDebts = existingDebtEntities,
                                            existingPeople = existingPeopleEntities,
                                            liveState = state
                                        )
                                        val batch = parsed.actionBatch
                                        val replyText = parsed.reply.ifBlank {
                                            when {
                                                batch != null -> context.getString(
                                                    R.string.assistant_extracted_summary,
                                                    batch.totalCount
                                                )
                                                parsed.commands.isNotEmpty() -> context.getString(
                                                    R.string.assistant_cmd_card_title,
                                                    parsed.commands.size
                                                )
                                                parsed.blockedCommandCount > 0 -> context.getString(
                                                    R.string.assistant_cmd_blocked_note,
                                                    parsed.blockedCommandCount
                                                )
                                                else -> context.getString(R.string.assistant_action_parse_err)
                                            }
                                        }
                                        val msgId = UUID.randomUUID().toString()
                                        onAppendMessage(
                                            AssistantChatMessage(
                                                id = msgId,
                                                role = AssistantMessageRole.ASSISTANT,
                                                text = replyText,
                                                actionBatch = batch,
                                                rawImportJson = parsed.rawImportJson,
                                                commands = parsed.commands,
                                                blockedCommandCount = parsed.blockedCommandCount
                                            )
                                        )

                                        if (batch != null && autoSaveLowRisk && PocketAssistantResponseParser.isLowRiskBatch(batch)) {
                                            val autoPayload = buildAssistantSavePayload(batch, fallbackAccountId)
                                            if (autoPayload.totalItems() > 0) {
                                                onSaveBatch(autoPayload) { savedIds ->
                                                    if (!savedIds.isEmpty) {
                                                        onUpdateMessage(msgId) { prev ->
                                                            prev.copy(
                                                                savedBatchIds = savedIds,
                                                                isAutoSaved = true,
                                                                isUndone = false
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    is GeminiGenerateResult.Failure -> {
                                        onAppendMessage(
                                            AssistantChatMessage(
                                                id = UUID.randomUUID().toString(),
                                                role = AssistantMessageRole.ASSISTANT,
                                                text = formatGeminiError(context, apiResult.error),
                                                isError = true
                                            )
                                        )
                                    }
                                }
                            } catch (_: CancellationException) {
                                // User canceled request cleanly
                            } finally {
                                isGenerating = false
                                activeJob = null
                            }
                        }
                        activeJob = job
                    }
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = requestClose,
        sheetState = sheetState,
        containerColor = AiHubBg,
        contentColor = AiHubText,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.95f)
                .background(AiHubBg)
                .navigationBarsPadding()
                .imePadding()
                .testTag("pocket_assistant_sheet")
        ) {
            // Compact Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AiHubCard)
                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(AiHubMint.copy(alpha = 0.16f))
                        .border(1.dp, AiHubMint.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = AiHubMint,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.assistant_title),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        color = AiHubText
                    )
                    Surface(
                        onClick = {
                            onDismiss()
                            onOpenAiSettings()
                        },
                        shape = RoundedCornerShape(6.dp),
                        color = if (geminiReady && activeModelId.isNotBlank()) {
                            AiHubMint.copy(alpha = 0.12f)
                        } else {
                            AiHubAmber.copy(alpha = 0.16f)
                        },
                        modifier = Modifier.testTag("assistant_model_pill")
                    ) {
                        Text(
                            text = if (geminiReady && activeModelId.isNotBlank()) {
                                activeModelId
                            } else {
                                stringResource(R.string.assistant_model_unset)
                            },
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            color = if (geminiReady && activeModelId.isNotBlank()) AiHubMint else AiHubAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("assistant_overflow_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.assistant_menu_cd),
                            tint = AiHubText
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = AiHubCardElevated
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(min = 248.dp, max = 280.dp)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AssistantToggleMenuRow(
                                title = stringResource(R.string.assistant_opt_auto_save),
                                subtitle = stringResource(R.string.assistant_opt_auto_save_sub),
                                checked = autoSaveLowRisk,
                                testTag = "assistant_toggle_auto_save",
                                onCheckedChange = { enabled ->
                                    autoSaveLowRisk = enabled
                                    configStore.setAutoSaveLowRiskEnabled(enabled)
                                }
                            )
                            HorizontalDivider(color = AiHubBorder)
                            AssistantToggleMenuRow(
                                title = stringResource(R.string.assistant_opt_share_live),
                                subtitle = stringResource(R.string.assistant_opt_share_live_sub),
                                checked = shareLiveAmounts,
                                testTag = "assistant_toggle_share_live",
                                onCheckedChange = { enabled ->
                                    shareLiveAmounts = enabled
                                    configStore.setShareLiveAmountsEnabled(enabled)
                                }
                            )
                        }
                        HorizontalDivider(color = AiHubBorder)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.assistant_opt_clear_chat),
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AiHubCoral
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = AiHubCoral
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onClearChat()
                            },
                            modifier = Modifier.testTag("assistant_clear_chat_item")
                        )
                    }
                }

                IconButton(
                    onClick = requestClose,
                    modifier = Modifier.testTag("assistant_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.ai_import_close_cd),
                        tint = AiHubMuted
                    )
                }
            }

            HorizontalDivider(color = AiHubBorder)

            // Main Chat Stream / Setup / Starters
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!geminiReady || keyInvalidated || activeModelId.isBlank()) {
                    item(key = "setup_card") {
                        AssistantSetupCard(
                            onOpenAiSettings = {
                                onDismiss()
                                onOpenAiSettings()
                            },
                            onOpenImportHub = {
                                onDismiss()
                                onOpenImportHub()
                            }
                        )
                    }
                } else if (messages.isEmpty()) {
                    item(key = "starter_chips") {
                        AssistantStarterSection(
                            onPickStarter = { prompt ->
                                sendPrompt(prompt, null)
                            }
                        )
                    }
                }

                items(items = messages, key = { it.id }) { msg ->
                    if (msg.role == AssistantMessageRole.USER) {
                        AssistantUserBubble(message = msg)
                    } else {
                        val updateEntry: (String, (AssistantCommandEntry) -> AssistantCommandEntry) -> Unit =
                            { entryId, transform ->
                                onUpdateMessage(msg.id) { prev ->
                                    prev.copy(
                                        commands = prev.commands.map { e ->
                                            if (e.id == entryId) transform(e) else e
                                        }
                                    )
                                }
                            }
                        val runSingleCommand: (AssistantCommandEntry) -> Unit = { entry ->
                            updateEntry(entry.id) {
                                it.copy(status = AssistantCommandStatus.RUNNING, errorMessage = null)
                            }
                            onExecuteCommand(entry.command, entry.selectedAccountId) { outcome ->
                                when (outcome) {
                                    is AssistantCommandOutcome.Success -> {
                                        updateEntry(entry.id) {
                                            it.copy(
                                                status = AssistantCommandStatus.DONE,
                                                undoData = outcome.undo,
                                                errorMessage = null
                                            )
                                        }
                                        if (entry.command is AssistantCommand.Navigate) {
                                            onDismiss()
                                        }
                                    }
                                    is AssistantCommandOutcome.Failed -> {
                                        updateEntry(entry.id) {
                                            it.copy(
                                                status = AssistantCommandStatus.FAILED,
                                                errorMessage = outcome.errorMessage.ifBlank {
                                                    context.getString(R.string.assistant_cmd_err_generic)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        AssistantReplyBubble(
                            message = msg,
                            copied = copiedMessageId == msg.id,
                            currencySymbol = state.settings.currency,
                            fallbackAccountId = fallbackAccountId,
                            activeAccounts = activeAccEntities,
                            onCopy = {
                                clipboardManager.setText(AnnotatedString(msg.text))
                                copiedMessageId = msg.id
                            },
                            onSaveAll = { payload ->
                                onSaveBatch(payload) { savedIds ->
                                    if (!savedIds.isEmpty) {
                                        onUpdateMessage(msg.id) { prev ->
                                            prev.copy(
                                                savedBatchIds = savedIds,
                                                isAutoSaved = false,
                                                isUndone = false
                                            )
                                        }
                                    }
                                }
                            },
                            onUndo = {
                                val ids = msg.savedBatchIds ?: return@AssistantReplyBubble
                                onUndoBatch(ids) {
                                    onUpdateMessage(msg.id) { prev ->
                                        prev.copy(isUndone = true)
                                    }
                                }
                            },
                            onReviewInImportHub = { rawJson ->
                                onReviewInImportHub(rawJson)
                            },
                            onSelectCommandAccount = { entryId, accId ->
                                updateEntry(entryId) { it.copy(selectedAccountId = accId) }
                            },
                            onRunCommand = runSingleCommand,
                            onRunAllReadyCommands = {
                                msg.commands.filter { e ->
                                    e.status == AssistantCommandStatus.PENDING &&
                                        e.command !is AssistantCommand.Navigate &&
                                        when (val c = e.command) {
                                            is AssistantCommand.RecordGoalTransaction ->
                                                if (c.mode == "deposit" || c.mode == "withdraw") e.selectedAccountId != null else true
                                            else -> true
                                        }
                                }.forEach { runSingleCommand(it) }
                            },
                            onUndoCommand = { entry ->
                                val undo = entry.undoData ?: return@AssistantReplyBubble
                                onUndoCommand(undo) { ok ->
                                    if (ok) {
                                        updateEntry(entry.id) {
                                            it.copy(status = AssistantCommandStatus.UNDONE)
                                        }
                                    }
                                }
                            }
                        )
                    }
                }

                if (isGenerating) {
                    item(key = "thinking_bubble") {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(AiHubCard)
                                .border(1.dp, AiHubBorder, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = AiHubMint,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.assistant_thinking),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 12.5.sp,
                                color = AiHubMuted
                            )
                        }
                    }
                }
            }

            // Optional transient banner (errors / voice unavailable / image optimization)
            if (transientBanner != null || isEncodingImage) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AiHubCardElevated)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isEncodingImage) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = AiHubMint,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.gemini_img_processing),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.5.sp,
                            color = AiHubMint
                        )
                    } else if (transientBanner != null) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = AiHubAmber,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = transientBanner.orEmpty(),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.5.sp,
                            color = AiHubAmber,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Sticky Bottom Composer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AiHubCard)
                    .border(width = 1.dp, color = AiHubBorder)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Optional saved checklist rule chip row
                if (availablePresets.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availablePresets.forEach { preset ->
                            val isSelected = activeRulePreset?.id == preset.id
                            Surface(
                                onClick = {
                                    activeRulePreset = if (isSelected) null else preset
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) AiHubMint.copy(alpha = 0.2f) else AiHubBg,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .border(
                                        1.dp,
                                        if (isSelected) AiHubMint else AiHubBorder,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .testTag("assistant_rule_chip_${preset.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = AiHubMint,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.assistant_rule_chip, preset.name),
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        color = if (isSelected) AiHubMint else AiHubMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Attached image thumbnail pill
                val img = attachedImage
                if (img != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(AiHubCardElevated)
                            .border(1.dp, AiHubBorder, RoundedCornerShape(10.dp))
                            .padding(start = 6.dp, top = 4.dp, bottom = 4.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Image(
                            bitmap = img.thumbnail.asImageBitmap(),
                            contentDescription = stringResource(R.string.assistant_attached_photo),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )
                        Text(
                            text = "${stringResource(R.string.assistant_attached_photo)} (${img.sizeKb} KB)",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.5.sp,
                            color = AiHubText
                        )
                        IconButton(
                            onClick = { attachedImage = null },
                            modifier = Modifier.testTag("assistant_remove_img_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.ai_import_close_cd),
                                tint = AiHubMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Input row with Voice / Gallery / Camera / Send-Stop
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = launchVoiceInput,
                        enabled = !isGenerating,
                        modifier = Modifier.testTag("assistant_voice_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = stringResource(R.string.assistant_voice_cd),
                            tint = AiHubMint
                        )
                    }
                    IconButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isGenerating && !isEncodingImage,
                        modifier = Modifier.testTag("assistant_gallery_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = stringResource(R.string.ai_gen_gallery_btn),
                            tint = AiHubText
                        )
                    }
                    IconButton(
                        onClick = {
                            val file = AiImageEncoder.createCameraCaptureFile(context)
                            pendingCameraFile = file
                            val uri = runCatching {
                                FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file
                                )
                            }.getOrNull()
                            if (uri != null) {
                                cameraLauncher.launch(uri)
                            } else {
                                AiImageEncoder.deleteFileQuietly(file)
                                pendingCameraFile = null
                                transientBanner = context.getString(R.string.gemini_img_err_unreadable)
                            }
                        },
                        enabled = !isGenerating && !isEncodingImage,
                        modifier = Modifier.testTag("assistant_camera_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = stringResource(R.string.ai_gen_camera_btn),
                            tint = AiHubText
                        )
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.assistant_input_ph),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 13.sp,
                                color = AiHubMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        textStyle = TextStyle(
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 13.5.sp,
                            color = AiHubText
                        ),
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = AiHubBg,
                            unfocusedContainerColor = AiHubBg,
                            focusedBorderColor = AiHubMint,
                            unfocusedBorderColor = AiHubBorder,
                            cursorColor = AiHubMint
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("assistant_input_field")
                    )

                    if (isGenerating) {
                        Surface(
                            onClick = {
                                activeJob?.cancel()
                                activeJob = null
                                isGenerating = false
                            },
                            shape = CircleShape,
                            color = AiHubCoral.copy(alpha = 0.2f),
                            modifier = Modifier
                                .size(48.dp)
                                .border(1.dp, AiHubCoral.copy(alpha = 0.5f), CircleShape)
                                .testTag("assistant_stop_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = stringResource(R.string.assistant_stop_cd),
                                    tint = AiHubCoral,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    } else {
                        val canSend = (inputText.isNotBlank() || attachedImage != null) && !isEncodingImage
                        Surface(
                            onClick = { sendPrompt(inputText, attachedImage) },
                            enabled = canSend,
                            shape = CircleShape,
                            color = if (canSend) AiHubMint else AiHubBorder,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("assistant_send_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = stringResource(R.string.assistant_send_cd),
                                    tint = if (canSend) AiHubMintDark else AiHubMuted,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = AiHubCardElevated,
            titleContentColor = AiHubText,
            textContentColor = AiHubMuted,
            title = {
                Text(
                    text = stringResource(R.string.ai_import_discard_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.ai_import_discard_msg),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 13.sp
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showDiscardDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.ai_import_discard_keep),
                        color = AiHubMint
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDismiss()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.ai_import_discard_confirm),
                        color = AiHubCoral
                    )
                }
            }
        )
    }
}

@Composable
private fun AssistantToggleMenuRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.5.sp,
                color = AiHubText
            )
            Text(
                text = subtitle,
                fontFamily = PlusJakartaFontFamily,
                fontSize = 10.5.sp,
                color = AiHubMuted,
                lineHeight = 14.sp
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = AiHubMintDark,
                checkedTrackColor = AiHubMint,
                uncheckedThumbColor = AiHubMuted,
                uncheckedTrackColor = AiHubBg
            )
        )
    }
}

@Composable
private fun AssistantSetupCard(
    onOpenAiSettings: () -> Unit,
    onOpenImportHub: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AiHubCard)
            .border(1.dp, AiHubMint.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            .padding(16.dp)
            .testTag("assistant_setup_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = AiHubMint,
            modifier = Modifier.size(28.dp)
        )
        Text(
            text = stringResource(R.string.assistant_setup_title),
            fontFamily = SoraFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = AiHubText
        )
        Text(
            text = stringResource(R.string.assistant_setup_body),
            fontFamily = PlusJakartaFontFamily,
            fontSize = 12.5.sp,
            color = AiHubMuted,
            lineHeight = 18.sp
        )
        Surface(
            onClick = onOpenAiSettings,
            shape = RoundedCornerShape(10.dp),
            color = AiHubMint,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("assistant_open_settings_btn")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = null,
                    tint = AiHubMintDark,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.ai_gen_open_settings_btn),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    color = AiHubMintDark
                )
            }
        }
        OutlinedButton(
            onClick = onOpenImportHub,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AiHubText),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("assistant_open_offline_import_btn")
        ) {
            Icon(
                imageVector = Icons.Rounded.OpenInNew,
                contentDescription = null,
                tint = AiHubMint,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.assistant_setup_offline_btn),
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun AssistantStarterSection(
    onPickStarter: (String) -> Unit
) {
    val starters = listOf(
        stringResource(R.string.assistant_starter_dishes),
        stringResource(R.string.assistant_starter_expenses),
        stringResource(R.string.assistant_starter_add),
        stringResource(R.string.assistant_starter_debts)
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        starters.forEach { text ->
            Surface(
                onClick = { onPickStarter(text) },
                shape = RoundedCornerShape(12.dp),
                color = AiHubCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .border(1.dp, AiHubBorder, RoundedCornerShape(12.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = AiHubMint,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = text,
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = AiHubText
                    )
                }
            }
        }
    }
}

@Composable
private fun AssistantUserBubble(message: AssistantChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 290.dp)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
                .background(AiHubMint.copy(alpha = 0.16f))
                .border(
                    1.dp,
                    AiHubMint.copy(alpha = 0.34f),
                    RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
                )
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (!message.attachedImageLabel.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = AiHubMint,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = message.attachedImageLabel,
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp,
                        color = AiHubMint
                    )
                }
            }
            if (message.text.isNotBlank()) {
                Text(
                    text = message.text,
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 13.sp,
                    color = AiHubText,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

@Composable
private fun AssistantReplyBubble(
    message: AssistantChatMessage,
    copied: Boolean,
    currencySymbol: String,
    fallbackAccountId: Int?,
    activeAccounts: List<com.example.data.AccountEntity>,
    onCopy: () -> Unit,
    onSaveAll: (SelectedAiImportPayload) -> Unit,
    onUndo: () -> Unit,
    onReviewInImportHub: (String) -> Unit,
    onSelectCommandAccount: (String, Int?) -> Unit,
    onRunCommand: (AssistantCommandEntry) -> Unit,
    onRunAllReadyCommands: () -> Unit,
    onUndoCommand: (AssistantCommandEntry) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
                .background(if (message.isError) AiHubCoral.copy(alpha = 0.12f) else AiHubCard)
                .border(
                    1.dp,
                    if (message.isError) AiHubCoral.copy(alpha = 0.45f) else AiHubBorder,
                    RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
                )
                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 6.dp)
        ) {
            Text(
                text = message.text,
                fontFamily = PlusJakartaFontFamily,
                fontSize = 13.sp,
                color = if (message.isError) AiHubCoral else AiHubText,
                lineHeight = 19.sp,
                modifier = Modifier.padding(end = 6.dp)
            )
            if (message.text.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (copied) {
                        Text(
                            text = stringResource(R.string.assistant_copied_hint),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 10.sp,
                            color = AiHubMint
                        )
                    }
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.testTag("assistant_copy_reply_btn")
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.assistant_copy_cd),
                            tint = if (copied) AiHubMint else AiHubMuted,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        if (message.actionBatch != null || !message.rawImportJson.isNullOrBlank()) {
            PocketAssistantActionCard(
                message = message,
                currencySymbol = currencySymbol,
                fallbackAccountId = fallbackAccountId,
                onSaveAll = onSaveAll,
                onUndo = onUndo,
                onReviewInImportHub = onReviewInImportHub
            )
        }

        if (message.commands.isNotEmpty() || message.blockedCommandCount > 0) {
            PocketAssistantCommandsCard(
                commands = message.commands,
                blockedCommandCount = message.blockedCommandCount,
                activeAccounts = activeAccounts,
                onSelectAccount = onSelectCommandAccount,
                onRunCommand = onRunCommand,
                onRunAllReady = onRunAllReadyCommands,
                onUndoCommand = onUndoCommand
            )
        }
    }
}
