package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.UploadFile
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AccountEntity
import com.example.data.CategoryEntity
import com.example.data.TransactionEntity
import com.example.domain.FinanceEngine
import com.example.domain.FormatUtils
import com.example.domain.aiimport.ApiKeyReadResult
import com.example.domain.aiimport.GeminiAiConfigStore
import com.example.domain.aiimport.GeminiApiClient
import com.example.domain.aiimport.GeminiApiError
import com.example.domain.aiimport.GeminiGenerateResult
import com.example.domain.statement.MerchantRule
import com.example.domain.statement.MerchantRuleMode
import com.example.domain.statement.MerchantRulesStore
import com.example.domain.statement.PdfBoxAndroidTextExtractor
import com.example.domain.statement.PdfExtractResult
import com.example.domain.statement.PdfPageRenderResult
import com.example.domain.statement.StatementAiClassifier
import com.example.domain.statement.StatementAiClassifyResult
import com.example.domain.statement.StatementDraftRow
import com.example.domain.statement.StatementDuplicateMatcher
import com.example.domain.statement.StatementImportParser
import com.example.domain.statement.StatementMetadata
import com.example.domain.statement.StatementNarrationCleaner
import com.example.domain.statement.StatementRowKind
import com.example.domain.statement.StatementSourceType
import com.example.domain.statement.StatementTriageBucket
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private sealed interface StatementPickerTarget {
    data object PrimaryAccount : StatementPickerTarget
    data object PairedAccount : StatementPickerTarget
    data class RowCategory(val rowId: String, val txType: String) : StatementPickerTarget
    data class RowDestAccount(val rowId: String, val sourceAccountId: Int) : StatementPickerTarget
    data class GroupCategory(val merchantKey: String, val txType: String) : StatementPickerTarget
}

private data class PendingPdfPasswordRequest(
    val uri: Uri,
    val fileName: String,
    val isPaired: Boolean,
    val sourceType: StatementSourceType,
    val accountId: Int,
    val isInvalidAttempt: Boolean
)

