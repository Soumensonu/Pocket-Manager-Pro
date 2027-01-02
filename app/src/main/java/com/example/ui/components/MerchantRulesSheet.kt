package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.AccountEntity
import com.example.data.CategoryEntity
import com.example.domain.statement.MerchantRule
import com.example.domain.statement.MerchantRuleMode
import com.example.domain.statement.MerchantRulesStore
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID

private enum class RuleFilterChip {
    ALL,
    AUTO,
    ALWAYS_ASK,
    TRANSFERS_FEES
}

private sealed interface RuleEditorPickerTarget {
    data object Category : RuleEditorPickerTarget
    data object ToAccount : RuleEditorPickerTarget
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MerchantRulesSheet(
    open: Boolean,
    categories: List<CategoryEntity>,
    activeAccounts: List<AccountEntity>,
    onRulesChanged: (Int) -> Unit = {},
    onDismiss: () -> Unit
) {
    if (!open) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rulesStore = remember(context) { MerchantRulesStore(context) }

    var rules by remember(open) { mutableStateOf(rulesStore.loadRules()) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(RuleFilterChip.ALL) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }

    var editingRule by remember { mutableStateOf<MerchantRule?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var deletingRule by remember { mutableStateOf<MerchantRule?>(null) }
    var pendingImportJson by remember { mutableStateOf<String?>(null) }

    val categoriesById = remember(categories) { categories.associateBy { it.id } }
    val accountsById = remember(activeAccounts) { activeAccounts.associateBy { it.id } }

    val reloadRules: () -> Unit = {
        val loaded = rulesStore.loadRules()
        rules = loaded
        onRulesChanged(loaded.size)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val payload = rulesStore.exportRulesJson()
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Cannot open stream")
                    true
                }.getOrDefault(false)
            }
            statusIsError = !ok
            statusMessage = if (ok) {
                context.getString(R.string.merchant_rules_export_ok, rules.size)
            } else {
                context.getString(R.string.merchant_rules_export_fail)
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    val maxBytes = 2 * 1024 * 1024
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
                    } ?: error("Cannot read")
                }.getOrNull()
            }
            if (text.isNullOrBlank()) {
                statusIsError = true
                statusMessage = context.getString(R.string.merchant_rules_import_invalid)
            } else {
                pendingImportJson = text
            }
        }
    }

    val filteredRules = remember(rules, searchQuery, selectedFilter) {
        val q = searchQuery.trim().lowercase()
        rules
            .filter { rule ->
                val filterMatch = when (selectedFilter) {
                    RuleFilterChip.ALL -> true
                    RuleFilterChip.AUTO -> rule.mode == MerchantRuleMode.AUTO
                    RuleFilterChip.ALWAYS_ASK -> rule.mode == MerchantRuleMode.ALWAYS_ASK
                    RuleFilterChip.TRANSFERS_FEES -> rule.txType == "transfer" || rule.feeKind != null
                }
                val queryMatch = q.isEmpty() ||
                    rule.displayName.lowercase().contains(q) ||
                    rule.pattern.lowercase().contains(q)
                filterMatch && queryMatch
            }
            .sortedByDescending { it.updatedAt }
    }

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target -> target != SheetValue.Hidden }
    )

    BackHandler(enabled = !isCreatingNew && editingRule == null && deletingRule == null && pendingImportJson == null) {
        onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                .testTag("merchant_rules_sheet")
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
                    Icon(Icons.Rounded.Rule, null, tint = AiHubMint, modifier = Modifier.size(19.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.merchant_rules_title),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = AiHubText
                    )
                    Text(
                        text = stringResource(R.string.merchant_rules_sub),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.5.sp,
                        color = AiHubMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("merchant_rules_close_btn")) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.ai_import_close_cd), tint = AiHubMuted)
                }
            }

            // Export / Import Backup Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = { exportLauncher.launch("pocket_merchant_rules.json") },
                    shape = RoundedCornerShape(10.dp),
                    color = AiHubCard,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .border(1.dp, AiHubBorder, RoundedCornerShape(10.dp))
                        .testTag("merchant_rules_export_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Download, null, tint = AiHubMint, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.merchant_rules_export_btn),
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = AiHubText
                        )
                    }
                }
                Surface(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                    shape = RoundedCornerShape(10.dp),
                    color = AiHubCard,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .border(1.dp, AiHubBorder, RoundedCornerShape(10.dp))
                        .testTag("merchant_rules_import_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.UploadFile, null, tint = AiHubCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.merchant_rules_import_btn),
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = AiHubText
                        )
                    }
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage.orEmpty(),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.5.sp,
                    color = if (statusIsError) AiHubCoral else AiHubMint,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
                )
            }

            // Search + Filter Chips
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.merchant_rules_search_hint), fontSize = 12.5.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = AiHubMuted, modifier = Modifier.size(18.dp)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AiHubMint,
                        unfocusedBorderColor = AiHubBorder,
                        focusedTextColor = AiHubText,
                        unfocusedTextColor = AiHubText,
                        cursorColor = AiHubMint,
                        focusedContainerColor = AiHubCard,
                        unfocusedContainerColor = AiHubCard
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("merchant_rules_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        RuleFilterChip.ALL to R.string.merchant_rules_filter_all,
                        RuleFilterChip.AUTO to R.string.merchant_rules_filter_auto,
                        RuleFilterChip.ALWAYS_ASK to R.string.merchant_rules_filter_ask,
                        RuleFilterChip.TRANSFERS_FEES to R.string.merchant_rules_filter_transfers
                    ).forEach { (chip, labelRes) ->
                        StatementInlineActionChip(
                            label = stringResource(labelRes),
                            accent = if (chip == RuleFilterChip.ALWAYS_ASK) AiHubAmber else if (chip == RuleFilterChip.TRANSFERS_FEES) AiHubCyan else AiHubMint,
                            filled = selectedFilter == chip,
                            onClick = { selectedFilter = chip }
                        )
                    }
                }
            }

            HorizontalDivider(color = AiHubBorder)

            // List
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filteredRules.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AiHubCard)
                            .border(1.dp, AiHubBorder, RoundedCornerShape(12.dp))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.merchant_rules_empty),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 12.5.sp,
                            color = AiHubMuted
                        )
                    }
                } else {
                    filteredRules.forEach { rule ->
                        MerchantRuleItemCard(
                            rule = rule,
                            categoriesById = categoriesById,
                            accountsById = accountsById,
                            onEdit = {
                                isCreatingNew = false
                                editingRule = rule
                            },
                            onDelete = { deletingRule = rule }
                        )
                    }
                }
            }

            // Sticky Footer with + Add Rule
            HorizontalDivider(color = AiHubBorder)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AiHubCard)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Surface(
                    onClick = {
                        isCreatingNew = true
                        editingRule = MerchantRule(
                            id = UUID.randomUUID().toString(),
                            pattern = "",
                            displayName = "",
                            mode = MerchantRuleMode.AUTO,
                            txType = "expense"
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = AiHubMint,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("merchant_rules_add_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = AiHubMintDark, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.merchant_rules_add_btn),
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = AiHubMintDark
                        )
                    }
                }
            }
        }
    }

    // Add / Edit Dialog
    editingRule?.let { draft ->
        MerchantRuleEditorDialog(
            initialRule = draft,
            isNew = isCreatingNew,
            categories = categories,
            activeAccounts = activeAccounts,
            onSave = { updated ->
                rulesStore.upsertRule(updated)
                editingRule = null
                isCreatingNew = false
                reloadRules()
                statusIsError = false
                statusMessage = context.getString(R.string.merchant_rules_saved_toast, updated.displayName)
            },
            onDismiss = {
                editingRule = null
                isCreatingNew = false
            }
        )
    }

    // Delete Confirmation Dialog
    deletingRule?.let { rule ->
        AlertDialog(
            onDismissRequest = { deletingRule = null },
            containerColor = AiHubCard,
            title = {
                Text(
                    text = stringResource(R.string.merchant_rules_delete_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = AiHubText
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.merchant_rules_delete_body, rule.displayName),
                    fontFamily = PlusJakartaFontFamily,
                    color = AiHubMuted
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        rulesStore.deleteRule(rule.id)
                        deletingRule = null
                        reloadRules()
                    }
                ) {
                    Text(stringResource(R.string.merchant_rules_delete_btn), fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, color = AiHubCoral)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingRule = null }) {
                    Text(stringResource(R.string.statement_cancel_btn), fontFamily = PlusJakartaFontFamily, color = AiHubMuted)
                }
            }
        )
    }

    // Import Merge vs Replace Choice Dialog
    pendingImportJson?.let { rawJson ->
        AlertDialog(
            onDismissRequest = { pendingImportJson = null },
            containerColor = AiHubCard,
            title = {
                Text(
                    text = stringResource(R.string.merchant_rules_import_mode_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = AiHubText
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.merchant_rules_import_mode_body),
                    fontFamily = PlusJakartaFontFamily,
                    color = AiHubMuted
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            val totalInPayload = countRawRulesArrayItems(rawJson)
                            val imported = rulesStore.importRulesJson(rawJson, merge = false)
                            pendingImportJson = null
                            reloadRules()
                            if (imported > 0) {
                                statusIsError = false
                                statusMessage = context.getString(
                                    R.string.merchant_rules_import_ok,
                                    imported,
                                    (totalInPayload - imported).coerceAtLeast(0)
                                )
                            } else {
                                statusIsError = true
                                statusMessage = context.getString(R.string.merchant_rules_import_invalid)
                            }
                        }
                    ) {
                        Text(stringResource(R.string.merchant_rules_import_replace), color = AiHubAmber, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold)
                    }
                    TextButton(
                        onClick = {
                            val totalInPayload = countRawRulesArrayItems(rawJson)
                            val imported = rulesStore.importRulesJson(rawJson, merge = true)
                            pendingImportJson = null
                            reloadRules()
                            if (imported > 0) {
                                statusIsError = false
                                statusMessage = context.getString(
                                    R.string.merchant_rules_import_ok,
                                    imported,
                                    (totalInPayload - imported).coerceAtLeast(0)
                                )
                            } else {
                                statusIsError = true
                                statusMessage = context.getString(R.string.merchant_rules_import_invalid)
                            }
                        }
                    ) {
                        Text(stringResource(R.string.merchant_rules_import_merge), color = AiHubMint, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportJson = null }) {
                    Text(stringResource(R.string.statement_cancel_btn), color = AiHubMuted)
                }
            }
        )
    }
}

