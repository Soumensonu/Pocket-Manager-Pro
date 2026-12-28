package com.example.ui.components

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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AccountEntity
import com.example.domain.FormatUtils
import com.example.domain.aiimport.AssistantCommand
import com.example.domain.aiimport.AssistantCommandEntry
import com.example.domain.aiimport.AssistantCommandStatus
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily

@Composable
internal fun PocketAssistantCommandsCard(
    commands: List<AssistantCommandEntry>,
    blockedCommandCount: Int,
    activeAccounts: List<AccountEntity>,
    onSelectAccount: (commandEntryId: String, accountId: Int?) -> Unit,
    onRunCommand: (AssistantCommandEntry) -> Unit,
    onRunAllReady: () -> Unit,
    onUndoCommand: (AssistantCommandEntry) -> Unit
) {
    if (commands.isEmpty() && blockedCommandCount <= 0) return

    val readyNonNavCount = commands.count { entry ->
        entry.status == AssistantCommandStatus.PENDING &&
            entry.command !is AssistantCommand.Navigate &&
            entry.isReadyToRun()
    }
    val hasActiveRunning = commands.any { it.status == AssistantCommandStatus.RUNNING }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AiHubCardElevated)
            .border(1.dp, AiHubMint.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
            .padding(12.dp)
            .testTag("assistant_commands_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (commands.isNotEmpty()) {
            Text(
                text = stringResource(R.string.assistant_cmd_card_title, commands.size),
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                color = AiHubMint
            )
        }

        if (blockedCommandCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(AiHubAmber.copy(alpha = 0.14f))
                    .border(1.dp, AiHubAmber.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = AiHubAmber,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(R.string.assistant_cmd_blocked_note, blockedCommandCount),
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = AiHubAmber
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            commands.forEach { entry ->
                AssistantCommandRow(
                    entry = entry,
                    activeAccounts = activeAccounts,
                    onSelectAccount = { accId -> onSelectAccount(entry.id, accId) },
                    onRun = { onRunCommand(entry) },
                    onUndo = { onUndoCommand(entry) }
                )
            }
        }

        if (readyNonNavCount >= 2 && !hasActiveRunning) {
            Surface(
                onClick = onRunAllReady,
                shape = RoundedCornerShape(10.dp),
                color = AiHubMint,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("assistant_cmd_run_all_btn")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = AiHubMintDark,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.assistant_cmd_run_all_btn, readyNonNavCount),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = AiHubMintDark
                    )
                }
            }
        }
    }
}

private fun AssistantCommandEntry.isReadyToRun(): Boolean = when (val c = command) {
    is AssistantCommand.RecordGoalTransaction ->
        if (c.mode == "deposit" || c.mode == "withdraw") selectedAccountId != null else true
    else -> true
}