private data class PendingScannedPdfRequest(
    val uri: Uri,
    val fileName: String,
    val isPaired: Boolean,
    val sourceType: StatementSourceType,
    val accountId: Int,
    val pageCount: Int
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatementImportSheet(
    open: Boolean,
    activeAccounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    existingTransactions: List<TransactionEntity>,
    onDismiss: () -> Unit,
    onOpenAiSettings: () -> Unit = {},
    onImportStatement: (List<StatementDraftRow>, Pair<String, String>?) -> Unit
) {
    if (!open) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val rulesStore = remember(context) { MerchantRulesStore(context) }
    val pdfExtractor = remember(context) { PdfBoxAndroidTextExtractor(context) }
    val geminiConfigStore = remember(context) { GeminiAiConfigStore(context) }

    val cardAccounts = remember(activeAccounts) {
        activeAccounts.filter { it.type.equals("card", ignoreCase = true) }
    }
    val bankAccounts = remember(activeAccounts) {
        activeAccounts.filterNot { it.type.equals("card", ignoreCase = true) }
    }
    val accountsById = remember(activeAccounts) { activeAccounts.associateBy { it.id } }
    val categoriesById = remember(categories) { categories.associateBy { it.id } }

    var sourceType by remember { mutableStateOf(StatementSourceType.BANK) }
    var primaryAccountId by remember(activeAccounts) {
        mutableStateOf(bankAccounts.firstOrNull()?.id ?: activeAccounts.firstOrNull()?.id)
    }
    var pairedAccountId by remember(activeAccounts) {
        mutableStateOf(cardAccounts.firstOrNull()?.id ?: activeAccounts.firstOrNull { it.id != primaryAccountId }?.id)
    }

    var primaryFileName by remember { mutableStateOf<String?>(null) }
    var pairedFileName by remember { mutableStateOf<String?>(null) }
    var primaryRows by remember { mutableStateOf<List<StatementDraftRow>>(emptyList()) }
    var pairedRows by remember { mutableStateOf<List<StatementDraftRow>>(emptyList()) }
    var mergedRows by remember { mutableStateOf<List<StatementDraftRow>>(emptyList()) }
    var primarySkipped by remember { mutableIntStateOf(0) }
    var pairedSkipped by remember { mutableIntStateOf(0) }
    var primaryMeta by remember { mutableStateOf<StatementMetadata?>(null) }
    var pairedMeta by remember { mutableStateOf<StatementMetadata?>(null) }
    var truncationWarning by remember { mutableStateOf<String?>(null) }
    var addDueReminder by remember { mutableStateOf(false) }

    var showPasteBox by remember { mutableStateOf(false) }
    var pastedText by remember { mutableStateOf("") }
    var isReadingFile by remember { mutableStateOf(false) }
    var fileErrorMessage by remember { mutableStateOf<String?>(null) }

    // Remember rule maps (keyed by merchantKey)
    var rememberRuleKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var alwaysAskKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var savedAlwaysAskKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Active review bucket tab: 0 = Ready, 1 = AI Suggested, 2 = Needs Review
    var activeBucketTab by remember { mutableIntStateOf(2) }

    // AI classification state
    var geminiModelId by remember(open) { mutableStateOf(geminiConfigStore.getSelectedModelId()) }
    var isClassifying by remember { mutableStateOf(false) }
    var classifyProgressText by remember { mutableStateOf<String?>(null) }
    var classifyStatusMessage by remember { mutableStateOf<String?>(null) }
    var classifyErrorIsSwitchable by remember { mutableStateOf(false) }
    var classifyErrorIsFailure by remember { mutableStateOf(false) }
    var activeClassifyJob by remember { mutableStateOf<Job?>(null) }

    // Modals
    var passwordRequest by remember { mutableStateOf<PendingPdfPasswordRequest?>(null) }
    var scannedRequest by remember { mutableStateOf<PendingScannedPdfRequest?>(null) }
    var isScanningPages by remember { mutableStateOf(false) }
    var scannedErrorMsg by remember { mutableStateOf<String?>(null) }
    var showOfflineDialog by remember { mutableStateOf(false) }
    var offlineCopied by remember { mutableStateOf(false) }
    var offlineErrorMsg by remember { mutableStateOf<String?>(null) }
    var showSwitchModelDialog by remember { mutableStateOf(false) }
    var pickerTarget by remember { mutableStateOf<StatementPickerTarget?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var pickingPairedSlot by remember { mutableStateOf(false) }

    LaunchedEffect(offlineCopied) {
        if (offlineCopied) {
            delay(1600)
            offlineCopied = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeClassifyJob?.cancel()
            activeClassifyJob = null
        }
    }

    val rebuildMerged: (List<StatementDraftRow>, List<StatementDraftRow>) -> Unit = { pRows, pairRows ->
        val combined = pRows + pairRows
        mergedRows = StatementDuplicateMatcher.matchDuplicatesAndPairs(
            candidates = combined.map {
                it.copy(
                    crossStatementPairRowId = null,
                    isDuplicateSuspect = false,
                    duplicateReason = null
                )
            },
            existingTransactions = existingTransactions
        )
    }

    val applyParsedResult: (Boolean, String, com.example.domain.statement.StatementParseResult) -> Unit =
        { isPaired, fileName, res ->
            if (isPaired) {
                pairedFileName = fileName
                pairedRows = res.rows
                pairedSkipped = res.skippedLineCount
                pairedMeta = res.metadata
                rebuildMerged(primaryRows, res.rows)
            } else {
                primaryFileName = fileName
                primaryRows = res.rows
                primarySkipped = res.skippedLineCount
                primaryMeta = res.metadata
                rebuildMerged(res.rows, pairedRows)
            }
            if (res.rows.isEmpty()) {
                fileErrorMessage = context.getString(R.string.statement_err_no_rows)
            } else {
                fileErrorMessage = null
                val readyCount = mergedRows.count {
                    it.inferredKind != StatementRowKind.NON_TRANSACTION_SUMMARY &&
                        it.triageBucket == StatementTriageBucket.READY_RULE
                }
                activeBucketTab = if (readyCount > 0 && mergedRows.none { it.triageBucket == StatementTriageBucket.AI_SUGGESTED }) 2 else activeBucketTab
            }
            val parserWarn = res.warnings.firstOrNull()?.takeIf { it.isNotBlank() }
            if (parserWarn != null && res.rows.isNotEmpty()) {
                truncationWarning = listOfNotNull(truncationWarning, parserWarn).distinct().joinToString(" • ")
            }
        }

    val processTextStatement: (String, String, Boolean, StatementSourceType, Int) -> Unit =
        { text, fileName, isPaired, sType, accId ->
            val rules = rulesStore.loadRules()
            val lowerName = fileName.lowercase()
            val looksCsv = lowerName.endsWith(".csv") || (text.lineSequence().take(5).any { it.count { ch -> ch == ',' } >= 3 })
            val parsed = if (looksCsv) {
                StatementImportParser.parseCsv(
                    csvText = text,
                    sourceType = sType,
                    sourceAccountId = accId,
                    rules = rules,
                    rulesStore = rulesStore,
                    activeAccounts = activeAccounts,
                    existingTransactions = existingTransactions
                )
            } else {
                StatementImportParser.parseStatementTextLines(
                    rawText = text,
                    sourceType = sType,
                    sourceAccountId = accId,
                    rules = rules,
                    rulesStore = rulesStore,
                    activeAccounts = activeAccounts,
                    existingTransactions = existingTransactions
                )
            }
            applyParsedResult(isPaired, fileName, parsed)
        }

    val extractPdfWithOptionalPassword: (Uri, String, Boolean, StatementSourceType, Int, String?) -> Unit =
        { uri, fileName, isPaired, sType, accId, password ->
            isReadingFile = true
            fileErrorMessage = null
            truncationWarning = null
            scope.launch {
                val res = pdfExtractor.extractText(uri, password)
                isReadingFile = false
                when (res) {
                    is PdfExtractResult.Success -> {
                        if (res.truncated) {
                            truncationWarning = context.getString(
                                R.string.statement_pdf_truncated_warn,
                                PdfBoxAndroidTextExtractor.MAX_PAGES
                            )
                        }
                        processTextStatement(res.text, fileName, isPaired, sType, accId)
                    }
                    PdfExtractResult.PasswordRequired -> {
                        passwordRequest = PendingPdfPasswordRequest(
                            uri = uri,
                            fileName = fileName,
                            isPaired = isPaired,
                            sourceType = sType,
                            accountId = accId,
                            isInvalidAttempt = false
                        )
                    }
                    PdfExtractResult.InvalidPassword -> {
                        passwordRequest = PendingPdfPasswordRequest(
                            uri = uri,
                            fileName = fileName,
                            isPaired = isPaired,
                            sourceType = sType,
                            accountId = accId,
                            isInvalidAttempt = true
                        )
                    }
                    is PdfExtractResult.ScannedOrEmpty -> {
                        scannedErrorMsg = null
                        scannedRequest = PendingScannedPdfRequest(
                            uri = uri,
                            fileName = fileName,
                            isPaired = isPaired,
                            sourceType = sType,
                            accountId = accId,
                            pageCount = res.pageCount
                        )
                    }
                    is PdfExtractResult.Error -> {
                        fileErrorMessage = res.message
                    }
                }
            }
        }

    val handlePickedUri: (Uri, Boolean) -> Unit = { uri, isPaired ->
        val sType = if (isPaired) {
            if (sourceType == StatementSourceType.BANK) StatementSourceType.CREDIT_CARD else StatementSourceType.BANK
        } else {
            sourceType
        }
        val accId = (if (isPaired) pairedAccountId else primaryAccountId) ?: activeAccounts.firstOrNull()?.id
        if (accId != null) {
            val fileName = resolveStatementDisplayName(context, uri) ?: "statement.pdf"
            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            val isPdf = mime.contains("pdf") || fileName.lowercase().endsWith(".pdf")
            if (isPdf) {
                extractPdfWithOptionalPassword(uri, fileName, isPaired, sType, accId, null)
            } else {
                isReadingFile = true
                fileErrorMessage = null
                scope.launch {
                    val readRes = withContext(Dispatchers.IO) {
                        runCatching {
                            val maxBytes = 4 * 1024 * 1024
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                val out = ByteArrayOutputStream()
                                val buf = ByteArray(8192)
                                var total = 0
                                while (total < maxBytes) {
                                    val n = input.read(buf, 0, minOf(buf.size, maxBytes - total))
                                    if (n <= 0) break
                                    out.write(buf, 0, n)
                                    total += n
                                }
                                out.toString(Charsets.UTF_8.name())
                            } ?: error("Empty stream")
                        }
                    }
                    isReadingFile = false
                    readRes.onSuccess { text ->
                        processTextStatement(text, fileName, isPaired, sType, accId)
                    }.onFailure {
                        fileErrorMessage = context.getString(R.string.statement_err_read_file)
                    }
                }
            }
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            handlePickedUri(uri, pickingPairedSlot)
        }
    }

    // Derived counts & buckets (excluding summary lines)
    val activeRows = remember(mergedRows) {
        mergedRows.filter { it.inferredKind != StatementRowKind.NON_TRANSACTION_SUMMARY }
    }
    val readyRows = remember(activeRows) {
        activeRows.filter { it.triageBucket == StatementTriageBucket.READY_RULE }
    }
    val aiRows = remember(activeRows) {
        activeRows.filter { it.triageBucket == StatementTriageBucket.AI_SUGGESTED }
    }
    val reviewRows = remember(activeRows) {
        activeRows.filter { it.triageBucket == StatementTriageBucket.NEEDS_REVIEW }
    }
    val unknownGroups = remember(activeRows) {
        StatementNarrationCleaner.groupUnmatchedMerchants(activeRows)
    }
    val aiGroups = remember(aiRows) {
        aiRows.groupBy { it.merchantKey }
            .map { (key, rows) ->
                val sample = rows.first()
                StatementMerchantBucketGroup(
                    merchantKey = key,
                    displayName = sample.displayMerchant,
                    txType = sample.txType,
                    categoryId = sample.categoryId,
                    count = rows.size,
                    totalAmountPaise = rows.sumOf { it.amountPaise },
                    selectedCount = rows.count { it.selected },
                    rowIds = rows.map { it.rowId }
                )
            }
            .sortedByDescending { it.totalAmountPaise }
    }
    val dupOrPairedCount = remember(activeRows) {
        activeRows.count { it.isDuplicateSuspect || it.crossStatementPairRowId != null }
    }
    val effectiveDueMeta = remember(primaryMeta, pairedMeta) {
        listOfNotNull(primaryMeta, pairedMeta).firstOrNull {
            it.sourceType == StatementSourceType.CREDIT_CARD && !it.dueDate.isNullOrBlank()
        }
    }
    val selectedRows = remember(activeRows) { activeRows.filter { it.selected } }
    val hasInvalidTransfer = remember(selectedRows) {
        selectedRows.any { it.txType == "transfer" && (it.toAccountId == null || it.toAccountId == it.sourceAccountId) }
    }
    val canImport = selectedRows.isNotEmpty() && !hasInvalidTransfer && !isClassifying && !isReadingFile

    val offlinePromptText = remember(unknownGroups, categories, activeAccounts) {
        if (unknownGroups.isEmpty()) ""
        else StatementAiClassifier.buildClassificationPrompt(unknownGroups, categories, activeAccounts)
    }

    val runAiClassify: () -> Unit = {
        if (!isClassifying && unknownGroups.isNotEmpty()) {
            val keyRes = geminiConfigStore.readApiKeyResult()
            val curModel = geminiConfigStore.getSelectedModelId()
            val fallbackModel = geminiConfigStore.getCachedModels()
                .firstOrNull { it.id != curModel }?.id
            geminiModelId = curModel
            classifyErrorIsSwitchable = false
            classifyErrorIsFailure = false
            classifyStatusMessage = null

            when {
                keyRes is ApiKeyReadResult.Invalidated || keyRes is ApiKeyReadResult.Missing || curModel.isBlank() -> {
                    classifyErrorIsFailure = true
                    classifyStatusMessage = context.getString(R.string.statement_ai_setup_hint)
                }
                keyRes is ApiKeyReadResult.Success -> {
                    isClassifying = true
                    activeClassifyJob = scope.launch {
                        try {
                            val res = StatementAiClassifier.classifyMerchantsInBatches(
                                apiKey = keyRes.apiKey,
                                modelId = curModel,
                                fallbackModelId = fallbackModel,
                                groups = unknownGroups,
                                categories = categories,
                                activeAccounts = activeAccounts,
                                onProgress = { from, to, total ->
                                    classifyProgressText = context.getString(
                                        R.string.statement_classify_progress,
                                        from, to, total
                                    )
                                }
                            )
                            when (res) {
                                is StatementAiClassifyResult.Success -> {
                                    val (updatedRows, autoKeys) = StatementAiClassifier.applyAiClassifications(
                                        rows = mergedRows,
                                        classifications = res.classifications
                                    )
                                    mergedRows = updatedRows
                                    rememberRuleKeys = rememberRuleKeys + autoKeys
                                    if (autoKeys.isNotEmpty()) {
                                        activeBucketTab = 1
                                    }
                                    if (res.partialFailure != null) {
                                        classifyErrorIsFailure = true
                                        val code = (res.partialFailure as? GeminiApiError.HttpError)?.code
                                        classifyErrorIsSwitchable = res.partialFailure is GeminiApiError.RateLimited ||
                                            code == 503 || code == 404
                                        classifyStatusMessage = context.getString(
                                            R.string.statement_ai_partial_msg,
                                            res.classifications.size
                                        )
                                    } else {
                                        classifyStatusMessage = context.getString(
                                            R.string.statement_ai_done_msg,
                                            res.classifications.size
                                        )
                                    }
                                }
                                is StatementAiClassifyResult.Failure -> {
                                    classifyErrorIsFailure = true
                                    val code = (res.error as? GeminiApiError.HttpError)?.code
                                    classifyErrorIsSwitchable = res.error is GeminiApiError.RateLimited ||
                                        code == 503 || code == 404
                                    classifyStatusMessage = formatGeminiError(context, res.error)
                                }
                            }
                        } catch (_: CancellationException) {
                            // Cancelled cleanly
                        } finally {
                            isClassifying = false
                            classifyProgressText = null
                            activeClassifyJob = null
                        }
                    }
                }
            }
        }
    }

    val hasUnsavedWork = mergedRows.isNotEmpty() || pastedText.isNotBlank() || isClassifying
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
            passwordRequest == null &&
            scannedRequest == null &&
            !showOfflineDialog &&
            !showSwitchModelDialog &&
            pickerTarget == null
    ) { attemptDismiss() }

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
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .testTag("statement_import_sheet")
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 6.dp, top = 14.dp, bottom = 8.dp),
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
                    Icon(Icons.Rounded.ReceiptLong, null, tint = AiHubMint, modifier = Modifier.size(19.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.statement_sheet_title),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = AiHubText
                    )
                    Text(
                        text = stringResource(R.string.statement_sheet_sub),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.5.sp,
                        color = AiHubMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = attemptDismiss, modifier = Modifier.testTag("statement_close_btn")) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.ai_import_close_cd), tint = AiHubMuted)
                }
            }

            HorizontalDivider(color = AiHubBorder)

            // Scrollable body
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // ==================== STEP A: SOURCE SETUP ====================
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(AiHubCard)
                        .border(1.dp, AiHubBorder, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Segmented Toggle: Bank Account | Credit Card
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(AiHubBg)
                            .border(1.dp, AiHubBorder, RoundedCornerShape(10.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        HubTabBtn(
                            label = stringResource(R.string.statement_source_bank),
                            selected = sourceType == StatementSourceType.BANK,
                            onClick = {
                                sourceType = StatementSourceType.BANK
                                primaryAccountId = bankAccounts.firstOrNull()?.id ?: activeAccounts.firstOrNull()?.id
                                pairedAccountId = cardAccounts.firstOrNull()?.id
                                    ?: activeAccounts.firstOrNull { it.id != primaryAccountId }?.id
                            },
                            modifier = Modifier.weight(1f).testTag("statement_source_bank_btn")
                        )
                        HubTabBtn(
                            label = stringResource(R.string.statement_source_card),
                            selected = sourceType == StatementSourceType.CREDIT_CARD,
                            onClick = {
                                sourceType = StatementSourceType.CREDIT_CARD
                                primaryAccountId = cardAccounts.firstOrNull()?.id ?: activeAccounts.firstOrNull()?.id
                                pairedAccountId = bankAccounts.firstOrNull()?.id
                                    ?: activeAccounts.firstOrNull { it.id != primaryAccountId }?.id
                            },
                            modifier = Modifier.weight(1f).testTag("statement_source_card_btn")
                        )
                    }

                    if (sourceType == StatementSourceType.CREDIT_CARD && cardAccounts.isEmpty()) {
                        Text(
                            text = stringResource(R.string.statement_no_card_hint),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.5.sp,
                            color = AiHubAmber
                        )
                    }

                    // Source account picker
                    val selectedAccName = primaryAccountId?.let { accountsById[it]?.name }
                        ?: stringResource(R.string.statement_account_placeholder)
                    Surface(
                        onClick = { pickerTarget = StatementPickerTarget.PrimaryAccount },
                        shape = RoundedCornerShape(10.dp),
                        color = AiHubCardElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .border(1.dp, AiHubBorder, RoundedCornerShape(10.dp))
                            .testTag("statement_account_picker")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (sourceType == StatementSourceType.CREDIT_CARD) Icons.Rounded.CreditCard else Icons.Rounded.AccountBalance,
                                contentDescription = null,
                                tint = AiHubMint,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.statement_account_label),
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 10.5.sp,
                                    color = AiHubMuted
                                )
                                Text(
                                    text = selectedAccName,
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = AiHubText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Primary File Picker + Paste toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = {
                                pickingPairedSlot = false
                                documentPickerLauncher.launch(
                                    arrayOf("application/pdf", "text/csv", "text/comma-separated-values", "text/plain")
                                )
                            },
                            shape = RoundedCornerShape(11.dp),
                            color = AiHubMint,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("statement_pick_file_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.UploadFile, null, tint = AiHubMintDark, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(
                                        if (primaryFileName == null) R.string.statement_pick_file_btn else R.string.statement_change_file_btn
                                    ),
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = AiHubMintDark,
                                    maxLines = 1
                                )
                            }
                        }
                        StatementInlineActionChip(
                            label = stringResource(R.string.statement_paste_toggle),
                            accent = AiHubMint,
                            filled = showPasteBox,
                            onClick = { showPasteBox = !showPasteBox },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }

                    if (!primaryFileName.isNullOrBlank()) {
                        Text(
                            text = stringResource(R.string.statement_file_loaded, primaryFileName.orEmpty()),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.5.sp,
                            color = AiHubMint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    AnimatedVisibility(visible = showPasteBox) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = pastedText,
                                onValueChange = { pastedText = it },
                                placeholder = { Text(stringResource(R.string.statement_paste_hint), fontSize = 12.sp) },
                                minLines = 3,
                                maxLines = 7,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AiHubMint,
                                    unfocusedBorderColor = AiHubBorder,
                                    focusedTextColor = AiHubText,
                                    unfocusedTextColor = AiHubText,
                                    cursorColor = AiHubMint
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Surface(
                                onClick = {
                                    val accId = primaryAccountId ?: activeAccounts.firstOrNull()?.id ?: return@Surface
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    processTextStatement(pastedText, "pasted_statement.txt", false, sourceType, accId)
                                },
                                enabled = pastedText.isNotBlank() && primaryAccountId != null,
                                shape = RoundedCornerShape(10.dp),
                                color = if (pastedText.isNotBlank()) AiHubMint.copy(alpha = 0.2f) else AiHubCardElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .border(1.dp, AiHubMint.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = stringResource(R.string.statement_parse_text_btn),
                                        fontFamily = SoraFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = if (pastedText.isNotBlank()) AiHubMint else AiHubMuted
                                    )
                                }
                            }
                        }
                    }

                    // Optional Paired Statement Slot (Bank + Card together)
                    Surface(
                        onClick = {
                            if (pairedFileName == null) {
                                pickingPairedSlot = true
                                documentPickerLauncher.launch(
                                    arrayOf("application/pdf", "text/csv", "text/comma-separated-values", "text/plain")
                                )
                            } else {
                                pickerTarget = StatementPickerTarget.PairedAccount
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = AiHubCardElevated.copy(alpha = 0.7f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .border(
                                1.dp,
                                if (pairedFileName != null) AiHubCyan.copy(alpha = 0.5f) else AiHubBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .testTag("statement_paired_slot")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Link, null, tint = AiHubCyan, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (pairedFileName == null) {
                                        stringResource(R.string.statement_paired_slot_title)
                                    } else {
                                        stringResource(
                                            R.string.statement_paired_loaded,
                                            pairedFileName.orEmpty(),
                                            pairedRows.size
                                        )
                                    },
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = if (pairedFileName != null) AiHubCyan else AiHubText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.statement_paired_slot_sub),
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 10.5.sp,
                                    color = AiHubMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (pairedFileName != null) {
                                TextButton(
                                    onClick = {
                                        pairedFileName = null
                                        pairedRows = emptyList()
                                        pairedSkipped = 0
                                        pairedMeta = null
                                        rebuildMerged(primaryRows, emptyList())
                                    }
                                ) {
                                    Text(
                                        text = stringResource(R.string.statement_clear_paired),
                                        fontSize = 11.5.sp,
                                        color = AiHubCoral
                                    )
                                }
                            }
                        }
                    }

                    if (isReadingFile) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(color = AiHubMint, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            Text(
                                text = stringResource(R.string.statement_reading_pdf),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 12.sp,
                                color = AiHubMint
                            )
                        }
                    }
                    if (!truncationWarning.isNullOrBlank()) {
                        Text(
                            text = truncationWarning.orEmpty(),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.5.sp,
                            color = AiHubAmber
                        )
                    }
                    if (!fileErrorMessage.isNullOrBlank()) {
                        Text(
                            text = fileErrorMessage.orEmpty(),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.5.sp,
                            color = AiHubCoral
                        )
                    }
                }

                // ==================== STEP B: SUMMARY STRIP & AI ACTION ====================
                if (activeRows.isNotEmpty()) {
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
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SummaryStatPill(stringResource(R.string.statement_summary_parsed), activeRows.size.toString(), AiHubText, Modifier.weight(1f))
                            SummaryStatPill(stringResource(R.string.statement_summary_skipped), (primarySkipped + pairedSkipped).toString(), AiHubMuted, Modifier.weight(1f))
                            SummaryStatPill(stringResource(R.string.statement_summary_ready), readyRows.size.toString(), AiHubMint, Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SummaryStatPill(stringResource(R.string.statement_summary_unknown), "${unknownGroups.size}", AiHubAmber, Modifier.weight(1f))
                            SummaryStatPill(stringResource(R.string.statement_summary_review), reviewRows.size.toString(), AiHubCoral, Modifier.weight(1f))
                            SummaryStatPill(stringResource(R.string.statement_summary_dups), dupOrPairedCount.toString(), AiHubCyan, Modifier.weight(1f))
                        }

                        // Opt-in Credit Card Bill Due Reminder chip
                        effectiveDueMeta?.dueDate?.let { dueYmd ->
                            val chipLabel = effectiveDueMeta.totalDuePaise?.takeIf { it > 0L }?.let { dueAmt ->
                                stringResource(
                                    R.string.statement_due_reminder_chip,
                                    dueYmd,
                                    FormatUtils.money(FinanceEngine.fromPaise(dueAmt))
                                )
                            } ?: stringResource(R.string.statement_due_reminder_date_only, dueYmd)
                            Surface(
                                onClick = { addDueReminder = !addDueReminder },
                                shape = RoundedCornerShape(10.dp),
                                color = if (addDueReminder) AiHubMint.copy(alpha = 0.2f) else AiHubCardElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .border(1.dp, if (addDueReminder) AiHubMint else AiHubBorder, RoundedCornerShape(10.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (addDueReminder) Icons.Rounded.Check else Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = if (addDueReminder) AiHubMint else AiHubAmber,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = chipLabel,
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = if (addDueReminder) AiHubMint else AiHubText
                                    )
                                }
                            }
                        }

                        // AI Classify Action + Cancel + Offline Prompt + Switch Model
                        if (unknownGroups.isNotEmpty() || isClassifying) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    onClick = { if (!isClassifying) runAiClassify() },
                                    shape = RoundedCornerShape(11.dp),
                                    color = if (isClassifying) AiHubCardElevated else AiHubMint.copy(alpha = 0.22f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .border(1.dp, AiHubMint.copy(alpha = 0.6f), RoundedCornerShape(11.dp))
                                        .testTag("statement_classify_ai_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isClassifying) {
                                            CircularProgressIndicator(
                                                color = AiHubMint,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = classifyProgressText ?: stringResource(R.string.statement_classify_btn, unknownGroups.size),
                                                fontFamily = SoraFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 11.5.sp,
                                                color = AiHubMint,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        } else {
                                            Icon(Icons.Rounded.AutoAwesome, null, tint = AiHubMint, modifier = Modifier.size(17.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = stringResource(R.string.statement_classify_btn, unknownGroups.size),
                                                fontFamily = SoraFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = AiHubMint,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                if (isClassifying) {
                                    StatementInlineActionChip(
                                        label = stringResource(R.string.statement_cancel_btn),
                                        accent = AiHubCoral,
                                        filled = true,
                                        onClick = {
                                            activeClassifyJob?.cancel()
                                            activeClassifyJob = null
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = {
                                        offlineErrorMsg = null
                                        showOfflineDialog = true
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(
                                        text = stringResource(R.string.statement_offline_prompt_link),
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = AiHubCyan
                                    )
                                }
                                if (classifyErrorIsSwitchable) {
                                    TextButton(
                                        onClick = { showSwitchModelDialog = true },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text(
                                            text = stringResource(R.string.statement_switch_model_btn),
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = AiHubAmber
                                        )
                                    }
                                }
                            }
                        }

                        if (!classifyStatusMessage.isNullOrBlank()) {
                            Text(
                                text = classifyStatusMessage.orEmpty(),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.5.sp,
                                color = if (classifyErrorIsFailure) AiHubCoral else AiHubMint
                            )
                        }
                    }

                    // ==================== STEP C: 3-BUCKET REVIEW TABS ====================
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
                            label = stringResource(R.string.statement_tab_ready, readyRows.size),
                            selected = activeBucketTab == 0,
                            onClick = { activeBucketTab = 0 },
                            modifier = Modifier.weight(1f).testTag("statement_tab_ready")
                        )
                        HubTabBtn(
                            label = stringResource(R.string.statement_tab_ai, aiGroups.size),
                            selected = activeBucketTab == 1,
                            onClick = { activeBucketTab = 1 },
                            modifier = Modifier.weight(1f).testTag("statement_tab_ai")
                        )
                        HubTabBtn(
                            label = stringResource(R.string.statement_tab_review, reviewRows.size),
                            selected = activeBucketTab == 2,
                            onClick = { activeBucketTab = 2 },
                            modifier = Modifier.weight(1f).testTag("statement_tab_review")
                        )
                    }

                    when (activeBucketTab) {
                        0 -> {
                            if (readyRows.isEmpty()) {
                                EmptyBucketHint()
                            } else {
                                BucketSelectAllBar(
                                    onSelectAll = {
                                        val ids = readyRows.map { it.rowId }.toSet()
                                        mergedRows = mergedRows.map { if (it.rowId in ids) it.copy(selected = true) else it }
                                    },
                                    onSelectNone = {
                                        val ids = readyRows.map { it.rowId }.toSet()
                                        mergedRows = mergedRows.map { if (it.rowId in ids) it.copy(selected = false) else it }
                                    }
                                )
                                readyRows.forEach { row ->
                                    StatementRowReviewCard(
                                        row = row,
                                        categoriesById = categoriesById,
                                        accountsById = accountsById,
                                        showRememberToggle = false,
                                        rememberRule = false,
                                        alwaysAskMode = false,
                                        onToggleSelect = {
                                            mergedRows = mergedRows.map {
                                                if (it.rowId == row.rowId) it.copy(selected = !it.selected) else it
                                            }
                                        },
                                        onChangeType = { newType ->
                                            mergedRows = mergedRows.map {
                                                if (it.rowId == row.rowId) {
                                                    it.copy(
                                                        txType = newType,
                                                        categoryId = if (newType == "transfer") null else it.categoryId,
                                                        toAccountId = if (newType == "transfer") it.toAccountId else null
                                                    )
                                                } else it
                                            }
                                        },
                                        onPickCategory = { pickerTarget = StatementPickerTarget.RowCategory(row.rowId, row.txType) },
                                        onPickDestAccount = { pickerTarget = StatementPickerTarget.RowDestAccount(row.rowId, row.sourceAccountId) }
                                    )
                                }
                            }
                        }

                        1 -> {
                            if (aiGroups.isEmpty()) {
                                EmptyBucketHint()
                            } else {
                                aiGroups.forEach { group ->
                                    val isRemember = group.merchantKey in rememberRuleKeys
                                    val isAlwaysAsk = group.merchantKey in alwaysAskKeys
                                    StatementMerchantGroupCard(
                                        group = group,
                                        categoriesById = categoriesById,
                                        rememberRule = isRemember,
                                        alwaysAskMode = isAlwaysAsk,
                                        onToggleSelectAll = {
                                            val allSel = group.selectedCount == group.count
                                            val targetIds = group.rowIds.toSet()
                                            mergedRows = mergedRows.map {
                                                if (it.rowId in targetIds) it.copy(selected = !allSel) else it
                                            }
                                        },
                                        onToggleRemember = { checked ->
                                            rememberRuleKeys = if (checked) rememberRuleKeys + group.merchantKey
                                            else rememberRuleKeys - group.merchantKey
                                        },
                                        onToggleAlwaysAsk = { checked ->
                                            alwaysAskKeys = if (checked) alwaysAskKeys + group.merchantKey
                                            else alwaysAskKeys - group.merchantKey
                                        },
                                        onChangeType = { newType ->
                                            val targetIds = group.rowIds.toSet()
                                            mergedRows = mergedRows.map {
                                                if (it.rowId in targetIds) {
                                                    it.copy(
                                                        txType = newType,
                                                        categoryId = if (newType == "transfer") null else it.categoryId
                                                    )
                                                } else it
                                            }
                                        },
                                        onPickCategory = {
                                            pickerTarget = StatementPickerTarget.GroupCategory(group.merchantKey, group.txType)
                                        }
                                    )
                                }
                            }
                        }

                        else -> {
                            if (reviewRows.isEmpty()) {
                                EmptyBucketHint()
                            } else {
                                reviewRows.forEach { row ->
                                    val isRemember = row.merchantKey in rememberRuleKeys
                                    val isAlwaysAsk = row.merchantKey in alwaysAskKeys
                                    StatementRowReviewCard(
                                        row = row,
                                        categoriesById = categoriesById,
                                        accountsById = accountsById,
                                        showRememberToggle = row.inferredKind != StatementRowKind.EMI_REVIEW && !row.isDuplicateSuspect,
                                        rememberRule = isRemember,
                                        alwaysAskMode = isAlwaysAsk,
                                        onToggleSelect = {
                                            mergedRows = mergedRows.map {
                                                if (it.rowId == row.rowId) it.copy(selected = !it.selected) else it
                                            }
                                        },
                                        onChangeType = { newType ->
                                            mergedRows = mergedRows.map {
                                                if (it.rowId == row.rowId) {
                                                    it.copy(
                                                        txType = newType,
                                                        categoryId = if (newType == "transfer") null else it.categoryId,
                                                        toAccountId = if (newType == "transfer") it.toAccountId else null
                                                    )
                                                } else it
                                            }
                                        },
                                        onPickCategory = { pickerTarget = StatementPickerTarget.RowCategory(row.rowId, row.txType) },
                                        onPickDestAccount = { pickerTarget = StatementPickerTarget.RowDestAccount(row.rowId, row.sourceAccountId) },
                                        onToggleRemember = { checked ->
                                            rememberRuleKeys = if (checked) rememberRuleKeys + row.merchantKey
                                            else rememberRuleKeys - row.merchantKey
                                        },
                                        onToggleAlwaysAsk = { checked ->
                                            alwaysAskKeys = if (checked) alwaysAskKeys + row.merchantKey
                                            else alwaysAskKeys - row.merchantKey
                                        },
                                        savedAsAlwaysAsk = row.merchantKey in savedAlwaysAskKeys,
                                        onQuickSaveAlwaysAsk = {
                                            if (row.merchantKey.isNotBlank()) {
                                                rulesStore.upsertRule(
                                                    MerchantRule(
                                                        pattern = row.merchantKey,
                                                        displayName = row.displayMerchant,
                                                        mode = MerchantRuleMode.ALWAYS_ASK,
                                                        txType = row.txType,
                                                        feeKind = row.feeKind,
                                                        markRefund = row.inferredKind == StatementRowKind.REFUND
                                                    )
                                                )
                                                savedAlwaysAskKeys = savedAlwaysAskKeys + row.merchantKey
                                                alwaysAskKeys = alwaysAskKeys + row.merchantKey
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ==================== STICKY FOOTER ====================
            HorizontalDivider(color = AiHubBorder)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AiHubCard)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (hasInvalidTransfer) {
                    Text(
                        text = stringResource(R.string.statement_err_transfer_dest),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.5.sp,
                        color = AiHubCoral
                    )
                }
                Surface(
                    onClick = {
                        if (!canImport) return@Surface
                        // 1. Persist all checked Remember rule entries into MerchantRulesStore
                        val rowsByMerchant = activeRows
                            .filter { it.merchantKey in rememberRuleKeys && it.merchantKey.isNotBlank() }
                            .groupBy { it.merchantKey }
                        rowsByMerchant.forEach { (key, gRows) ->
                            val rep = gRows.first()
                            val mode = if (key in alwaysAskKeys) MerchantRuleMode.ALWAYS_ASK else MerchantRuleMode.AUTO
                            rulesStore.upsertRule(
                                MerchantRule(
                                    pattern = key,
                                    displayName = rep.displayMerchant,
                                    mode = mode,
                                    txType = rep.txType,
                                    categoryId = if (rep.txType == "transfer") null else rep.categoryId,
                                    toAccountId = if (rep.txType == "transfer") rep.toAccountId else null,
                                    feeKind = rep.feeKind,
                                    markRefund = rep.inferredKind == StatementRowKind.REFUND
                                )
                            )
                        }

                        // 2. Build optional Credit Card bill due reminder
                        val reminderPair = if (addDueReminder && effectiveDueMeta?.dueDate != null) {
                            val cardName = activeAccounts.firstOrNull { it.type.equals("card", ignoreCase = true) }?.name
                                ?: context.getString(R.string.statement_source_card)
                            val title = context.getString(R.string.statement_due_reminder_title, cardName)
                            title to "${effectiveDueMeta.dueDate}T09:00"
                        } else null

                        onImportStatement(selectedRows, reminderPair)
                    },
                    enabled = canImport,
                    shape = RoundedCornerShape(12.dp),
                    color = if (canImport) AiHubMint else AiHubCardElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("statement_import_cta_btn")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 12.dp)) {
                        Text(
                            text = stringResource(R.string.statement_import_cta, selectedRows.size),
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = if (canImport) AiHubMintDark else AiHubMuted
                        )
                    }
                }
            }
        }
    }

    // ==================== DIALOGS ====================
    passwordRequest?.let { req ->
        StatementPdfPasswordDialog(
            isInvalidAttempt = req.isInvalidAttempt,
            onUnlock = { pw ->
                passwordRequest = null
                extractPdfWithOptionalPassword(req.uri, req.fileName, req.isPaired, req.sourceType, req.accountId, pw)
            },
            onDismiss = { passwordRequest = null }
        )
    }

    scannedRequest?.let { req ->
        StatementScannedPdfDialog(
            pageCount = req.pageCount,
            isScanning = isScanningPages,
            errorMessage = scannedErrorMsg,
            onScanPages = { pages ->
                val keyRes = geminiConfigStore.readApiKeyResult()
                val curModel = geminiConfigStore.getSelectedModelId()
                if (keyRes !is ApiKeyReadResult.Success || curModel.isBlank()) {
                    scannedErrorMsg = context.getString(R.string.statement_ai_setup_hint)
                    return@StatementScannedPdfDialog
                }
                isScanningPages = true
                scannedErrorMsg = null
                scope.launch {
                    when (val rendered = pdfExtractor.renderPagesForVision(req.uri, pages)) {
                        is PdfPageRenderResult.PasswordProtectedUnsupported -> {
                            isScanningPages = false
                            scannedErrorMsg = context.getString(R.string.statement_scanned_pw_unsupported)
                        }
                        is PdfPageRenderResult.Error -> {
                            isScanningPages = false
                            scannedErrorMsg = rendered.message
                        }
                        is PdfPageRenderResult.Success -> {
                            val prompt = StatementAiClassifier.buildScannedPageExtractionPrompt(req.sourceType)
                            val fallbackModel = geminiConfigStore.getCachedModels().firstOrNull { it.id != curModel }?.id
                            val gen = GeminiApiClient.generateStatementJson(
                                apiKey = keyRes.apiKey,
                                modelId = curModel,
                                promptText = prompt,
                                attachedImages = rendered.images.map { it.base64 to it.mimeType },
                                fallbackModelId = fallbackModel
                            )
                            isScanningPages = false
                            when (gen) {
                                is GeminiGenerateResult.Success -> {
                                    val parsed = StatementAiClassifier.parseScannedExtractionToResult(
                                        rawJson = gen.text,
                                        sourceType = req.sourceType,
                                        sourceAccountId = req.accountId,
                                        rules = rulesStore.loadRules(),
                                        rulesStore = rulesStore,
                                        activeAccounts = activeAccounts,
                                        existingTransactions = existingTransactions
                                    )
                                    if (parsed != null && parsed.rows.isNotEmpty()) {
                                        scannedRequest = null
                                        applyParsedResult(req.isPaired, req.fileName, parsed)
                                    } else {
                                        scannedErrorMsg = context.getString(R.string.statement_err_no_rows)
                                    }
                                }
                                is GeminiGenerateResult.Failure -> {
                                    scannedErrorMsg = formatGeminiError(context, gen.error)
                                }
                            }
                        }
                    }
                }
            },
            onDismiss = { scannedRequest = null }
        )
    }

    if (showOfflineDialog) {
        StatementOfflinePromptDialog(
            merchantCount = unknownGroups.size,
            promptText = offlinePromptText,
            copied = offlineCopied,
            errorMessage = offlineErrorMsg,
            onCopyPrompt = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Merchant Classification Prompt", offlinePromptText))
                offlineCopied = true
            },
            onApplyJson = { raw ->
                val parsed = StatementAiClassifier.parseClassificationJson(raw, categories)
                if (parsed.isEmpty()) {
                    offlineErrorMsg = context.getString(R.string.statement_offline_no_match)
                } else {
                    val (updatedRows, autoKeys) = StatementAiClassifier.applyAiClassifications(mergedRows, parsed)
                    mergedRows = updatedRows
                    rememberRuleKeys = rememberRuleKeys + autoKeys
                    showOfflineDialog = false
                    offlineErrorMsg = null
                    if (autoKeys.isNotEmpty()) activeBucketTab = 1
                    classifyErrorIsFailure = false
                    classifyStatusMessage = context.getString(R.string.statement_ai_done_msg, parsed.size)
                }
            },
            onDismiss = { showOfflineDialog = false }
        )
    }

    if (showSwitchModelDialog) {
        val cached = remember(showSwitchModelDialog) { geminiConfigStore.getCachedModels() }
        StatementSwitchModelDialog(
            models = cached,
            currentModelId = geminiModelId,
            onSelectModel = { id ->
                geminiConfigStore.setSelectedModelId(id)
                geminiModelId = id
                showSwitchModelDialog = false
                classifyErrorIsSwitchable = false
            },
            onOpenSettings = {
                showSwitchModelDialog = false
                onOpenAiSettings()
            },
            onDismiss = { showSwitchModelDialog = false }
        )
    }

    pickerTarget?.let { target ->
        when (target) {
            StatementPickerTarget.PrimaryAccount -> {
                val ordered = if (sourceType == StatementSourceType.CREDIT_CARD) cardAccounts + bankAccounts else bankAccounts + cardAccounts
                StatementOptionListDialog(
                    title = stringResource(R.string.statement_picker_account_title),
                    options = ordered.map { Triple(it.id, it.name, it.type.uppercase()) },
                    selectedId = primaryAccountId,
                    onSelect = { id ->
                        if (id != null) primaryAccountId = id
                        pickerTarget = null
                    },
                    onDismiss = { pickerTarget = null }
                )
            }
            StatementPickerTarget.PairedAccount -> {
                val ordered = if (sourceType == StatementSourceType.BANK) cardAccounts + bankAccounts else bankAccounts + cardAccounts
                StatementOptionListDialog(
                    title = stringResource(R.string.statement_picker_account_title),
                    options = ordered.map { Triple(it.id, it.name, it.type.uppercase()) },
                    selectedId = pairedAccountId,
                    onSelect = { id ->
                        if (id != null) pairedAccountId = id
                        pickerTarget = null
                    },
                    onDismiss = { pickerTarget = null }
                )
            }
            is StatementPickerTarget.RowDestAccount -> {
                val opts = activeAccounts.filter { it.id != target.sourceAccountId }
                StatementOptionListDialog(
                    title = stringResource(R.string.statement_picker_account_title),
                    options = opts.map { Triple(it.id, it.name, it.type.uppercase()) },
                    selectedId = mergedRows.firstOrNull { it.rowId == target.rowId }?.toAccountId,
                    onSelect = { id ->
                        mergedRows = mergedRows.map {
                            if (it.rowId == target.rowId) it.copy(toAccountId = id) else it
                        }
                        pickerTarget = null
                    },
                    onDismiss = { pickerTarget = null }
                )
            }
            is StatementPickerTarget.RowCategory -> {
                val cats = categories.filter { it.kind.equals(target.txType, ignoreCase = true) }
                StatementOptionListDialog(
                    title = stringResource(R.string.statement_picker_category_title),
                    options = cats.map { Triple(it.id, it.name, null) },
                    selectedId = mergedRows.firstOrNull { it.rowId == target.rowId }?.categoryId,
                    allowClear = true,
                    onSelect = { id ->
                        mergedRows = mergedRows.map {
                            if (it.rowId == target.rowId) it.copy(categoryId = id) else it
                        }
                        pickerTarget = null
                    },
                    onDismiss = { pickerTarget = null }
                )
            }
            is StatementPickerTarget.GroupCategory -> {
                val cats = categories.filter { it.kind.equals(target.txType, ignoreCase = true) }
                StatementOptionListDialog(
                    title = stringResource(R.string.statement_picker_category_title),
                    options = cats.map { Triple(it.id, it.name, null) },
                    selectedId = mergedRows.firstOrNull {
                        it.triageBucket == StatementTriageBucket.AI_SUGGESTED && it.merchantKey == target.merchantKey
                    }?.categoryId,
                    allowClear = true,
                    onSelect = { id ->
                        mergedRows = mergedRows.map {
                            if (it.triageBucket == StatementTriageBucket.AI_SUGGESTED && it.merchantKey == target.merchantKey) {
                                it.copy(categoryId = id)
                            } else it
                        }
                        pickerTarget = null
                    },
                    onDismiss = { pickerTarget = null }
                )
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = AiHubCard,
            title = {
                Text(
                    text = stringResource(R.string.statement_discard_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = AiHubText
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.statement_discard_body),
                    fontFamily = PlusJakartaFontFamily,
                    color = AiHubMuted
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        activeClassifyJob?.cancel()
                        onDismiss()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.statement_discard_confirm),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = AiHubCoral
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text(
                        text = stringResource(R.string.statement_discard_keep),
                        fontFamily = PlusJakartaFontFamily,
                        color = AiHubMint
                    )
                }
            }
        )
    }
}

@Composable
private fun SummaryStatPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(AiHubCardElevated)
            .border(1.dp, AiHubBorder, RoundedCornerShape(9.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            fontFamily = SoraFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = accent,
            maxLines = 1
        )
        Text(
            text = label,
            fontFamily = PlusJakartaFontFamily,
            fontSize = 10.sp,
            color = AiHubMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BucketSelectAllBar(
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(onClick = onSelectAll, modifier = Modifier.minimumInteractiveComponentSize()) {
            Text(stringResource(R.string.statement_select_all), fontSize = 11.5.sp, color = AiHubMint)
        }
        TextButton(onClick = onSelectNone, modifier = Modifier.minimumInteractiveComponentSize()) {
            Text(stringResource(R.string.statement_select_none), fontSize = 11.5.sp, color = AiHubMuted)
        }
    }
}

@Composable
private fun EmptyBucketHint() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AiHubCard)
            .border(1.dp, AiHubBorder, RoundedCornerShape(12.dp))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.statement_empty_bucket),
            fontFamily = PlusJakartaFontFamily,
            fontSize = 12.5.sp,
            color = AiHubMuted
        )
    }
}

private fun resolveStatementDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
}