@Composable
private fun MerchantRuleItemCard(
    rule: MerchantRule,
    categoriesById: Map<Int, CategoryEntity>,
    accountsById: Map<Int, AccountEntity>,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isAsk = rule.mode == MerchantRuleMode.ALWAYS_ASK
    val modeColor = if (isAsk) AiHubAmber else AiHubMint
    val targetLabel = when {
        rule.txType == "transfer" -> {
            val accName = rule.toAccountId?.let { accountsById[it]?.name }
            if (accName != null) "→ $accName" else stringResource(R.string.merchant_rules_missing_account)
        }
        rule.categoryId != null -> {
            categoriesById[rule.categoryId]?.name ?: stringResource(R.string.merchant_rules_missing_category)
        }
        else -> stringResource(R.string.statement_uncategorized)
    }
    val targetMissing = (rule.txType == "transfer" && rule.toAccountId?.let { accountsById[it] } == null) ||
        (rule.txType != "transfer" && rule.categoryId != null && categoriesById[rule.categoryId] == null)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(AiHubCardElevated)
            .border(1.dp, AiHubBorder, RoundedCornerShape(13.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rule.displayName,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = AiHubText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.merchant_rules_pattern_label, rule.pattern),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = AiHubMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatementCompactBadge(
                label = stringResource(if (isAsk) R.string.merchant_rules_mode_ask else R.string.merchant_rules_mode_auto),
                color = modeColor
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatementCompactBadge(
                label = "${rule.txType.replaceFirstChar { it.uppercase() }} • $targetLabel",
                color = if (targetMissing) AiHubCoral else if (rule.txType == "transfer") AiHubCyan else AiHubText
            )
            if (rule.markRefund) {
                StatementCompactBadge(stringResource(R.string.statement_badge_refund), AiHubMint)
            }
            rule.feeKind?.let { fee ->
                StatementCompactBadge(fee.replace('_', ' '), AiHubCoral)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            IconButton(onClick = onEdit, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Rounded.Edit, stringResource(R.string.merchant_rules_edit_btn), tint = AiHubMint, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.merchant_rules_delete_btn), tint = AiHubCoral, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun MerchantRuleEditorDialog(
    initialRule: MerchantRule,
    isNew: Boolean,
    categories: List<CategoryEntity>,
    activeAccounts: List<AccountEntity>,
    onSave: (MerchantRule) -> Unit,
    onDismiss: () -> Unit
) {
    var pattern by remember { mutableStateOf(initialRule.pattern) }
    var displayName by remember { mutableStateOf(initialRule.displayName) }
    var mode by remember { mutableStateOf(initialRule.mode) }
    var txType by remember { mutableStateOf(initialRule.txType) }
    var categoryId by remember { mutableStateOf(initialRule.categoryId) }
    var toAccountId by remember { mutableStateOf(initialRule.toAccountId) }
    var feeKind by remember { mutableStateOf(initialRule.feeKind) }
    var markRefund by remember { mutableStateOf(initialRule.markRefund) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var picker by remember { mutableStateOf<RuleEditorPickerTarget?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val isDirty = pattern != initialRule.pattern ||
        displayName != initialRule.displayName ||
        mode != initialRule.mode ||
        txType != initialRule.txType ||
        categoryId != initialRule.categoryId ||
        toAccountId != initialRule.toAccountId ||
        feeKind != initialRule.feeKind ||
        markRefund != initialRule.markRefund
    val attemptDismiss: () -> Unit = {
        if (isDirty) showDiscardDialog = true else onDismiss()
    }

    val normalizedPat = MerchantRulesStore.normalizePattern(pattern)
    val categoriesById = remember(categories) { categories.associateBy { it.id } }
    val accountsById = remember(activeAccounts) { activeAccounts.associateBy { it.id } }

    AlertDialog(
        onDismissRequest = attemptDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false),
        containerColor = AiHubCard,
        title = {
            Text(
                text = stringResource(if (isNew) R.string.merchant_rules_editor_add_title else R.string.merchant_rules_editor_edit_title),
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = AiHubText
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = pattern,
                    onValueChange = {
                        pattern = it
                        errorMsg = null
                    },
                    singleLine = true,
                    label = { Text(stringResource(R.string.merchant_rules_field_pattern), fontSize = 11.5.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AiHubMint,
                        unfocusedBorderColor = AiHubBorder,
                        focusedTextColor = AiHubText,
                        unfocusedTextColor = AiHubText,
                        cursorColor = AiHubMint
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (normalizedPat.length == 2) {
                    Text(
                        text = stringResource(R.string.merchant_rules_warn_short_pattern),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        color = AiHubAmber
                    )
                }

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.merchant_rules_field_display), fontSize = 11.5.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AiHubMint,
                        unfocusedBorderColor = AiHubBorder,
                        focusedTextColor = AiHubText,
                        unfocusedTextColor = AiHubText,
                        cursorColor = AiHubMint
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(stringResource(R.string.merchant_rules_field_mode), fontSize = 11.sp, color = AiHubMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatementInlineActionChip(
                        label = stringResource(R.string.merchant_rules_mode_auto),
                        accent = AiHubMint,
                        filled = mode == MerchantRuleMode.AUTO,
                        onClick = { mode = MerchantRuleMode.AUTO },
                        modifier = Modifier.weight(1f)
                    )
                    StatementInlineActionChip(
                        label = stringResource(R.string.merchant_rules_mode_ask),
                        accent = AiHubAmber,
                        filled = mode == MerchantRuleMode.ALWAYS_ASK,
                        onClick = { mode = MerchantRuleMode.ALWAYS_ASK },
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(stringResource(R.string.merchant_rules_field_type), fontSize = 11.sp, color = AiHubMuted)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "expense" to R.string.statement_type_expense,
                        "income" to R.string.statement_type_income,
                        "transfer" to R.string.statement_type_transfer
                    ).forEach { (typeVal, strRes) ->
                        StatementInlineActionChip(
                            label = stringResource(strRes),
                            accent = if (typeVal == "income") AiHubMint else if (typeVal == "transfer") AiHubCyan else AiHubAmber,
                            filled = txType == typeVal,
                            onClick = {
                                txType = typeVal
                                if (typeVal != "income") markRefund = false
                                if (typeVal == "transfer") categoryId = null else toAccountId = null
                            }
                        )
                    }
                }

                if (txType == "transfer") {
                    val accName = toAccountId?.let { accountsById[it]?.name } ?: stringResource(R.string.statement_account_placeholder)
                    StatementInlineActionChip(
                        label = "${stringResource(R.string.statement_pick_dest_account)}: $accName",
                        accent = AiHubCyan,
                        filled = toAccountId != null,
                        onClick = { picker = RuleEditorPickerTarget.ToAccount },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    val catName = categoryId?.let { categoriesById[it]?.name } ?: stringResource(R.string.statement_uncategorized)
                    StatementInlineActionChip(
                        label = "${stringResource(R.string.statement_pick_category)}: $catName",
                        accent = AiHubMint,
                        filled = categoryId != null,
                        onClick = { picker = RuleEditorPickerTarget.Category },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(stringResource(R.string.merchant_rules_field_fee), fontSize = 11.sp, color = AiHubMuted)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        null to R.string.merchant_rules_fee_none,
                        "card_fee" to R.string.merchant_rules_fee_card,
                        "late_fee" to R.string.merchant_rules_fee_late,
                        "loan_interest" to R.string.merchant_rules_fee_interest,
                        "card_bill_payment" to R.string.merchant_rules_fee_bill_pay
                    ).forEach { (tag, labelRes) ->
                        StatementInlineActionChip(
                            label = stringResource(labelRes),
                            accent = AiHubCoral,
                            filled = feeKind == tag,
                            onClick = { feeKind = tag }
                        )
                    }
                }

                if (txType == "income") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable { markRefund = !markRefund },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.merchant_rules_mark_refund),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 12.sp,
                            color = AiHubText,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = markRefund,
                            onCheckedChange = { markRefund = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = AiHubMintDark,
                                checkedTrackColor = AiHubMint
                            )
                        )
                    }
                }

                if (!errorMsg.isNullOrBlank()) {
                    Text(errorMsg.orEmpty(), fontFamily = PlusJakartaFontFamily, fontSize = 11.5.sp, color = AiHubCoral)
                }
            }
        },
        confirmButton = {
            val blankErr = stringResource(R.string.merchant_rules_err_blank_pattern)
            val destErr = stringResource(R.string.merchant_rules_err_dest_required)
            TextButton(
                onClick = {
                    val cleanPat = MerchantRulesStore.normalizePattern(pattern)
                    when {
                        cleanPat.length < 2 -> errorMsg = blankErr
                        txType == "transfer" && toAccountId == null -> errorMsg = destErr
                        else -> onSave(
                            initialRule.copy(
                                pattern = cleanPat,
                                displayName = displayName.trim().ifBlank { cleanPat.replaceFirstChar { it.uppercase() } },
                                mode = mode,
                                txType = txType,
                                categoryId = if (txType == "transfer") null else categoryId,
                                toAccountId = if (txType == "transfer") toAccountId else null,
                                feeKind = feeKind,
                                markRefund = txType == "income" && markRefund
                            )
                        )
                    }
                }
            ) {
                Text(stringResource(R.string.merchant_rules_save_btn), fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, color = AiHubMint)
            }
        },
        dismissButton = {
            TextButton(onClick = attemptDismiss) {
                Text(stringResource(R.string.statement_cancel_btn), fontFamily = PlusJakartaFontFamily, color = AiHubMuted)
            }
        }
    )

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = AiHubCard,
            title = {
                Text(
                    text = stringResource(R.string.sheet_discard_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = AiHubText
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.sheet_discard_body),
                    fontFamily = PlusJakartaFontFamily,
                    color = AiHubMuted
                )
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
                        text = stringResource(R.string.sheet_discard_confirm_btn),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = AiHubCoral
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDiscardDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.sheet_discard_keep_btn),
                        fontFamily = PlusJakartaFontFamily,
                        color = AiHubText
                    )
                }
            }
        )
    }

    picker?.let { target ->
        when (target) {
            RuleEditorPickerTarget.Category -> {
                val cats = categories.filter { it.kind.equals(txType, ignoreCase = true) }
                StatementOptionListDialog(
                    title = stringResource(R.string.statement_picker_category_title),
                    options = cats.map { Triple(it.id, it.name, null) },
                    selectedId = categoryId,
                    allowClear = true,
                    onSelect = { id ->
                        categoryId = id
                        picker = null
                    },
                    onDismiss = { picker = null }
                )
            }
            RuleEditorPickerTarget.ToAccount -> {
                StatementOptionListDialog(
                    title = stringResource(R.string.statement_picker_account_title),
                    options = activeAccounts.map { Triple(it.id, it.name, it.type.uppercase()) },
                    selectedId = toAccountId,
                    onSelect = { id ->
                        toAccountId = id
                        picker = null
                    },
                    onDismiss = { picker = null }
                )
            }
        }
    }
}

private fun countRawRulesArrayItems(rawJson: String): Int {
    val cleaned = rawJson.trim().removePrefix("\uFEFF").trim()
    return runCatching {
        if (cleaned.startsWith("[")) {
            JSONArray(cleaned).length()
        } else {
            JSONObject(cleaned).optJSONArray("rules")?.length() ?: 0
        }
    }.getOrDefault(0)
}
