package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AccountEntity
import com.example.data.BudgetEntity
import com.example.data.CategoryEntity
import com.example.data.DebtEntity
import com.example.data.PersonEntity
import com.example.data.ReminderEntity
import com.example.data.TransactionEntity
import com.example.domain.aiimport.AiImportBatch
import com.example.domain.aiimport.AiImportErrorType
import com.example.domain.aiimport.AiImportModule
import com.example.domain.aiimport.AiImportParseResult
import com.example.domain.aiimport.AiImportParser
import com.example.domain.aiimport.AiImportPromptBuilder
import com.example.domain.aiimport.AiImportWorkspaceContext
import com.example.domain.aiimport.AiImageEncodeResult
import com.example.domain.aiimport.AiImageEncoder
import com.example.domain.aiimport.AiPromptMode
import com.example.domain.aiimport.AiPromptPreset
import com.example.domain.aiimport.AiPromptPresetStore
import com.example.domain.aiimport.ApiKeyReadResult
import com.example.domain.aiimport.EncodedAiImage
import com.example.domain.aiimport.GeminiAiConfigStore
import com.example.domain.aiimport.GeminiApiClient
import com.example.domain.aiimport.GeminiApiError
import com.example.domain.aiimport.GeminiGenerateResult
import com.example.domain.aiimport.PresetSaveResult
import com.example.domain.aiimport.ParsedImportBudgetPlan
import com.example.domain.aiimport.ParsedImportChecklist
import com.example.domain.aiimport.ParsedImportDebt
import com.example.domain.aiimport.ParsedImportNote
import com.example.domain.aiimport.ParsedImportReminder
import com.example.domain.aiimport.ParsedImportTransaction
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

data class SelectedAiImportPayload(
    val checklists: List<ParsedImportChecklist> = emptyList(),
    val transactions: List<ParsedImportTransaction> = emptyList(),
    val notes: List<ParsedImportNote> = emptyList(),
    val reminders: List<ParsedImportReminder> = emptyList(),
    val budgetPlans: List<ParsedImportBudgetPlan> = emptyList(),
    val debts: List<ParsedImportDebt> = emptyList()
)