@Composable
private fun AssistantCommandRow(
    entry: AssistantCommandEntry,
    activeAccounts: List<AccountEntity>,
    onSelectAccount: (Int?) -> Unit,
    onRun: () -> Unit,
    onUndo: () -> Unit
) {
    val cmd = entry.command
    val icon = commandIcon(cmd)
    val accent = commandAccent(cmd)
    val title = commandTitle(cmd)
    val subtitle = commandSubtitle(cmd)
    val needsAccountPicker = cmd is AssistantCommand.RecordDebtPayment ||
        (cmd is AssistantCommand.RecordGoalTransaction && (cmd.mode == "deposit" || cmd.mode == "withdraw"))
    val isReady = entry.isReadyToRun()
    val isEditable = entry.status == AssistantCommandStatus.PENDING || entry.status == AssistantCommandStatus.FAILED

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(AiHubCard)
            .border(
                1.dp,
                when (entry.status) {
                    AssistantCommandStatus.DONE -> AiHubMint.copy(alpha = 0.45f)
                    AssistantCommandStatus.FAILED -> AiHubCoral.copy(alpha = 0.45f)
                    else -> AiHubBorder
                },
                RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = AiHubText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 10.5.sp,
                        color = AiHubMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            when (entry.status) {
                AssistantCommandStatus.PENDING, AssistantCommandStatus.FAILED -> {
                    Surface(
                        onClick = onRun,
                        enabled = isReady,
                        shape = RoundedCornerShape(8.dp),
                        color = if (isReady) AiHubMint else AiHubBorder,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("assistant_cmd_run_${entry.id}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    when {
                                        entry.status == AssistantCommandStatus.FAILED -> R.string.assistant_cmd_retry_btn
                                        cmd is AssistantCommand.Navigate -> R.string.assistant_cmd_open_btn
                                        else -> R.string.assistant_cmd_run_btn
                                    }
                                ),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                color = if (isReady) AiHubMintDark else AiHubMuted
                            )
                        }
                    }
                }

                AssistantCommandStatus.RUNNING -> {
                    Box(
                        modifier = Modifier
                            .size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = AiHubMint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                AssistantCommandStatus.DONE -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = stringResource(R.string.assistant_cmd_done_badge),
                            tint = AiHubMint,
                            modifier = Modifier.size(15.dp)
                        )
                        if (entry.undoData != null) {
                            TextButton(
                                onClick = onUndo,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("assistant_cmd_undo_${entry.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Undo,
                                    contentDescription = null,
                                    tint = AiHubAmber,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = stringResource(R.string.assistant_undo_btn),
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    color = AiHubAmber
                                )
                            }
                        } else {
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.assistant_cmd_done_badge),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                color = AiHubMint
                            )
                        }
                    }
                }

                AssistantCommandStatus.UNDONE -> {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(AiHubBorder.copy(alpha = 0.55f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.assistant_undone_badge),
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 10.5.sp,
                            color = AiHubMuted
                        )
                    }
                }
            }
        }

        // Inline account picker row for debt payments & goal deposits/withdrawals
        if (needsAccountPicker && isEditable) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (!isReady) {
                        stringResource(R.string.assistant_cmd_pick_account_hint)
                    } else {
                        stringResource(R.string.assistant_cmd_account_label)
                    },
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    color = if (!isReady) AiHubAmber else AiHubMuted
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (cmd is AssistantCommand.RecordDebtPayment) {
                        val isLedger = entry.selectedAccountId == null
                        AccountChip(
                            label = stringResource(R.string.assistant_cmd_ledger_only_option),
                            selected = isLedger,
                            onClick = { onSelectAccount(null) }
                        )
                    }
                    activeAccounts.forEach { acc ->
                        AccountChip(
                            label = acc.name,
                            selected = entry.selectedAccountId == acc.id,
                            onClick = { onSelectAccount(acc.id) }
                        )
                    }
                }
            }
        }

        if (entry.status == AssistantCommandStatus.FAILED && !entry.errorMessage.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = AiHubCoral,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = entry.errorMessage,
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 10.5.sp,
                    color = AiHubCoral
                )
            }
        }
    }
}

