package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.NoteEntity
import com.example.data.ReminderEntity
import com.example.data.TodoEntity
import com.example.domain.CustomDropdownKeys
import com.example.domain.FormatUtils
import com.example.ui.components.*
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.requestDeleteNote
import com.example.viewmodel.requestDeleteReminder
import com.example.viewmodel.requestDeleteTodo
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// ============================================================================
// REMINDERS SCREEN (Interactive Calendar + Recurring Reminders)
// ============================================================================

@Composable
fun RemindersScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    onOpenAiImport: () -> Unit = {}
) {
    val c = PocketTheme.colors
    val context = LocalContext.current

    var monthOffset by remember { mutableStateOf(0) }
    var selectedDay by remember { mutableStateOf(FormatUtils.todayStr()) }
    var filter by remember { mutableStateOf("upcoming") } // upcoming, day, done

    var modalOpen by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf<Int?>(null) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var remindDate by remember { mutableStateOf(FormatUtils.todayStr()) }
    var remindTime by remember { mutableStateOf("09:00") }
    var recurrence by remember { mutableStateOf("none") }
    var advanceMinutes by remember { mutableStateOf(0) }

    val today = FormatUtils.todayStr()
    val pendingCount = state.reminders.count { !it.isDone }
    val todayCount = state.reminders.count { !it.isDone && it.remindAt.take(10) == today }
    val overdueCount = state.reminders.count { !it.isDone && it.remindAt.take(10) < today }

    val dayCounts = remember(state.reminders) {
        val map = HashMap<String, Int>()
        state.reminders.filter { !it.isDone }.forEach { r ->
            val d = r.remindAt.take(10)
            map[d] = (map[d] ?: 0) + 1
        }
        map
    }

    data class CalCell(val date: String, val dayNum: Int, val inMonth: Boolean)

    val (monthTitle, cells) = remember(monthOffset) {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.add(Calendar.MONTH, monthOffset)
        val targetMonth = cal.get(Calendar.MONTH)
        val mTitle = SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.time)

        val mondayOffset = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        cal.add(Calendar.DAY_OF_MONTH, -mondayOffset)
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        val grid = (0 until 42).map {
            val dStr = sdf.format(cal.time)
            val dNum = cal.get(Calendar.DAY_OF_MONTH)
            val inM = cal.get(Calendar.MONTH) == targetMonth
            cal.add(Calendar.DAY_OF_MONTH, 1)
            CalCell(dStr, dNum, inM)
        }
        mTitle to grid
    }

    val shown = remember(state.reminders, filter, selectedDay) {
        when (filter) {
            "day" -> state.reminders.filter { it.remindAt.take(10) == selectedDay }
            "done" -> state.reminders.filter { it.isDone }
            else -> state.reminders.filter { !it.isDone }
        }.sortedBy { it.remindAt }
    }

    fun openForDay(date: String) {
        editId = null
        title = ""; description = ""
        remindDate = date; remindTime = "09:00"
        recurrence = "none"; advanceMinutes = 0
        modalOpen = true
    }

    PocketSpeedDialFab(
        fabTestTag = "new_reminder_button",
        contentDescription = "New reminder",
        onDirectClick = { openForDay(selectedDay) }
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Open reminders",
                value = FormatUtils.bn(pendingCount),
                sub = "Across all dates",
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Due today",
                value = FormatUtils.bn(todayCount),
                sub = "${FormatUtils.bn(overdueCount)} overdue",
                tone = if (overdueCount > 0) BadgeTone.BAD else if (todayCount > 0) BadgeTone.WARN else BadgeTone.GOOD,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            CompactAiImportButton(
                onClick = onOpenAiImport,
                testTag = "reminders_ai_import_button"
            )
        }

        // Interactive Calendar Panel
        Panel {
            PanelHead(
                title = "Personal calendar",
                sub = "Select a day to view or add reminders",
                right = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PocketBtn(
                            text = "Export .ics",
                            size = BtnSize.XS,
                            variant = BtnVariant.NEUTRAL,
                            onClick = { viewModel.shareExportFile(context, "ics") }
                        )
                        IconButton(onClick = { monthOffset -= 1 }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month", tint = c.ink700)
                        }
                        Text(monthTitle, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c.ink900)
                        IconButton(onClick = { monthOffset += 1 }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month", tint = c.ink700)
                        }
                    }
                }
            )

            val weekdays = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdays.forEach { wd ->
                    Text(
                        text = wd.uppercase(),
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp,
                        color = c.ink600,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            cells.chunked(7).forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    week.forEach { cell ->
                        val isSelected = cell.date == selectedDay
                        val isToday = cell.date == today
                        val count = dayCounts[cell.date] ?: 0

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) c.brand50 else Color.Transparent
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.dp,
                                    color = if (isSelected) c.brand400 else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    selectedDay = cell.date
                                    filter = "day"
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(if (isToday) c.ink900 else Color.Transparent),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = FormatUtils.bn(cell.dayNum),
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 11.5.sp,
                                    color = when {
                                        isToday -> c.paper50
                                        !cell.inMonth -> c.ink600.copy(alpha = 0.35f)
                                        isSelected -> c.brand700
                                        else -> c.ink900
                                    }
                                )
                            }
                            if (count > 0) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(c.amberGlow)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Selected: ${FormatUtils.formatDate(selectedDay, withDay = true)}",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.5.sp,
                    color = c.ink700
                )
                PocketBtn(
                    text = "+ Add on this date",
                    size = BtnSize.XS,
                    variant = BtnVariant.NEUTRAL,
                    onClick = { openForDay(selectedDay) }
                )
            }
        }

        // Reminders list
        SegmentedControl(
            value = filter,
            onChange = { filter = it },
            options = listOf(
                SegmentOption("upcoming", "Upcoming"),
                SegmentOption("day", "Selected day"),
                SegmentOption("done", "Completed")
            )
        )

        Panel {
            PanelHead(
                title = when (filter) {
                    "day" -> "Reminders · ${FormatUtils.formatDate(selectedDay)}"
                    "done" -> "Completed reminders"
                    else -> "Upcoming reminders"
                },
                sub = "${FormatUtils.bn(shown.size)} item(s)"
            )
            if (shown.isEmpty()) {
                EmptyStateBox(
                    title = "No reminders in this view",
                    sub = "Create a one-off reminder or set it to repeat.",
                    iconName = "sparkles"
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    shown.forEach { r ->
                        val datePart = r.remindAt.take(10)
                        val timePart = if (r.remindAt.length >= 16) r.remindAt.substring(11, 16) else "09:00"
                        val isOverdue = !r.isDone && datePart < today

                        WellBox(padding = 12.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = r.title,
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = c.ink900,
                                            textDecoration = if (r.isDone) TextDecoration.LineThrough else null
                                        )
                                        if (r.recurrence != "none") {
                                            PocketBadge(
                                                text = FormatUtils.RECURRENCE_LABEL[r.recurrence] ?: r.recurrence,
                                                tone = BadgeTone.BRAND
                                            )
                                        }
                                        if (isOverdue) {
                                            PocketBadge(text = "Overdue", tone = BadgeTone.BAD)
                                        }
                                    }
                                    Text(
                                        text = "${FormatUtils.formatDate(datePart, withDay = true)} · $timePart · ${FormatUtils.relativeDay(datePart)}",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 11.sp,
                                        color = c.ink600
                                    )
                                    if (!r.description.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(r.description, fontFamily = PlusJakartaFontFamily, fontSize = 11.5.sp, color = c.ink700)
                                    }
                                }
                                if (!r.isDone) {
                                    IconButton(onClick = { viewModel.completeReminder(r) }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Default.Check, contentDescription = "Complete", tint = c.brand600, modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(onClick = { viewModel.requestDeleteReminder(r.id) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = c.coral, modifier = Modifier.size(16.dp))
                                }
                            }
                            if (!r.isDone) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (r.advanceMinutes > 0) "Alert ${r.advanceMinutes} min early" else "At scheduled time",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 10.5.sp,
                                        color = c.ink600
                                    )
                                    PocketBtn(
                                        text = "Snooze 15 min",
                                        size = BtnSize.XS,
                                        variant = BtnVariant.GHOST,
                                        onClick = { viewModel.snoozeReminder(r, 15) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    PocketModal(
        open = modalOpen,
        onClose = { modalOpen = false },
        title = if (editId != null) "Edit reminder" else "Create reminder",
        sub = "Personal event, appointment, follow-up or anything to remember",
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { modalOpen = false })
            PocketBtn(
                text = "Save reminder",
                onClick = {
                    if (!isValidYmdDate(remindDate)) {
                        viewModel.showToast("Please enter a valid reminder date (YYYY-MM-DD)", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    viewModel.saveReminder(
                        editId = editId,
                        title = title,
                        description = description,
                        remindAt = "${remindDate.take(10)}T${remindTime.ifBlank { "09:00" }}",
                        recurrence = recurrence,
                        intervalCount = 1,
                        advanceMinutes = advanceMinutes
                    )
                    modalOpen = false
                }
            )
        }
    ) {
        PocketField(label = "Reminder title") {
            PocketInput(
                value = title,
                onValueChange = { title = it },
                placeholder = "e.g. Call the dentist",
                imeAction = ImeAction.Next
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Date (YYYY-MM-DD)", modifier = Modifier.weight(1f)) {
                PocketDateInput(
                    value = remindDate,
                    onValueChange = { remindDate = it }
                )
            }
            PocketField(label = "Time", modifier = Modifier.weight(1f)) {
                PocketTimePickerInput(
                    value = remindTime,
                    onValueChange = { remindTime = it },
                    testTag = "reminder_time_picker_input"
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Repeat", modifier = Modifier.weight(1f)) {
                PocketSelect(
                    value = recurrence,
                    onValueChange = { recurrence = it },
                    options = FormatUtils.RECURRENCE_LABEL.map { (k, v) -> SelectOption(k, v) }
                )
            }
            PocketField(label = "Notify early by", modifier = Modifier.weight(1f)) {
                PocketSelect(
                    value = advanceMinutes,
                    onValueChange = { advanceMinutes = it },
                    options = listOf(
                        SelectOption(0, "At scheduled time"),
                        SelectOption(15, "15 min before"),
                        SelectOption(60, "1 hour before"),
                        SelectOption(1440, "1 day before")
                    )
                )
            }
        }
        PocketField(label = "Details") {
            PocketInput(
                value = description,
                onValueChange = { description = it },
                placeholder = "Address, preparation...",
                singleLine = false,
                imeAction = ImeAction.Done
            )
        }
    }
}

// ============================================================================
// TASKS (TO-DO LIST) SCREEN
// ============================================================================

@Composable
fun TasksScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    var filter by remember { mutableStateOf("open") } // open, today, overdue, done, all
    var query by remember { mutableStateOf("") }

    var modalOpen by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf<Int?>(null) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var dueAt by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("normal") }

    val today = FormatUtils.todayStr()
    val openItems = state.todos.filter { !it.isDone }
    val todayCount = openItems.count { it.dueAt?.take(10) == today }
    val overdueCount = openItems.count { !it.dueAt.isNullOrBlank() && it.dueAt.take(10) < today }

    val priorityOrder = mapOf("urgent" to 0, "high" to 1, "normal" to 2, "low" to 3)
    val visible = remember(state.todos, filter, query, today) {
        val base = when (filter) {
            "open" -> state.todos.filter { !it.isDone }
            "today" -> state.todos.filter { !it.isDone && it.dueAt?.take(10) == today }
            "overdue" -> state.todos.filter { !it.isDone && !it.dueAt.isNullOrBlank() && it.dueAt.take(10) < today }
            "done" -> state.todos.filter { it.isDone }
            else -> state.todos
        }
        val q = query.trim().lowercase()
        val searched = if (q.isEmpty()) base else base.filter {
            "${it.title} ${it.description ?: ""}".lowercase().contains(q)
        }
        searched.sortedWith(
            compareBy<TodoEntity> { it.isDone }
                .thenBy { priorityOrder[it.priority] ?: 2 }
                .thenBy { it.dueAt ?: "9999-99-99" }
        )
    }

    PocketSpeedDialFab(
        fabTestTag = "add_task_button",
        contentDescription = "New Task",
        onDirectClick = {
            editId = null
            title = ""; description = ""; dueAt = FormatUtils.todayStr(); priority = "normal"
            modalOpen = true
        }
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Open tasks",
                value = FormatUtils.bn(openItems.size),
                sub = "${FormatUtils.bn(state.todos.count { it.isDone })} completed",
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Due today / Overdue",
                value = "${FormatUtils.bn(todayCount)} / ${FormatUtils.bn(overdueCount)}",
                sub = "Prioritised automatically",
                tone = if (overdueCount > 0) BadgeTone.BAD else if (todayCount > 0) BadgeTone.WARN else BadgeTone.GOOD,
                modifier = Modifier.weight(1f)
            )
        }

        Panel {
            SegmentedControl(
                value = filter,
                onChange = { filter = it },
                options = listOf(
                    SegmentOption("open", "Open"),
                    SegmentOption("today", "Today"),
                    SegmentOption("overdue", "Overdue"),
                    SegmentOption("done", "Done"),
                    SegmentOption("all", "All")
                )
            )
            Spacer(modifier = Modifier.height(10.dp))
            PocketInput(value = query, onValueChange = { query = it }, placeholder = "Search tasks...")
        }

        Panel {
            PanelHead(
                title = "Your task list",
                sub = "Urgent items and earlier deadlines sort to the top"
            )
            if (visible.isEmpty()) {
                EmptyStateBox(
                    title = "Nothing in this view",
                    sub = "Add a task with a due date and priority to keep your next actions clear.",
                    iconName = "notebook-pen"
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    visible.forEach { t ->
                        val isLate = !t.isDone && !t.dueAt.isNullOrBlank() && t.dueAt.take(10) < today
                        WellBox(padding = 12.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Checkbox(
                                    checked = t.isDone,
                                    onCheckedChange = { viewModel.toggleTodo(t) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = t.title,
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = c.ink900,
                                            textDecoration = if (t.isDone) TextDecoration.LineThrough else null
                                        )
                                        PocketBadge(
                                            text = FormatUtils.PRIORITY_LABEL[t.priority] ?: t.priority,
                                            tone = if (t.priority == "urgent" || t.priority == "high") BadgeTone.BAD else BadgeTone.NEUTRAL
                                        )
                                        if (isLate) PocketBadge(text = "Overdue", tone = BadgeTone.BAD)
                                    }
                                    if (!t.description.isNullOrBlank()) {
                                        Text(t.description, fontFamily = PlusJakartaFontFamily, fontSize = 11.5.sp, color = c.ink600)
                                    }
                                    if (!t.dueAt.isNullOrBlank()) {
                                        Text(
                                            text = "Due ${FormatUtils.formatDate(t.dueAt.take(10))} · ${FormatUtils.relativeDay(t.dueAt.take(10))}",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 10.5.sp,
                                            color = if (isLate) c.coral else c.ink600
                                        )
                                    }
                                }
                                IconButton(onClick = { viewModel.requestDeleteTodo(t.id) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = c.coral, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    PocketModal(
        open = modalOpen,
        onClose = { modalOpen = false },
        title = if (editId != null) "Edit task" else "Add a task",
        sub = "Keep personal action items separate from financial transactions",
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { modalOpen = false })
            PocketBtn(
                text = "Save task",
                onClick = {
                    if (dueAt.isNotBlank() && !isValidYmdDate(dueAt)) {
                        viewModel.showToast("Please enter a valid due date (YYYY-MM-DD)", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    viewModel.saveTodo(editId, title, description, dueAt, priority, true)
                    modalOpen = false
                }
            )
        }
    ) {
        PocketField(label = "Task") {
            PocketInput(value = title, onValueChange = { title = it }, placeholder = "What needs to get done?")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Due date (YYYY-MM-DD)", modifier = Modifier.weight(1f)) {
                PocketDateInput(
                    value = dueAt,
                    onValueChange = { dueAt = it },
                    allowEmpty = true
                )
            }
            PocketField(label = "Priority", modifier = Modifier.weight(1f)) {
                PocketSelect(
                    value = priority,
                    onValueChange = { priority = it },
                    options = FormatUtils.PRIORITY_LABEL.map { (k, v) -> SelectOption(k, v) }
                )
            }
        }
        PocketField(label = "Details") {
            PocketInput(value = description, onValueChange = { description = it }, placeholder = "Optional context...", singleLine = false)
        }
    }
}

// ============================================================================
// NOTES SCREEN
// ============================================================================

private val NOTE_COLORS = listOf("#ffffff", "#fff3cf", "#e7f4e9", "#e8f0ff", "#fbe7e7", "#f0e9ff", "#e3f5f4")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotesScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    onOpenAiImport: () -> Unit = {}
) {
    val c = PocketTheme.colors
    var viewMode by remember { mutableStateOf("active") } // active, archived
    var query by remember { mutableStateOf("") }
    var tagFilter by remember { mutableStateOf<String?>(null) }

    var modalOpen by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf<Int?>(null) }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var tagsInput by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("#ffffff") }
    var isPinned by remember { mutableStateOf(false) }

    val pendingOpenAddNote by viewModel.pendingOpenAddNoteModal.collectAsStateWithLifecycle()
    LaunchedEffect(pendingOpenAddNote) {
        if (pendingOpenAddNote) {
            editId = null
            title = ""
            content = ""
            tagsInput = ""
            color = "#ffffff"
            isPinned = false
            modalOpen = true
            viewModel.consumePendingOpenAddNoteModal()
        }
    }

    val searchOpenNoteId by viewModel.searchOpenNoteId.collectAsStateWithLifecycle()
    LaunchedEffect(searchOpenNoteId, state.notes) {
        val targetId = searchOpenNoteId ?: return@LaunchedEffect
        val note = state.notes.find { it.id == targetId }
        if (note != null) {
            viewMode = if (note.isArchived) "archived" else "active"
            editId = note.id
            title = note.title
            content = note.content
            tagsInput = note.tags.joinToString(", ")
            color = note.color
            isPinned = note.isPinned
            modalOpen = true
            viewModel.consumeSearchOpenNoteId()
        }
    }

    val allTags = remember(state.notes) {
        state.notes.flatMap { it.tags }.distinct().sorted()
    }

    val visible = remember(state.notes, viewMode, query, tagFilter) {
        val q = query.trim().lowercase()
        state.notes
            .filter { it.isArchived == (viewMode == "archived") }
            .filter { tagFilter == null || it.tags.contains(tagFilter) }
            .filter { q.isEmpty() || "${it.title} ${it.content} ${it.tagsCsv}".lowercase().contains(q) }
            .sortedWith(compareByDescending<NoteEntity> { it.isPinned }.thenByDescending { it.updatedAt })
    }

    PocketSpeedDialFab(
        fabTestTag = "write_note_button",
        contentDescription = "New note",
        onDirectClick = {
            editId = null
            title = ""; content = ""; tagsInput = ""; color = "#ffffff"; isPinned = false
            modalOpen = true
        }
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Saved notes",
                value = FormatUtils.bn(state.notes.count { !it.isArchived }),
                sub = "${FormatUtils.bn(state.notes.count { it.isPinned && !it.isArchived })} pinned",
                tone = BadgeTone.GOOD,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Archived notes",
                value = FormatUtils.bn(state.notes.count { it.isArchived }),
                sub = "${FormatUtils.bn(allTags.size)} tags used",
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            CompactAiImportButton(
                onClick = onOpenAiImport,
                testTag = "notes_ai_import_button"
            )
        }

        Panel {
            SegmentedControl(
                value = viewMode,
                onChange = { viewMode = it },
                options = listOf(
                    SegmentOption("active", "Notes"),
                    SegmentOption("archived", "Archive")
                )
            )
            Spacer(modifier = Modifier.height(10.dp))
            PocketInput(value = query, onValueChange = { query = it }, placeholder = "Search notes and tags...")
            if (allTags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PocketBadge(
                        text = "All tags",
                        tone = if (tagFilter == null) BadgeTone.BRAND else BadgeTone.NEUTRAL,
                        modifier = Modifier.clickable { tagFilter = null }
                    )
                    allTags.forEach { t ->
                        PocketBadge(
                            text = "#$t",
                            tone = if (tagFilter == t) BadgeTone.BRAND else BadgeTone.NEUTRAL,
                            modifier = Modifier.clickable { tagFilter = if (tagFilter == t) null else t }
                        )
                    }
                }
            }
        }

        if (visible.isEmpty()) {
            Panel {
                EmptyStateBox(
                    title = if (query.isNotBlank()) "No matching notes" else "Your notes start here",
                    sub = "Capture a renewal reference, a financial thought or a personal note. Pin important notes and add tags.",
                    iconName = "notebook-pen"
                )
            }
        } else {
            visible.forEach { n ->
                val noteTint = parseHexColor(n.color, c.paper50)
                Panel(
                    padded = false,
                    onClick = {
                        editId = n.id
                        title = n.title; content = n.content; tagsInput = n.tags.joinToString(", ")
                        color = n.color; isPinned = n.isPinned
                        modalOpen = true
                    }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        if (c.isDark) c.paper50 else noteTint,
                                        c.paper50
                                    )
                                )
                            )
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = n.title,
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = c.ink900,
                                modifier = Modifier.weight(1f)
                            )
                            if (n.isPinned) {
                                PocketBadge(text = "Pinned", tone = BadgeTone.WARN)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = n.content.ifBlank { "Empty note" },
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 12.5.sp,
                            color = c.ink800,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (n.tags.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                n.tags.forEach { tag ->
                                    PocketBadge(text = tag)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            IconButton(onClick = { viewModel.toggleNotePin(n) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.PushPin, contentDescription = "Pin", tint = if (n.isPinned) c.amberGlow else c.ink600, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { viewModel.toggleNoteArchive(n) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Archive, contentDescription = "Archive", tint = c.ink600, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { viewModel.requestDeleteNote(n.id) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = c.coral, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    PocketModal(
        open = modalOpen,
        onClose = { modalOpen = false },
        title = if (editId != null) "Edit note" else "New note",
        sub = "Notes are private to this device and included in JSON backups",
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { modalOpen = false })
            PocketBtn(
                text = "Save note",
                onClick = {
                    viewModel.saveNote(editId, title, content, tagsInput, color, isPinned)
                    modalOpen = false
                }
            )
        }
    ) {
        PocketField(label = "Title") {
            PocketInput(value = title, onValueChange = { title = it }, placeholder = "Untitled note")
        }
        PocketField(label = "Note") {
            PocketInput(value = content, onValueChange = { content = it }, placeholder = "Write anything you want to remember...", singleLine = false)
        }
        PocketField(label = "Category / Tag", hint = "Quick-pick or add a custom tag") {
            val currentTags = tagsInput.split(",").map { it.trim() }.filter { it.isNotBlank() }
            val activeTag = currentTags.firstOrNull() ?: ""
            val (noteTagOptions, customNoteTags) = buildStringDropdownOptions(
                standard = listOf("" to "Choose a category / tag") + FormatUtils.STANDARD_NOTE_TAGS.map { it to it },
                customValues = state.settings.customDropdownOptions[CustomDropdownKeys.NOTE_TAG].orEmpty(),
                currentValue = activeTag.takeIf { it.isNotBlank() }
            )
            fun appendNoteTag(tag: String) {
                val clean = tag.trim()
                if (clean.isBlank()) return
                val existing = tagsInput.split(",").map { it.trim() }.filter { it.isNotBlank() }
                if (existing.none { it.equals(clean, ignoreCase = true) }) {
                    tagsInput = (listOf(clean) + existing).joinToString(", ")
                }
            }
            CustomizableDropdownField(
                value = activeTag,
                onValueChange = { chosen ->
                    if (chosen.isNotBlank()) {
                        appendNoteTag(chosen)
                    }
                },
                options = noteTagOptions,
                customValues = customNoteTags,
                onDeleteCustomOption = { removed ->
                    viewModel.removeCustomDropdownOption(CustomDropdownKeys.NOTE_TAG, removed)
                },
                addActionLabel = "+ Add Custom",
                addDialogTitle = "Add Custom Note Tag",
                addDialogSubtitle = "Saved for quick selection on future notes",
                addInputLabel = "Tag / Category Name",
                addInputPlaceholder = "e.g. Tax, Recipe, Project X",
                onAddCustom = { label, _ ->
                    viewModel.addCustomDropdownOption(CustomDropdownKeys.NOTE_TAG, label)?.let { created ->
                        appendNoteTag(created)
                    }
                },
                testTag = "note_category_tag_dropdown"
            )
        }
        PocketField(label = "Tags", hint = "Comma-separated") {
            PocketInput(value = tagsInput, onValueChange = { tagsInput = it }, placeholder = "renewal, home, idea")
        }
        PocketField(label = "Card colour") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NOTE_COLORS.forEach { hex ->
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(parseHexColor(hex))
                            .border(if (color == hex) 2.dp else 1.dp, if (color == hex) c.brand500 else c.ink900.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                            .clickable { color = hex }
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = isPinned, onCheckedChange = { isPinned = it })
            Text("Pin this note", fontFamily = PlusJakartaFontFamily, fontSize = 12.5.sp, color = c.ink800)
        }
    }
}