private sealed interface InlineTxPickerTarget {
    data class SourceAccount(val localKey: String) : InlineTxPickerTarget
    data class DestAccount(val localKey: String) : InlineTxPickerTarget
    data class Category(val localKey: String, val txType: String) : InlineTxPickerTarget
    data class BudgetCategory(val catLocalKey: String) : InlineTxPickerTarget
    data class DebtAccount(val debtLocalKey: String) : InlineTxPickerTarget
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiImportHubSheet(
    open: Boolean,
    workspaceContext: AiImportWorkspaceContext,
    activeAccounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    existingTransactions: List<TransactionEntity>,
    existingReminders: List<ReminderEntity>,
    existingBudgets: List<BudgetEntity> = emptyList(),
    existingDebts: List<DebtEntity> = emptyList(),
    existingPeople: List<PersonEntity> = emptyList(),
    initialModule: AiImportModule = AiImportModule.ALL,
    initialImportJson: String? = null,
    onDismiss: () -> Unit,
    onOpenAiSettings: () -> Unit = {},
    onOpenStatementImport: () -> Unit = {},
    onImportBatch: (SelectedAiImportPayload) -> Unit
) {
    if (!open) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val geminiConfigStore = remember(context) { GeminiAiConfigStore(context) }
    val geminiConfigured = remember(open) { geminiConfigStore.isReadyForGeneration() }
    val geminiKeyInvalidated = remember(open) { geminiConfigStore.isKeyInvalidated() }
    val geminiModelId = remember(open) { geminiConfigStore.getSelectedModelId() }

    // 0 = Generate, 1 = Prompt (offline), 2 = Import
    var activeTab by remember { mutableIntStateOf(if (geminiConfigured) 0 else 1) }
    var selectedModule by remember(initialModule) { mutableStateOf(initialModule) }
    val promptPrefs = remember(context) {
        context.getSharedPreferences(AiPromptPresetStore.PREFS_NAME, Context.MODE_PRIVATE)
    }
    val presetStore = remember(promptPrefs) { AiPromptPresetStore(promptPrefs) }
    var promptMode by remember {
        val savedName = promptPrefs.getString(KEY_PROMPT_MODE, AiPromptMode.READY.name)
        val initialMode = runCatching { AiPromptMode.valueOf(savedName ?: AiPromptMode.READY.name) }
            .getOrDefault(AiPromptMode.READY)
        mutableStateOf(initialMode)
    }
    var customInstructions by remember(selectedModule) {
        mutableStateOf(promptPrefs.getString(customInstrPrefKey(selectedModule), "").orEmpty())
    }
    var presets by remember(selectedModule) { mutableStateOf(presetStore.loadPresets(selectedModule)) }
    var activePresetId by remember(selectedModule) { mutableStateOf(presetStore.loadActivePresetId(selectedModule)) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var managingPreset by remember { mutableStateOf<AiPromptPreset?>(null) }
    var renamingPreset by remember { mutableStateOf<AiPromptPreset?>(null) }
    var deletingPreset by remember { mutableStateOf<AiPromptPreset?>(null) }
    var presetFeedbackRes by remember { mutableStateOf<Int?>(null) }
    var promptExpanded by remember { mutableStateOf(false) }
    var copiedFeedback by remember { mutableStateOf(false) }

    var pastedJson by remember { mutableStateOf("") }
    var attachedFileName by remember { mutableStateOf<String?>(null) }
    var isParsing by remember { mutableStateOf(false) }
    var parseError by remember { mutableStateOf<AiImportParseResult.Error?>(null) }
    var parsedBatch by remember { mutableStateOf<AiImportBatch?>(null) }

    var selectedChecklistKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedTxKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedNoteKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedReminderKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedBudgetKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedDebtKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    var fallbackAccountId by remember(activeAccounts) { mutableStateOf(activeAccounts.firstOrNull()?.id) }
    var txAccountOverrides by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var txToAccountOverrides by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var txCategoryOverrides by remember { mutableStateOf<Map<String, Int?>>(emptyMap()) }
    var budgetCatOverrides by remember { mutableStateOf<Map<String, Int?>>(emptyMap()) }
    var debtAffectBalanceMap by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var debtAccountOverrides by remember { mutableStateOf<Map<String, Int?>>(emptyMap()) }
    var inlinePicker by remember { mutableStateOf<InlineTxPickerTarget?>(null) }

    var checklistsExpanded by remember { mutableStateOf(true) }
    var txsExpanded by remember { mutableStateOf(true) }
    var notesExpanded by remember { mutableStateOf(true) }
    var remindersExpanded by remember { mutableStateOf(true) }
    var budgetsExpanded by remember { mutableStateOf(true) }
    var debtsExpanded by remember { mutableStateOf(true) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val promptText = remember(workspaceContext, selectedModule, promptMode, customInstructions) {
        when (promptMode) {
            AiPromptMode.READY -> AiImportPromptBuilder.buildPrompt(workspaceContext, selectedModule)
            AiPromptMode.CUSTOM_BASE -> AiImportPromptBuilder.buildBaseSchemaPrompt(
                context = workspaceContext,
                targetModule = selectedModule,
                customInstructions = customInstructions
            )
        }
    }

    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback) {
            delay(1600)
            copiedFeedback = false
        }
    }

    LaunchedEffect(presetFeedbackRes) {
        if (presetFeedbackRes != null) {
            delay(1600)
            presetFeedbackRes = null
        }
    }

    val activePreset = remember(presets, activePresetId) {
        presets.firstOrNull { it.id == activePresetId }
    }
    val isActivePresetModified = activePreset != null &&
        customInstructions.isNotBlank() &&
        customInstructions != activePreset.text

    var generateInputText by remember { mutableStateOf("") }
    var attachedImage by remember { mutableStateOf<EncodedAiImage?>(null) }
    var isEncodingImage by remember { mutableStateOf(false) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var isGenerating by remember { mutableStateOf(false) }
    var activeGenerateJob by remember { mutableStateOf<Job?>(null) }
    var generateErrorMessage by remember { mutableStateOf<String?>(null) }
    var generateRawFallback by remember { mutableStateOf<String?>(null) }
    var rawCopiedFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(rawCopiedFeedback) {
        if (rawCopiedFeedback) {
            delay(1600)
            rawCopiedFeedback = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeGenerateJob?.cancel()
            activeGenerateJob = null
            AiImageEncoder.cleanupCameraCaptures(context)
        }
    }

    val hasUnsavedWork = pastedJson.isNotBlank() ||
        parsedBatch != null ||
        generateInputText.isNotBlank() ||
        attachedImage != null ||
        isGenerating

    val runParse: (String) -> Unit = { input ->
        focusManager.clearFocus()
        keyboardController?.hide()
        isParsing = true
        parseError = null
        scope.launch {
            val result = AiImportParser.parse(
                rawInput = input,
                activeAccounts = activeAccounts,
                categories = categories,
                existingTransactions = existingTransactions,
                existingReminders = existingReminders,
                existingBudgets = existingBudgets,
                existingDebts = existingDebts,
                existingPeople = existingPeople
            )
            isParsing = false
            when (result) {
                is AiImportParseResult.Success -> {
                    val b = result.batch
                    parsedBatch = b
                    txAccountOverrides = emptyMap()
                    txToAccountOverrides = emptyMap()
                    txCategoryOverrides = emptyMap()
                    budgetCatOverrides = emptyMap()
                    debtAffectBalanceMap = emptyMap()
                    debtAccountOverrides = emptyMap()
                    selectedChecklistKeys = b.checklists.map { it.localKey }.toSet()
                    selectedNoteKeys = b.notes.map { it.localKey }.toSet()
                    selectedReminderKeys = b.reminders.filter { !it.isLikelyDuplicate }.map { it.localKey }.toSet()
                    selectedBudgetKeys = b.budgetPlans.filter { !it.isLikelyDuplicate }.map { it.localKey }.toSet()
                    selectedDebtKeys = b.debts.filter { !it.isLikelyDuplicate }.map { it.localKey }.toSet()
                    selectedTxKeys = b.transactions.filter { tx ->
                        val effAcc = tx.resolvedAccountId ?: fallbackAccountId
                        val transferOk = tx.type != "transfer" ||
                            (tx.resolvedToAccountId != null && tx.resolvedToAccountId != effAcc)
                        !tx.isLikelyDuplicate && transferOk
                    }.map { it.localKey }.toSet()
                }
                is AiImportParseResult.Error -> {
                    parsedBatch = null
                    selectedChecklistKeys = emptySet()
                    selectedTxKeys = emptySet()
                    selectedNoteKeys = emptySet()
                    selectedReminderKeys = emptySet()
                    selectedBudgetKeys = emptySet()
                    selectedDebtKeys = emptySet()
                    parseError = result
                }
            }
        }
    }

    LaunchedEffect(open, initialImportJson) {
        if (open && !initialImportJson.isNullOrBlank()) {
            activeTab = 2
            pastedJson = initialImportJson
            attachedFileName = null
            parseError = null
            runParse(initialImportJson)
        }
    }

    val processImageUri: (Uri, File?) -> Unit = { uri, cameraTempFile ->
        isEncodingImage = true
        generateErrorMessage = null
        scope.launch {
            val encodeResult = AiImageEncoder.encodeUri(context, uri)
            isEncodingImage = false
            AiImageEncoder.deleteFileQuietly(cameraTempFile)
            when (encodeResult) {
                is AiImageEncodeResult.Success -> {
                    attachedImage = encodeResult.image
                }
                AiImageEncodeResult.Unreadable -> {
                    generateErrorMessage = context.getString(R.string.gemini_img_err_unreadable)
                }
                AiImageEncodeResult.TooLarge -> {
                    generateErrorMessage = context.getString(R.string.gemini_img_err_too_large)
                }
            }
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            AiImageEncoder.deleteFileQuietly(pendingCameraFile)
            pendingCameraFile = null
            processImageUri(uri, null)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (success && file != null && file.exists()) {
            val fileUri = Uri.fromFile(file)
            processImageUri(fileUri, file)
        } else {
            AiImageEncoder.deleteFileQuietly(file)
        }
    }

    val launchCameraCapture: () -> Unit = {
        runCatching {
            AiImageEncoder.deleteFileQuietly(pendingCameraFile)
            val newFile = AiImageEncoder.createCameraCaptureFile(context)
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                newFile
            )
            pendingCameraFile = newFile
            cameraLauncher.launch(contentUri)
        }.onFailure {
            AiImageEncoder.deleteFileQuietly(pendingCameraFile)
            pendingCameraFile = null
            generateErrorMessage = context.getString(R.string.gemini_camera_unavailable)
        }
    }

    val runGeminiGenerate: () -> Unit = {
        if (!isGenerating) {
            focusManager.clearFocus()
            keyboardController?.hide()
            generateErrorMessage = null
            generateRawFallback = null

            val keyRes = geminiConfigStore.readApiKeyResult()
            val curModel = geminiConfigStore.getSelectedModelId()
            val img = attachedImage
            val trimmedInput = generateInputText.trim()

            when {
                keyRes is ApiKeyReadResult.Invalidated -> {
                    generateErrorMessage = context.getString(R.string.gemini_status_invalidated)
                }
                keyRes is ApiKeyReadResult.Missing -> {
                    generateErrorMessage = context.getString(R.string.gemini_err_missing_key)
                }
                curModel.isBlank() -> {
                    generateErrorMessage = context.getString(R.string.gemini_err_missing_model)
                }
                trimmedInput.isEmpty() && img == null -> Unit
                keyRes is ApiKeyReadResult.Success -> {
                    val composedPrompt = buildString {
                        append(promptText)
                        append("\n\n")
                        if (trimmedInput.isNotEmpty()) {
                            append("User Input:\n")
                            append(trimmedInput)
                        }
                        if (img != null) {
                            if (trimmedInput.isNotEmpty()) append("\n\n")
                            append("Extract structured JSON from the attached image following the schema above.")
                        }
                    }

                    // Clear stale preview before running a new request
                    parsedBatch = null
                    parseError = null
                    selectedChecklistKeys = emptySet()
                    selectedTxKeys = emptySet()
                    selectedNoteKeys = emptySet()
                    selectedReminderKeys = emptySet()
                    selectedBudgetKeys = emptySet()
                    selectedDebtKeys = emptySet()

                    isGenerating = true
                    activeGenerateJob = scope.launch {
                        try {
                            val result = GeminiApiClient.generateImportJson(
                                apiKey = keyRes.apiKey,
                                modelId = curModel,
                                promptText = composedPrompt,
                                attachedImageBase64 = img?.base64,
                                attachedMimeType = img?.mimeType ?: "image/jpeg"
                            )
                            when (result) {
                                is GeminiGenerateResult.Success -> {
                                    val parseRes = AiImportParser.parse(
                                        rawInput = result.text,
                                        activeAccounts = activeAccounts,
                                        categories = categories,
                                        existingTransactions = existingTransactions,
                                        existingReminders = existingReminders,
                                        existingBudgets = existingBudgets,
                                        existingDebts = existingDebts,
                                        existingPeople = existingPeople
                                    )
                                    when (parseRes) {
                                        is AiImportParseResult.Success -> {
                                            val b = parseRes.batch
                                            pastedJson = result.text
                                            attachedFileName = null
                                            parsedBatch = b
                                            parseError = null
                                            txAccountOverrides = emptyMap()
                                            txToAccountOverrides = emptyMap()
                                            txCategoryOverrides = emptyMap()
                                            budgetCatOverrides = emptyMap()
                                            debtAffectBalanceMap = emptyMap()
                                            debtAccountOverrides = emptyMap()
                                            selectedChecklistKeys = b.checklists.map { it.localKey }.toSet()
                                            selectedNoteKeys = b.notes.map { it.localKey }.toSet()
                                            selectedReminderKeys = b.reminders.filter { !it.isLikelyDuplicate }.map { it.localKey }.toSet()
                                            selectedBudgetKeys = b.budgetPlans.filter { !it.isLikelyDuplicate }.map { it.localKey }.toSet()
                                            selectedDebtKeys = b.debts.filter { !it.isLikelyDuplicate }.map { it.localKey }.toSet()
                                            selectedTxKeys = b.transactions.filter { tx ->
                                                val effAcc = tx.resolvedAccountId ?: fallbackAccountId
                                                val transferOk = tx.type != "transfer" ||
                                                    (tx.resolvedToAccountId != null && tx.resolvedToAccountId != effAcc)
                                                !tx.isLikelyDuplicate && transferOk
                                            }.map { it.localKey }.toSet()
                                            activeTab = 2
                                        }
                                        is AiImportParseResult.Error -> {
                                            generateErrorMessage = context.getString(
                                                when (parseRes.errorType) {
                                                    AiImportErrorType.EMPTY_INPUT -> R.string.ai_import_err_empty
                                                    AiImportErrorType.PAYLOAD_TOO_LARGE -> R.string.ai_import_err_too_large
                                                    AiImportErrorType.FULL_BACKUP_DETECTED -> R.string.ai_import_err_full_backup
                                                    AiImportErrorType.INVALID_JSON -> R.string.ai_import_err_invalid_json
                                                    AiImportErrorType.NO_VALID_ITEMS -> R.string.ai_import_err_no_valid_all
                                                    AiImportErrorType.FILE_READ_ERROR -> R.string.ai_import_err_file_read
                                                }
                                            )
                                            generateRawFallback = result.text
                                        }
                                    }
                                }
                                is GeminiGenerateResult.Failure -> {
                                    generateErrorMessage = formatGeminiError(context, result.error)
                                    val partial = (result.error as? GeminiApiError.MaxTokens)?.partialText
                                    if (!partial.isNullOrBlank()) {
                                        generateRawFallback = partial
                                    }
                                }
                            }
                        } catch (_: CancellationException) {
                            // User cancelled cleanly; keep input text and image intact
                        } finally {
                            isGenerating = false
                            activeGenerateJob = null
                        }
                    }
                }
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isParsing = true
        parseError = null
        activeTab = 2
        scope.launch {
            val readResult = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = resolveDisplayName(context, uri) ?: "pocket_import.json"
                    val maxPlusOne = AiImportParser.MAX_PAYLOAD_BYTES + 1
                    val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                        val out = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        var total = 0
                        while (total < maxPlusOne) {
                            val read = stream.read(buffer, 0, minOf(buffer.size, maxPlusOne - total))
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                            total += read
                        }
                        out.toByteArray()
                    } ?: error("Cannot open stream")
                    fileName to bytes
                }
            }
            readResult.onSuccess { (fileName, bytes) ->
                attachedFileName = fileName
                if (bytes.size > AiImportParser.MAX_PAYLOAD_BYTES) {
                    isParsing = false
                    parsedBatch = null
                    parseError = AiImportParseResult.Error(AiImportErrorType.PAYLOAD_TOO_LARGE)
                } else {
                    val text = bytes.toString(Charsets.UTF_8)
                    pastedJson = text
                    runParse(text)
                }
            }.onFailure {
                isParsing = false
                parsedBatch = null
                parseError = AiImportParseResult.Error(AiImportErrorType.FILE_READ_ERROR)
            }
        }
    }

    val attemptDismiss: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
        if (hasUnsavedWork) showDiscardDialog = true else onDismiss()
    }

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target -> target != SheetValue.Hidden }
    )

    BackHandler(
        enabled = !showDiscardDialog &&
            inlinePicker == null &&
            !showSavePresetDialog &&
            managingPreset == null &&
            renamingPreset == null &&
            deletingPreset == null
    ) { attemptDismiss() }

    val resolveEffAccountId: (ParsedImportTransaction) -> Int? = { tx ->
        txAccountOverrides[tx.localKey] ?: tx.resolvedAccountId ?: fallbackAccountId
    }
    val resolveEffToAccountId: (ParsedImportTransaction) -> Int? = { tx ->
        txToAccountOverrides[tx.localKey] ?: tx.resolvedToAccountId
    }
    val resolveEffCategoryId: (ParsedImportTransaction) -> Int? = { tx ->
        if (tx.localKey in txCategoryOverrides) txCategoryOverrides[tx.localKey] else tx.resolvedCategoryId
    }

    val selectedChecklists = parsedBatch?.checklists?.filter { it.localKey in selectedChecklistKeys }.orEmpty()
    val selectedNotes = parsedBatch?.notes?.filter { it.localKey in selectedNoteKeys }.orEmpty()
    val selectedReminders = parsedBatch?.reminders?.filter { it.localKey in selectedReminderKeys }.orEmpty()
    val selectedTxs = parsedBatch?.transactions?.filter { it.localKey in selectedTxKeys }?.map { tx ->
        tx.copy(
            resolvedAccountId = resolveEffAccountId(tx),
            resolvedToAccountId = resolveEffToAccountId(tx),
            resolvedCategoryId = resolveEffCategoryId(tx)
        )
    }.orEmpty()
    val selectedBudgets = parsedBatch?.budgetPlans?.filter { it.localKey in selectedBudgetKeys }?.map { plan ->
        plan.copy(
            categories = plan.categories.map { cat ->
                val effId = if (cat.localKey in budgetCatOverrides) budgetCatOverrides[cat.localKey] else cat.resolvedCategoryId
                cat.copy(resolvedCategoryId = effId)
            }
        )
    }.orEmpty()
    val selectedDebts = parsedBatch?.debts?.filter { it.localKey in selectedDebtKeys }?.map { debt ->
        val affect = debtAffectBalanceMap[debt.localKey] ?: false
        val effAcc = if (affect) (debtAccountOverrides[debt.localKey] ?: debt.resolvedAccountId) else null
        debt.copy(
            affectAccountBalance = affect,
            resolvedAccountId = effAcc
        )
    }.orEmpty()

    val hasInvalidSelectedTx = selectedTxs.any { tx ->
        tx.resolvedAccountId == null ||
            (tx.type == "transfer" && (tx.resolvedToAccountId == null || tx.resolvedToAccountId == tx.resolvedAccountId))
    }
    val hasInvalidSelectedDebt = selectedDebts.any { debt ->
        debt.affectAccountBalance && debt.resolvedAccountId == null
    }
    val totalSelectedCount = selectedChecklists.size +
        selectedTxs.size +
        selectedNotes.size +
        selectedReminders.size +
        selectedBudgets.size +
        selectedDebts.size
    val canConfirmImport = totalSelectedCount > 0 && !hasInvalidSelectedTx && !hasInvalidSelectedDebt

    val needsFallbackAccount = parsedBatch?.transactions?.any { it.resolvedAccountId == null } == true

    ModalBottomSheet(
        onDismissRequest = attemptDismiss,
        sheetState = sheetState,
        containerColor = AiHubBg,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AiHubBg)
                .navigationBarsPadding()
                .imePadding()
                .testTag("ai_import_hub_sheet")
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 6.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(AiHubMint.copy(alpha = 0.16f))
                        .border(1.dp, AiHubMint.copy(alpha = 0.35f), RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = AiHubMint, modifier = Modifier.size(19.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ai_import_hub_title),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = AiHubText
                    )
                    Text(
                        text = stringResource(R.string.ai_import_hub_sub_v3),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.5.sp,
                        color = AiHubMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = attemptDismiss, modifier = Modifier.testTag("ai_import_close_btn")) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.ai_import_close_cd), tint = AiHubMuted)
                }
            }

            // Clean Statement (PDF / CSV) entry banner above the 3 narrow tabs
            Surface(
                onClick = {
                    activeGenerateJob?.cancel()
                    activeGenerateJob = null
                    onOpenStatementImport()
                },
                shape = RoundedCornerShape(12.dp),
                color = AiHubCardElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .heightIn(min = 48.dp)
                    .border(1.dp, AiHubCyan.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .testTag("ai_import_open_statement_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(AiHubCyan.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = AiHubCyan, modifier = Modifier.size(17.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.statement_entry_title),
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = AiHubText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.statement_entry_sub),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 10.5.sp,
                            color = AiHubMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 3-Tab Switcher: Generate | Prompt | Import
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AiHubCard)
                    .border(1.dp, AiHubBorder, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HubTabBtn(
                    label = stringResource(R.string.ai_import_tab_generate),
                    selected = activeTab == 0,
                    onClick = { if (!isGenerating) activeTab = 0 },
                    modifier = Modifier.weight(1f).testTag("ai_import_tab_generate")
                )
                HubTabBtn(
                    label = stringResource(R.string.ai_import_tab_prompt),
                    selected = activeTab == 1,
                    onClick = { if (!isGenerating) activeTab = 1 },
                    modifier = Modifier.weight(1f).testTag("ai_import_tab_prompt")
                )
                HubTabBtn(
                    label = stringResource(R.string.ai_import_tab_import),
                    selected = activeTab == 2,
                    onClick = { if (!isGenerating) activeTab = 2 },
                    modifier = Modifier.weight(1f).testTag("ai_import_tab_import")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = AiHubBorder)

            // Body
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (activeTab == 0) {
                    // ==================== TAB 1: GENERATE (BUILT-IN GEMINI AI) ====================
                    if (!geminiConfigured) {
                        AiGenerateSetupCard(
                            keyInvalidated = geminiKeyInvalidated,
                            onOpenAiSettings = {
                                activeGenerateJob?.cancel()
                                activeGenerateJob = null
                                onOpenAiSettings()
                            },
                            onUseOfflinePrompt = { activeTab = 1 }
                        )
                    } else {
                        AiGenerateConfiguredContent(
                            selectedModelId = geminiModelId,
                            selectedModule = selectedModule,
                            promptMode = promptMode,
                            customInstructions = customInstructions,
                            presets = presets,
                            activePresetId = activePresetId,
                            isActivePresetModified = isActivePresetModified,
                            presetFeedbackRes = presetFeedbackRes,
                            inputText = generateInputText,
                            attachedImage = attachedImage,
                            isEncodingImage = isEncodingImage,
                            isGenerating = isGenerating,
                            errorMessage = generateErrorMessage,
                            rawOutputFallback = generateRawFallback,
                            rawCopied = rawCopiedFeedback,
                            onSelectModule = { selectedModule = it },
                            onSelectPromptMode = { mode ->
                                promptMode = mode
                                promptPrefs.edit().putString(KEY_PROMPT_MODE, mode.name).apply()
                            },
                            onCustomInstructionsChange = { updated ->
                                customInstructions = updated
                                promptPrefs.edit()
                                    .putString(customInstrPrefKey(selectedModule), updated)
                                    .apply()
                            },
                            onSavePresetClick = { showSavePresetDialog = true },
                            onUpdatePresetClick = {
                                val target = activePreset ?: return@AiGenerateConfiguredContent
                                when (presetStore.updatePreset(selectedModule, target.id, text = customInstructions)) {
                                    is PresetSaveResult.Success -> {
                                        presets = presetStore.loadPresets(selectedModule)
                                        presetFeedbackRes = R.string.ai_preset_updated_hint
                                    }
                                    else -> Unit
                                }
                            },
                            onSaveNewPresetClick = { showSavePresetDialog = true },
                            onClearCustomInstructions = {
                                customInstructions = ""
                                activePresetId = null
                                promptPrefs.edit()
                                    .remove(customInstrPrefKey(selectedModule))
                                    .apply()
                                presetStore.setActivePresetId(selectedModule, null)
                            },
                            onSelectPreset = { preset ->
                                customInstructions = preset.text
                                activePresetId = preset.id
                                promptPrefs.edit()
                                    .putString(customInstrPrefKey(selectedModule), preset.text)
                                    .apply()
                                presetStore.setActivePresetId(selectedModule, preset.id)
                            },
                            onManagePreset = { managingPreset = it },
                            onInputTextChange = {
                                generateInputText = it
                                generateErrorMessage = null
                            },
                            onPickGallery = {
                                galleryPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onTakePhoto = launchCameraCapture,
                            onRemoveImage = {
                                attachedImage = null
                                generateErrorMessage = null
                            },
                            onCopyRawOutput = {
                                val raw = generateRawFallback ?: return@AiGenerateConfiguredContent
                                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                                    ClipData.newPlainText("Gemini Raw Output", raw)
                                )
                                rawCopiedFeedback = true
                            },
                            onOpenRawInImport = {
                                val raw = generateRawFallback ?: return@AiGenerateConfiguredContent
                                pastedJson = raw
                                attachedFileName = null
                                activeTab = 2
                                runParse(raw)
                            }
                        )
                    }
                } else if (activeTab == 1) {
                    // Module Selector Chip Row (reused)
                    AiImportModuleChipRow(
                        selectedModule = selectedModule,
                        onSelectModule = { selectedModule = it }
                    )

                    // Prompt Mode Segmented Toggle: Ready Prompt | Base Schema (Custom)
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
                            label = stringResource(R.string.ai_import_prompt_mode_ready),
                            selected = promptMode == AiPromptMode.READY,
                            onClick = {
                                promptMode = AiPromptMode.READY
                                promptPrefs.edit().putString(KEY_PROMPT_MODE, AiPromptMode.READY.name).apply()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("ai_import_mode_ready_btn")
                        )
                        HubTabBtn(
                            label = stringResource(R.string.ai_import_prompt_mode_custom_base),
                            selected = promptMode == AiPromptMode.CUSTOM_BASE,
                            onClick = {
                                promptMode = AiPromptMode.CUSTOM_BASE
                                promptPrefs.edit().putString(KEY_PROMPT_MODE, AiPromptMode.CUSTOM_BASE.name).apply()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("ai_import_mode_custom_base_btn")
                        )
                    }

                    if (promptMode == AiPromptMode.READY) {
                        // 3-Step Visual Guide
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(AiHubCard)
                                .border(1.dp, AiHubBorder, RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(stringResource(R.string.ai_import_step_1), fontFamily = PlusJakartaFontFamily, fontSize = 12.5.sp, color = AiHubText)
                            Text(stringResource(R.string.ai_import_step_2), fontFamily = PlusJakartaFontFamily, fontSize = 12.5.sp, color = AiHubText)
                            Text(stringResource(R.string.ai_import_step_3), fontFamily = PlusJakartaFontFamily, fontSize = 12.5.sp, color = AiHubText)
                        }
                    } else {
                        // Base Schema helper hint + optional saved custom instructions
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(AiHubCard)
                                .border(1.dp, AiHubBorder, RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.ai_import_base_schema_hint),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.5.sp,
                                color = AiHubMuted
                            )
                            AiPromptPresetHeaderActions(
                                canSave = customInstructions.isNotBlank(),
                                canClear = customInstructions.isNotEmpty(),
                                isActiveModified = isActivePresetModified,
                                feedbackRes = presetFeedbackRes,
                                onSaveClick = { showSavePresetDialog = true },
                                onUpdateClick = {
                                    val target = activePreset ?: return@AiPromptPresetHeaderActions
                                    when (presetStore.updatePreset(selectedModule, target.id, text = customInstructions)) {
                                        is PresetSaveResult.Success -> {
                                            presets = presetStore.loadPresets(selectedModule)
                                            presetFeedbackRes = R.string.ai_preset_updated_hint
                                        }
                                        else -> Unit
                                    }
                                },
                                onSaveNewClick = { showSavePresetDialog = true },
                                onClearClick = {
                                    customInstructions = ""
                                    activePresetId = null
                                    promptPrefs.edit()
                                        .remove(customInstrPrefKey(selectedModule))
                                        .apply()
                                    presetStore.setActivePresetId(selectedModule, null)
                                }
                            )
                            AiPromptPresetChipRow(
                                presets = presets,
                                activePresetId = activePresetId,
                                onSelectPreset = { preset ->
                                    customInstructions = preset.text
                                    activePresetId = preset.id
                                    promptPrefs.edit()
                                        .putString(customInstrPrefKey(selectedModule), preset.text)
                                        .apply()
                                    presetStore.setActivePresetId(selectedModule, preset.id)
                                },
                                onManagePreset = { preset ->
                                    managingPreset = preset
                                }
                            )
                            OutlinedTextField(
                                value = customInstructions,
                                onValueChange = { updated ->
                                    customInstructions = updated
                                    promptPrefs.edit()
                                        .putString(customInstrPrefKey(selectedModule), updated)
                                        .apply()
                                },
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.ai_import_custom_instructions_ph),
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 12.sp,
                                        color = AiHubMuted.copy(alpha = 0.6f)
                                    )
                                },
                                minLines = 3,
                                maxLines = 6,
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
                                textStyle = TextStyle(fontFamily = PlusJakartaFontFamily, fontSize = 12.sp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_import_custom_instr_input")
                            )
                        }
                    }

                    // Collapsible Prompt Preview
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(AiHubCard)
                            .border(1.dp, AiHubBorder, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.ai_import_prompt_preview_label),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = AiHubText
                            )
                            TextButton(
                                onClick = { promptExpanded = !promptExpanded },
                                modifier = Modifier.testTag("ai_import_prompt_toggle_btn")
                            ) {
                                Text(
                                    text = stringResource(
                                        if (promptExpanded) R.string.ai_import_prompt_hide else R.string.ai_import_prompt_show
                                    ),
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp,
                                    color = AiHubMint
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = if (promptExpanded) 280.dp else 120.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(AiHubBg)
                                .border(1.dp, AiHubBorder, RoundedCornerShape(10.dp))
                                .verticalScroll(rememberScrollState())
                                .padding(10.dp)
                        ) {
                            Text(
                                text = promptText,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
                                lineHeight = 15.sp,
                                color = AiHubMuted
                            )
                        }
                    }

                    // Copy + Share
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            onClick = {
                                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                                    ClipData.newPlainText("Pocket Manager AI Prompt", promptText)
                                )
                                copiedFeedback = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = AiHubMint,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("ai_import_copy_prompt_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                            ) {
                                Icon(
                                    imageVector = if (copiedFeedback) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    tint = AiHubMintDark,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(
                                        if (copiedFeedback) R.string.ai_import_copied_prompt else R.string.ai_import_copy_prompt
                                    ),
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = AiHubMintDark
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, promptText)
                                }
                                context.startActivity(
                                    Intent.createChooser(shareIntent, context.getString(R.string.ai_import_share_chooser))
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = AiHubCardElevated,
                            modifier = Modifier
                                .weight(0.85f)
                                .heightIn(min = 48.dp)
                                .border(1.dp, AiHubBorder, RoundedCornerShape(12.dp))
                                .testTag("ai_import_share_prompt_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                            ) {
                                Icon(Icons.Rounded.Share, null, tint = AiHubText, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.ai_import_share_prompt),
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp,
                                    color = AiHubText
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, null, tint = AiHubMuted, modifier = Modifier.size(14.dp))
                        Text(
                            text = stringResource(R.string.ai_import_privacy_note_v3),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.sp,
                            color = AiHubMuted
                        )
                    }
                } else {
                    // ==================== TAB 2: IMPORT ====================
                    Surface(
                        onClick = {
                            filePickerLauncher.launch(
                                arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = AiHubCardElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .border(1.dp, AiHubMint.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .testTag("ai_import_attach_file_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Icon(Icons.Rounded.UploadFile, null, tint = AiHubMint, modifier = Modifier.size(19.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.ai_import_attach_file),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = AiHubMint
                            )
                        }
                    }

                    attachedFileName?.let { fileName ->
                        Text(
                            text = stringResource(R.string.ai_import_attached_file, fileName),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.sp,
                            color = AiHubMint
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = AiHubBorder)
                        Text(stringResource(R.string.ai_import_or_paste), fontFamily = PlusJakartaFontFamily, fontSize = 11.sp, color = AiHubMuted)
                        HorizontalDivider(modifier = Modifier.weight(1f), color = AiHubBorder)
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.ai_import_paste_label),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = AiHubText
                            )
                            if (pastedJson.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        pastedJson = ""
                                        attachedFileName = null
                                        parsedBatch = null
                                        parseError = null
                                        selectedChecklistKeys = emptySet()
                                        selectedTxKeys = emptySet()
                                        selectedNoteKeys = emptySet()
                                        selectedReminderKeys = emptySet()
                                        selectedBudgetKeys = emptySet()
                                        selectedDebtKeys = emptySet()
                                    },
                                    modifier = Modifier.testTag("ai_import_clear_json_btn")
                                ) {
                                    Icon(Icons.Rounded.Close, stringResource(R.string.ai_import_clear_cd), tint = AiHubMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        OutlinedTextField(
                            value = pastedJson,
                            onValueChange = {
                                pastedJson = it
                                parseError = null
                            },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.ai_import_paste_ph),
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
                                focusedBorderColor = AiHubMint,
                                unfocusedBorderColor = AiHubBorder,
                                focusedTextColor = AiHubText,
                                unfocusedTextColor = AiHubText,
                                cursorColor = AiHubMint
                            ),
                            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.5.sp),
                            modifier = Modifier.fillMaxWidth().testTag("ai_import_paste_input")
                        )

                        Surface(
                            onClick = { runParse(pastedJson) },
                            enabled = !isParsing && pastedJson.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            color = if (pastedJson.isNotBlank()) AiHubCardElevated else AiHubCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .border(
                                    1.dp,
                                    if (pastedJson.isNotBlank()) AiHubMint.copy(alpha = 0.5f) else AiHubBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .testTag("ai_import_preview_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                if (isParsing) {
                                    CircularProgressIndicator(color = AiHubMint, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.ai_import_parsing), fontFamily = SoraFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = AiHubMint)
                                } else {
                                    Text(
                                        text = stringResource(R.string.ai_import_preview_btn),
                                        fontFamily = SoraFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = if (pastedJson.isNotBlank()) AiHubText else AiHubMuted
                                    )
                                }
                            }
                        }
                    }

                    parseError?.let { err ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(AiHubCoral.copy(alpha = 0.14f))
                                .border(1.dp, AiHubCoral.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, null, tint = AiHubCoral, modifier = Modifier.size(18.dp))
                            Text(errorMessageFor(err.errorType), fontFamily = PlusJakartaFontFamily, fontSize = 12.sp, color = AiHubText)
                        }
                    }

                    parsedBatch?.let { batch ->
                        if (batch.warnings.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(AiHubAmber.copy(alpha = 0.12f))
                                    .border(1.dp, AiHubAmber.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                batch.warnings.forEach { warn ->
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.WarningAmber, null, tint = AiHubAmber, modifier = Modifier.size(14.dp))
                                        Text(warn, fontFamily = PlusJakartaFontFamily, fontSize = 11.sp, color = AiHubAmber)
                                    }
                                }
                            }
                        }

                        // Fallback Account picker when unmatched transactions exist
                        if (batch.transactions.isNotEmpty() && activeAccounts.isNotEmpty() && needsFallbackAccount) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = stringResource(R.string.ai_import_fallback_account_label),
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp,
                                    color = AiHubAmber
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    activeAccounts.forEach { acc ->
                                        val isSel = fallbackAccountId == acc.id
                                        Surface(
                                            onClick = { fallbackAccountId = acc.id },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isSel) AiHubMint else AiHubCard,
                                            modifier = Modifier
                                                .heightIn(min = 38.dp)
                                                .border(1.dp, if (isSel) AiHubMint else AiHubBorder, RoundedCornerShape(8.dp))
                                        ) {
                                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                                Text(
                                                    text = acc.name,
                                                    fontFamily = PlusJakartaFontFamily,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 11.5.sp,
                                                    color = if (isSel) AiHubMintDark else AiHubText
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 1. Checklists section
                        if (batch.checklists.isNotEmpty()) {
                            val allCl = selectedChecklistKeys.size == batch.checklists.size
                            AiImportSectionHeader(
                                title = stringResource(R.string.ai_import_section_checklists_xy, selectedChecklistKeys.size, batch.checklists.size),
                                expanded = checklistsExpanded,
                                allSelected = allCl,
                                onToggleExpand = { checklistsExpanded = !checklistsExpanded },
                                onToggleSelectAll = {
                                    selectedChecklistKeys = if (allCl) emptySet() else batch.checklists.map { it.localKey }.toSet()
                                }
                            )
                            if (checklistsExpanded) {
                                batch.checklists.forEach { cl ->
                                    val isSel = cl.localKey in selectedChecklistKeys
                                    ParsedChecklistPreviewCard(
                                        checklist = cl,
                                        selected = isSel,
                                        onToggle = {
                                            selectedChecklistKeys = if (isSel) selectedChecklistKeys - cl.localKey else selectedChecklistKeys + cl.localKey
                                        }
                                    )
                                }
                            }
                        }

                        // 2. Transactions section
                        if (batch.transactions.isNotEmpty()) {
                            val allTx = selectedTxKeys.size == batch.transactions.size
                            AiImportSectionHeader(
                                title = stringResource(R.string.ai_import_section_transactions_xy, selectedTxKeys.size, batch.transactions.size),
                                expanded = txsExpanded,
                                allSelected = allTx,
                                onToggleExpand = { txsExpanded = !txsExpanded },
                                onToggleSelectAll = {
                                    selectedTxKeys = if (allTx) {
                                        emptySet()
                                    } else {
                                        batch.transactions.filter { tx ->
                                            val effAcc = resolveEffAccountId(tx)
                                            val effTo = resolveEffToAccountId(tx)
                                            tx.type != "transfer" || (effTo != null && effTo != effAcc)
                                        }.map { it.localKey }.toSet()
                                    }
                                }
                            )
                            if (txsExpanded) {
                                batch.transactions.forEach { tx ->
                                    val isSel = tx.localKey in selectedTxKeys
                                    ParsedTransactionPreviewCard(
                                        tx = tx,
                                        accounts = activeAccounts,
                                        categories = categories,
                                        selected = isSel,
                                        effectiveAccountId = resolveEffAccountId(tx),
                                        effectiveToAccountId = resolveEffToAccountId(tx),
                                        effectiveCategoryId = resolveEffCategoryId(tx),
                                        onToggle = {
                                            selectedTxKeys = if (isSel) selectedTxKeys - tx.localKey else selectedTxKeys + tx.localKey
                                        },
                                        onPickAccount = { inlinePicker = InlineTxPickerTarget.SourceAccount(tx.localKey) },
                                        onPickToAccount = { inlinePicker = InlineTxPickerTarget.DestAccount(tx.localKey) },
                                        onPickCategory = { inlinePicker = InlineTxPickerTarget.Category(tx.localKey, tx.type) }
                                    )
                                }
                            }
                        }

                        // 3. Notes section
                        if (batch.notes.isNotEmpty()) {
                            val allNotes = selectedNoteKeys.size == batch.notes.size
                            AiImportSectionHeader(
                                title = stringResource(R.string.ai_import_section_notes_xy, selectedNoteKeys.size, batch.notes.size),
                                expanded = notesExpanded,
                                allSelected = allNotes,
                                onToggleExpand = { notesExpanded = !notesExpanded },
                                onToggleSelectAll = {
                                    selectedNoteKeys = if (allNotes) emptySet() else batch.notes.map { it.localKey }.toSet()
                                }
                            )
                            if (notesExpanded) {
                                batch.notes.forEach { note ->
                                    val isSel = note.localKey in selectedNoteKeys
                                    ParsedNotePreviewCard(
                                        note = note,
                                        selected = isSel,
                                        onToggle = {
                                            selectedNoteKeys = if (isSel) selectedNoteKeys - note.localKey else selectedNoteKeys + note.localKey
                                        }
                                    )
                                }
                            }
                        }

                        // 4. Reminders section
                        if (batch.reminders.isNotEmpty()) {
                            val allRems = selectedReminderKeys.size == batch.reminders.size
                            AiImportSectionHeader(
                                title = stringResource(R.string.ai_import_section_reminders_xy, selectedReminderKeys.size, batch.reminders.size),
                                expanded = remindersExpanded,
                                allSelected = allRems,
                                onToggleExpand = { remindersExpanded = !remindersExpanded },
                                onToggleSelectAll = {
                                    selectedReminderKeys = if (allRems) emptySet() else batch.reminders.map { it.localKey }.toSet()
                                }
                            )
                            if (remindersExpanded) {
                                batch.reminders.forEach { rem ->
                                    val isSel = rem.localKey in selectedReminderKeys
                                    ParsedReminderPreviewCard(
                                        reminder = rem,
                                        selected = isSel,
                                        onToggle = {
                                            selectedReminderKeys = if (isSel) selectedReminderKeys - rem.localKey else selectedReminderKeys + rem.localKey
                                        }
                                    )
                                }
                            }
                        }

                        // 5. Budget Plans section
                        if (batch.budgetPlans.isNotEmpty()) {
                            val allBudgets = selectedBudgetKeys.size == batch.budgetPlans.size
                            AiImportSectionHeader(
                                title = stringResource(R.string.ai_import_section_budgets_xy, selectedBudgetKeys.size, batch.budgetPlans.size),
                                expanded = budgetsExpanded,
                                allSelected = allBudgets,
                                onToggleExpand = { budgetsExpanded = !budgetsExpanded },
                                onToggleSelectAll = {
                                    selectedBudgetKeys = if (allBudgets) emptySet() else batch.budgetPlans.map { it.localKey }.toSet()
                                }
                            )
                            if (budgetsExpanded) {
                                batch.budgetPlans.forEach { plan ->
                                    val isSel = plan.localKey in selectedBudgetKeys
                                    ParsedBudgetPlanPreviewCard(
                                        plan = plan,
                                        categories = categories,
                                        categoryOverrides = budgetCatOverrides,
                                        selected = isSel,
                                        onToggle = {
                                            selectedBudgetKeys = if (isSel) selectedBudgetKeys - plan.localKey else selectedBudgetKeys + plan.localKey
                                        },
                                        onPickCategory = { catKey ->
                                            inlinePicker = InlineTxPickerTarget.BudgetCategory(catKey)
                                        }
                                    )
                                }
                            }
                        }

                        // 6. Borrow / Lend section
                        if (batch.debts.isNotEmpty()) {
                            val allDebts = selectedDebtKeys.size == batch.debts.size
                            AiImportSectionHeader(
                                title = stringResource(R.string.ai_import_section_debts_xy, selectedDebtKeys.size, batch.debts.size),
                                expanded = debtsExpanded,
                                allSelected = allDebts,
                                onToggleExpand = { debtsExpanded = !debtsExpanded },
                                onToggleSelectAll = {
                                    selectedDebtKeys = if (allDebts) emptySet() else batch.debts.map { it.localKey }.toSet()
                                }
                            )
                            if (debtsExpanded) {
                                batch.debts.forEach { debt ->
                                    val isSel = debt.localKey in selectedDebtKeys
                                    val affect = debtAffectBalanceMap[debt.localKey] ?: false
                                    val effAccId = debtAccountOverrides[debt.localKey] ?: debt.resolvedAccountId
                                    ParsedDebtPreviewCard(
                                        debt = debt,
                                        accounts = activeAccounts,
                                        selected = isSel,
                                        affectBalance = affect,
                                        effectiveAccountId = effAccId,
                                        onToggle = {
                                            selectedDebtKeys = if (isSel) selectedDebtKeys - debt.localKey else selectedDebtKeys + debt.localKey
                                        },
                                        onToggleLedgerOnly = { ledgerOnly ->
                                            val newAffect = !ledgerOnly
                                            debtAffectBalanceMap = debtAffectBalanceMap + (debt.localKey to newAffect)
                                            if (newAffect && effAccId == null && activeAccounts.isNotEmpty()) {
                                                debtAccountOverrides = debtAccountOverrides + (debt.localKey to fallbackAccountId)
                                            }
                                        },
                                        onPickAccount = {
                                            inlinePicker = InlineTxPickerTarget.DebtAccount(debt.localKey)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Sticky Footer
            if (activeTab == 0 && geminiConfigured) {
                val canGenerate = !isEncodingImage && (generateInputText.isNotBlank() || attachedImage != null)
                HorizontalDivider(color = AiHubBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isGenerating) {
                        Surface(
                            onClick = {
                                activeGenerateJob?.cancel()
                                activeGenerateJob = null
                                isGenerating = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = AiHubCardElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .border(1.dp, AiHubCoral.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                .testTag("ai_gen_cancel_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text(
                                    text = stringResource(R.string.ai_import_cancel),
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = AiHubCoral
                                )
                            }
                        }
                    } else {
                        Surface(
                            onClick = runGeminiGenerate,
                            enabled = canGenerate,
                            shape = RoundedCornerShape(12.dp),
                            color = if (canGenerate) AiHubMint else AiHubCardElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("ai_gen_submit_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (canGenerate) AiHubMintDark else AiHubMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.ai_gen_cta),
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = if (canGenerate) AiHubMintDark else AiHubMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            } else if (activeTab == 2 && parsedBatch != null) {
                HorizontalDivider(color = AiHubBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = attemptDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.ai_import_cancel), fontFamily = PlusJakartaFontFamily, fontWeight = FontWeight.SemiBold, color = AiHubMuted)
                    }
                    Surface(
                        onClick = {
                            if (canConfirmImport) {
                                onImportBatch(
                                    SelectedAiImportPayload(
                                        checklists = selectedChecklists,
                                        transactions = selectedTxs,
                                        notes = selectedNotes,
                                        reminders = selectedReminders,
                                        budgetPlans = selectedBudgets,
                                        debts = selectedDebts
                                    )
                                )
                            }
                        },
                        enabled = canConfirmImport,
                        shape = RoundedCornerShape(12.dp),
                        color = if (canConfirmImport) AiHubMint else AiHubCardElevated,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ai_import_confirm_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text(
                                text = when (totalSelectedCount) {
                                    0 -> stringResource(R.string.ai_import_import_items_cta_empty)
                                    1 -> stringResource(R.string.ai_import_import_items_cta_one)
                                    else -> stringResource(R.string.ai_import_import_items_cta, totalSelectedCount)
                                },
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = if (canConfirmImport) AiHubMintDark else AiHubMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    // Inline Account / Category Picker Dialog for transaction rows
    when (val picker = inlinePicker) {
        is InlineTxPickerTarget.SourceAccount -> {
            AlertDialog(
                onDismissRequest = { inlinePicker = null },
                title = { Text(stringResource(R.string.ai_import_pick_account_title)) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        activeAccounts.forEach { acc ->
                            TextButton(
                                onClick = {
                                    txAccountOverrides = txAccountOverrides + (picker.localKey to acc.id)
                                    inlinePicker = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(acc.name, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { inlinePicker = null }) {
                        Text(stringResource(R.string.ai_import_cancel))
                    }
                }
            )
        }
        is InlineTxPickerTarget.DestAccount -> {
            AlertDialog(
                onDismissRequest = { inlinePicker = null },
                title = { Text(stringResource(R.string.ai_import_pick_dest_title)) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        activeAccounts.forEach { acc ->
                            TextButton(
                                onClick = {
                                    txToAccountOverrides = txToAccountOverrides + (picker.localKey to acc.id)
                                    inlinePicker = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(acc.name, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { inlinePicker = null }) {
                        Text(stringResource(R.string.ai_import_cancel))
                    }
                }
            )
        }
        is InlineTxPickerTarget.Category -> {
            val matchingCats = categories.filter { it.kind.equals(picker.txType, ignoreCase = true) }
            AlertDialog(
                onDismissRequest = { inlinePicker = null },
                title = { Text(stringResource(R.string.ai_import_pick_category_title)) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        TextButton(
                            onClick = {
                                txCategoryOverrides = txCategoryOverrides + (picker.localKey to null)
                                inlinePicker = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.ai_import_uncategorized), modifier = Modifier.fillMaxWidth())
                        }
                        matchingCats.forEach { cat ->
                            TextButton(
                                onClick = {
                                    txCategoryOverrides = txCategoryOverrides + (picker.localKey to cat.id)
                                    inlinePicker = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(cat.name, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { inlinePicker = null }) {
                        Text(stringResource(R.string.ai_import_cancel))
                    }
                }
            )
        }
        is InlineTxPickerTarget.BudgetCategory -> {
            val matchingCats = categories.filter { it.kind.equals("expense", ignoreCase = true) }
            AlertDialog(
                onDismissRequest = { inlinePicker = null },
                title = { Text(stringResource(R.string.ai_import_pick_category_title)) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        TextButton(
                            onClick = {
                                budgetCatOverrides = budgetCatOverrides + (picker.catLocalKey to null)
                                inlinePicker = null
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.ai_import_uncategorized), modifier = Modifier.fillMaxWidth())
                        }
                        matchingCats.forEach { cat ->
                            TextButton(
                                onClick = {
                                    budgetCatOverrides = budgetCatOverrides + (picker.catLocalKey to cat.id)
                                    inlinePicker = null
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text(cat.name, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { inlinePicker = null }) {
                        Text(stringResource(R.string.ai_import_cancel))
                    }
                }
            )
        }
        is InlineTxPickerTarget.DebtAccount -> {
            AlertDialog(
                onDismissRequest = { inlinePicker = null },
                title = { Text(stringResource(R.string.ai_import_pick_account_title)) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        activeAccounts.forEach { acc ->
                            TextButton(
                                onClick = {
                                    debtAccountOverrides = debtAccountOverrides + (picker.debtLocalKey to acc.id)
                                    inlinePicker = null
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text(acc.name, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { inlinePicker = null }) {
                        Text(stringResource(R.string.ai_import_cancel))
                    }
                }
            )
        }
        null -> Unit
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(text = stringResource(R.string.ai_import_discard_title)) },
            text = { Text(text = stringResource(R.string.ai_import_discard_msg)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDismiss()
                    }
                ) {
                    Text(text = stringResource(R.string.ai_import_discard_confirm), color = AiHubCoral)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text(text = stringResource(R.string.ai_import_discard_keep))
                }
            }
        )
    }

    if (showSavePresetDialog) {
        AiPromptPresetSaveDialog(
            title = stringResource(R.string.ai_preset_save_dialog_title),
            initialName = "",
            onDismiss = { showSavePresetDialog = false },
            onConfirm = { enteredName ->
                when (val result = presetStore.saveNewPreset(selectedModule, enteredName, customInstructions)) {
                    is PresetSaveResult.Success -> {
                        presets = presetStore.loadPresets(selectedModule)
                        activePresetId = result.preset.id
                        showSavePresetDialog = false
                        presetFeedbackRes = R.string.ai_preset_saved_hint
                        null
                    }
                    PresetSaveResult.BlankName -> R.string.ai_preset_err_blank_name
                    PresetSaveResult.BlankText -> R.string.ai_preset_err_blank_text
                    PresetSaveResult.DuplicateName -> R.string.ai_preset_err_duplicate_name
                    PresetSaveResult.LimitReached -> R.string.ai_preset_err_limit
                    PresetSaveResult.NotFound -> R.string.ai_preset_err_blank_name
                }
            }
        )
    }

    managingPreset?.let { preset ->
        AiPromptPresetManageDialog(
            preset = preset,
            onDismiss = { managingPreset = null },
            onRenameClick = {
                managingPreset = null
                renamingPreset = preset
            },
            onDeleteClick = {
                managingPreset = null
                deletingPreset = preset
            }
        )
    }

    renamingPreset?.let { preset ->
        AiPromptPresetSaveDialog(
            title = stringResource(R.string.ai_preset_rename_title),
            initialName = preset.name,
            onDismiss = { renamingPreset = null },
            onConfirm = { enteredName ->
                when (presetStore.updatePreset(selectedModule, preset.id, name = enteredName)) {
                    is PresetSaveResult.Success -> {
                        presets = presetStore.loadPresets(selectedModule)
                        renamingPreset = null
                        presetFeedbackRes = R.string.ai_preset_updated_hint
                        null
                    }
                    PresetSaveResult.BlankName -> R.string.ai_preset_err_blank_name
                    PresetSaveResult.BlankText -> R.string.ai_preset_err_blank_text
                    PresetSaveResult.DuplicateName -> R.string.ai_preset_err_duplicate_name
                    PresetSaveResult.LimitReached -> R.string.ai_preset_err_limit
                    PresetSaveResult.NotFound -> {
                        renamingPreset = null
                        null
                    }
                }
            }
        )
    }

    deletingPreset?.let { preset ->
        AiPromptPresetDeleteConfirmDialog(
            preset = preset,
            onDismiss = { deletingPreset = null },
            onConfirmDelete = {
                presetStore.deletePreset(selectedModule, preset.id)
                presets = presetStore.loadPresets(selectedModule)
                activePresetId = presetStore.loadActivePresetId(selectedModule)
                deletingPreset = null
            }
        )
    }
}

@Composable
internal fun HubTabBtn(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) AiHubMint else Color.Transparent,
        modifier = modifier.heightIn(min = 44.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                color = if (selected) AiHubMintDark else AiHubMuted
            )
        }
    }
}

@Composable
private fun errorMessageFor(type: AiImportErrorType): String = when (type) {
    AiImportErrorType.EMPTY_INPUT -> stringResource(R.string.ai_import_err_empty)
    AiImportErrorType.PAYLOAD_TOO_LARGE -> stringResource(R.string.ai_import_err_too_large)
    AiImportErrorType.FULL_BACKUP_DETECTED -> stringResource(R.string.ai_import_err_full_backup)
    AiImportErrorType.INVALID_JSON -> stringResource(R.string.ai_import_err_invalid_json)
    AiImportErrorType.NO_VALID_ITEMS -> stringResource(R.string.ai_import_err_no_valid_all)
    AiImportErrorType.FILE_READ_ERROR -> stringResource(R.string.ai_import_err_file_read)
}

private const val KEY_PROMPT_MODE = "prompt_mode"
private fun customInstrPrefKey(module: AiImportModule): String = "custom_instr_${module.name}"

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
}