@Composable
private fun AccountChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) AiHubMint.copy(alpha = 0.2f) else AiHubBg,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .border(
                1.dp,
                if (selected) AiHubMint else AiHubBorder,
                RoundedCornerShape(8.dp)
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.5.sp,
                color = if (selected) AiHubMint else AiHubMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun commandIcon(cmd: AssistantCommand): ImageVector = when (cmd) {
    is AssistantCommand.Navigate -> Icons.AutoMirrored.Rounded.OpenInNew
    is AssistantCommand.ToggleChecklistItem -> Icons.Rounded.TaskAlt
    is AssistantCommand.AddChecklistItem -> Icons.Rounded.AddTask
    is AssistantCommand.UpdateChecklistItem -> Icons.Rounded.Edit
    is AssistantCommand.DeleteChecklistItem -> Icons.Rounded.DeleteOutline
    is AssistantCommand.CompleteReminder -> Icons.Rounded.Alarm
    is AssistantCommand.ReopenReminder -> Icons.Rounded.Replay
    is AssistantCommand.SnoozeReminder -> Icons.Rounded.Snooze
    is AssistantCommand.RecordDebtPayment -> Icons.Rounded.AccountBalanceWallet
    is AssistantCommand.RecordGoalTransaction -> Icons.Rounded.Flag
    is AssistantCommand.ToggleGoalComplete -> Icons.Rounded.Flag
    is AssistantCommand.ToggleNotePin -> Icons.Rounded.PushPin
    is AssistantCommand.ToggleNoteArchive -> Icons.Rounded.Archive
    is AssistantCommand.ToggleTodo -> Icons.Rounded.TaskAlt
}

private fun commandAccent(cmd: AssistantCommand): Color = when (cmd) {
    is AssistantCommand.Navigate -> AiHubCyan
    is AssistantCommand.DeleteChecklistItem -> AiHubCoral
    is AssistantCommand.RecordDebtPayment -> AiHubAmber
    is AssistantCommand.RecordGoalTransaction -> AiHubMint
    is AssistantCommand.CompleteReminder,
    is AssistantCommand.ReopenReminder,
    is AssistantCommand.SnoozeReminder -> AiHubAmber
    else -> AiHubMint
}

@Composable
private fun commandTitle(cmd: AssistantCommand): String = when (cmd) {
    is AssistantCommand.Navigate ->
        stringResource(R.string.assistant_cmd_nav_title, cmd.targetScreen.label)
    is AssistantCommand.ToggleChecklistItem ->
        stringResource(
            if (cmd.targetChecked) R.string.assistant_cmd_cl_check else R.string.assistant_cmd_cl_uncheck,
            cmd.label
        )
    is AssistantCommand.AddChecklistItem ->
        stringResource(R.string.assistant_cmd_cl_add, cmd.title, cmd.checklistTitle)
    is AssistantCommand.UpdateChecklistItem ->
        stringResource(R.string.assistant_cmd_cl_update, cmd.label, cmd.checklistTitle)
    is AssistantCommand.DeleteChecklistItem ->
        stringResource(R.string.assistant_cmd_cl_delete_item, cmd.label, cmd.checklistTitle)
    is AssistantCommand.CompleteReminder ->
        stringResource(R.string.assistant_cmd_rem_complete, cmd.title)
    is AssistantCommand.ReopenReminder ->
        stringResource(R.string.assistant_cmd_rem_reopen, cmd.title)
    is AssistantCommand.SnoozeReminder ->
        stringResource(R.string.assistant_cmd_rem_snooze, cmd.title, cmd.minutes)
    is AssistantCommand.RecordDebtPayment -> {
        val amt = FormatUtils.money(cmd.amountPaise / 100.0)
        stringResource(
            if (cmd.kind == "receivable") R.string.assistant_cmd_debt_pay_in else R.string.assistant_cmd_debt_pay_out,
            amt,
            cmd.partyName
        )
    }
    is AssistantCommand.RecordGoalTransaction -> {
        val amt = FormatUtils.money(cmd.amountPaise / 100.0)
        when (cmd.mode) {
            "withdraw" -> stringResource(R.string.assistant_cmd_goal_withdraw, amt, cmd.goalName)
            "spend" -> stringResource(R.string.assistant_cmd_goal_spend, amt, cmd.goalName)
            else -> stringResource(R.string.assistant_cmd_goal_deposit, amt, cmd.goalName)
        }
    }
    is AssistantCommand.ToggleGoalComplete ->
        stringResource(
            if (cmd.targetCompleted) R.string.assistant_cmd_goal_complete else R.string.assistant_cmd_goal_reopen,
            cmd.goalName
        )
    is AssistantCommand.ToggleNotePin ->
        stringResource(
            if (cmd.targetPinned) R.string.assistant_cmd_note_pin else R.string.assistant_cmd_note_unpin,
            cmd.title
        )
    is AssistantCommand.ToggleNoteArchive ->
        stringResource(
            if (cmd.targetArchived) R.string.assistant_cmd_note_archive else R.string.assistant_cmd_note_restore,
            cmd.title
        )
    is AssistantCommand.ToggleTodo ->
        stringResource(
            if (cmd.targetDone) R.string.assistant_cmd_todo_complete else R.string.assistant_cmd_todo_reopen,
            cmd.title
        )
}

private fun commandSubtitle(cmd: AssistantCommand): String = when (cmd) {
    is AssistantCommand.ToggleChecklistItem -> cmd.checklistTitle
    is AssistantCommand.AddChecklistItem -> listOfNotNull(
        cmd.quantity.takeIf { it.isNotBlank() },
        cmd.estimatedCostPaise.takeIf { it > 0L }?.let { FormatUtils.money(it / 100.0) }
    ).joinToString(" • ")
    is AssistantCommand.UpdateChecklistItem -> listOfNotNull(
        cmd.title,
        cmd.quantity?.takeIf { it.isNotBlank() },
        cmd.estimatedCostPaise?.takeIf { it >= 0L }?.let { FormatUtils.money(it / 100.0) }
    ).joinToString(" • ")
    is AssistantCommand.RecordDebtPayment -> listOfNotNull(
        cmd.date,
        cmd.note.takeIf { it.isNotBlank() }
    ).joinToString(" • ")
    is AssistantCommand.RecordGoalTransaction -> listOfNotNull(
        cmd.date,
        cmd.note.takeIf { it.isNotBlank() }
    ).joinToString(" • ")
    else -> ""
}
