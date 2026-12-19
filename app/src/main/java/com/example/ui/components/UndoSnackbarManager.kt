package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import com.example.viewmodel.PendingUndoEvent
import com.example.viewmodel.UndoableDeleteSnapshot

private val UndoEmeraldBg = Color(0xFF071511)
private val UndoEmeraldBorder = Color(0xFF21463B)
private val UndoMintAccent = Color(0xFF52E0A1)

@Composable
fun UndoSnackbarEffect(
    pendingUndoEvent: PendingUndoEvent?,
    snackbarHostState: SnackbarHostState,
    onUndo: (UndoableDeleteSnapshot) -> Unit,
    onConsumed: (Long) -> Unit
) {
    LaunchedEffect(pendingUndoEvent?.eventId) {
        val event = pendingUndoEvent ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        val result = snackbarHostState.showSnackbar(
            message = event.message,
            actionLabel = "UNDO",
            withDismissAction = false,
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) {
            onUndo(event.snapshot)
        }
        onConsumed(event.eventId)
    }
}

@Composable
fun UndoSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    SnackbarHost(
        hostState = hostState,
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("undo_snackbar_host")
    ) { data ->
        Surface(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = UndoEmeraldBg.copy(alpha = 0.97f),
            border = BorderStroke(1.dp, UndoEmeraldBorder),
            shadowElevation = 6.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Restore,
                    contentDescription = "Undo delete available",
                    tint = UndoMintAccent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = data.visuals.message,
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 12.5.sp,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                data.visuals.actionLabel?.let { label ->
                    TextButton(
                        onClick = { data.performAction() },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("undo_snackbar_action_btn")
                    ) {
                        Text(
                            text = label,
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = UndoMintAccent
                        )
                    }
                }
            }
        }
    }
}
