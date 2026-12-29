package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.DailyReflection
import com.example.data.DateUtils
import com.example.data.Habit
import com.example.data.HabitLog
import com.example.data.MoodLevel
import com.example.data.TimeOfDaySlot

@Composable
fun TodayScreen(
    overview: DailyOverview,
    selectedDateKey: String,
    userFirstName: String?,
    onSelectDate: (String) -> Unit,
    onToggleSingle: (Habit) -> Unit,
    onIncrement: (Habit) -> Unit,
    onDecrement: (Habit) -> Unit,
    onEditHabit: (Habit) -> Unit,
    onAddHabit: () -> Unit,
    onLoadStarters: () -> Unit,
    onSaveReflection: (MoodLevel, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val weekDays = remember { DateUtils.lastNDaysKeys(7) }
    val activeHabits = overview.activeHabits
    val completedCount = overview.completedCountForDate(selectedDateKey)
    val totalCount = activeHabits.size
    val progress = overview.completionRatioForDate(selectedDateKey)
    val grouped = remember(activeHabits) {
        activeHabits.groupBy { it.parsedTimeOfDay }.toSortedMap(compareBy { it.sortOrder })
    }
    val greeting = remember { DateUtils.greetingForHour() }
    val reflection = overview.reflectionFor(selectedDateKey)

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Greeting Header
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = DateUtils.readableLabel(selectedDateKey),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (!userFirstName.isNullOrBlank()) "$greeting, $userFirstName" else greeting,
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // 7-day interactive date strip
            item(key = "date_strip") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(weekDays, key = { it }) { dateKey ->
                        val isSelected = dateKey == selectedDateKey
                        val dayRatio = overview.completionRatioForDate(dateKey)
                        DateChipItem(
                            dateKey = dateKey,
                            isSelected = isSelected,
                            completionRatio = dayRatio,
                            hasHabits = totalCount > 0,
                            onClick = { onSelectDate(dateKey) },
                        )
                    }
                }
            }

            // Botanical hero progress card
            item(key = "hero_progress") {
                DailyProgressHeroCard(
                    completedCount = completedCount,
                    totalCount = totalCount,
                    progress = progress,
                    bestStreak = overview.bestStreakAcrossHabits,
                )
            }

            // Empty state vs grouped habit list
            if (activeHabits.isEmpty()) {
                item(key = "empty_state") {
                    EmptyHabitsCard(
                        onAddHabit = onAddHabit,
                        onLoadStarters = onLoadStarters,
                    )
                }
            } else {
                grouped.forEach { (slot, habitsInSlot) ->
                    item(key = "slot_header_${slot.name}") {
                        TimeSlotHeader(slot = slot, count = habitsInSlot.size)
                    }
                    items(habitsInSlot, key = { "habit_${it.id}" }) { habit ->
                        val log = overview.logFor(habit.id, selectedDateKey)
                        HabitCheckRow(
                            habit = habit,
                            log = log,
                            onToggleSingle = { onToggleSingle(habit) },
                            onIncrement = { onIncrement(habit) },
                            onDecrement = { onDecrement(habit) },
                            onClickCard = { onEditHabit(habit) },
                        )
                    }
                }

                // Daily reflection check-in
                item(key = "reflection_card") {
                    DailyReflectionCard(
                        dateKey = selectedDateKey,
                        existing = reflection,
                        onSave = onSaveReflection,
                    )
                }
            }
        }
    }
}

@Composable
private fun DateChipItem(
    dateKey: String,
    isSelected: Boolean,
    completionRatio: Float,
    hasHabits: Boolean,
    onClick: () -> Unit,
) {
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surface,
        label = "dateChipBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurface,
        label = "dateChipInk",
    )
    val dotColor = when {
        !hasHabits -> Color.Transparent
        completionRatio >= 1f -> if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primary
        completionRatio > 0f -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .width(50.dp)
            .testTag("date_chip_$dateKey"),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = DateUtils.shortWeekday(dateKey).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.78f),
                maxLines = 1,
            )
            Text(
                text = DateUtils.dayOfMonthNumber(dateKey),
                style = MaterialTheme.typography.titleMedium,
                color = contentColor,
                fontWeight = FontWeight.Bold,
            )
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }
    }
}

@Composable
private fun DailyProgressHeroCard(
    completedCount: Int,
    totalCount: Int,
    progress: Float,
    bestStreak: Long,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "heroProgress",
    )
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_today_banner)
    } else {
        null
    }
    val allDone = totalCount > 0 && completedCount == totalCount

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = R.drawable.img_today_banner,
                contentDescription = stringResource(R.string.cd_today_banner),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xCC163327),
                                Color(0x66163327),
                            )
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (allDone) stringResource(R.string.today_all_done)
                        else stringResource(R.string.today_daily_progress),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFE7F2EC),
                    )
                    Text(
                        text = if (totalCount == 0) "Ready to begin"
                        else "$completedCount of $totalCount done",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color(0xFFFAF7F0),
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0x33FFFFFF),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = null,
                                tint = Color(0xFFFFC19E),
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Best streak: $bestStreak ${if (bestStreak == 1L) "day" else "days"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFAF7F0),
                            )
                        }
                    }
                }

                // Animated circular progress ring
                Box(
                    modifier = Modifier.size(86.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = 9.dp.toPx()
                        val inset = strokeWidth / 2f
                        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                        drawArc(
                            color = Color.White.copy(alpha = 0.22f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                        )
                        drawArc(
                            color = if (allDone) Color(0xFFFFC19E) else Color(0xFFB5E8CE),
                            startAngle = -90f,
                            sweepAngle = 360f * animatedProgress,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                        )
                    }
                    Text(
                        text = "${(animatedProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFFFAF7F0),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeSlotHeader(slot: TimeOfDaySlot, count: Int) {
    val icon: ImageVector = when (slot) {
        TimeOfDaySlot.MORNING -> Icons.Rounded.WbSunny
        TimeOfDaySlot.AFTERNOON -> Icons.Rounded.WbTwilight
        TimeOfDaySlot.EVENING -> Icons.Rounded.Bedtime
        TimeOfDaySlot.ANYTIME -> Icons.Rounded.AutoAwesome
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = slot.label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "· $count",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HabitCheckRow(
    habit: Habit,
    log: HabitLog?,
    onToggleSingle: () -> Unit,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    onClickCard: () -> Unit,
) {
    val currentCount = log?.countInt ?: 0
    val target = habit.targetInt
    val isDone = log?.completed == true
    val accentColor = habit.parsedColor.color
    val cardBg by animateColorAsState(
        targetValue = if (isDone) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        else MaterialTheme.colorScheme.surface,
        label = "habitCardBg",
    )

    Surface(
        onClick = onClickCard,
        shape = RoundedCornerShape(20.dp),
        color = cardBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (isDone) accentColor.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("habit_row_${habit.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Left color bar indicator
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(40.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(accentColor),
            )

            // Habit details
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = habit.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val unitSuffix = habit.unit.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
                    Text(
                        text = if (target > 1) "$currentCount / $target$unitSuffix"
                        else habit.parsedCategory.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (habit.currentStreak > 0L) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "${habit.currentStreak}d",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
                if (!habit.reminderNote.isNullOrBlank()) {
                    Text(
                        text = habit.reminderNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Right control: stepper for multi-count habits, check circle for single-count
            if (target > 1) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onDecrement,
                        enabled = currentCount > 0,
                        modifier = Modifier.testTag("habit_dec_${habit.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = stringResource(R.string.cd_decrement_progress),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Surface(
                        onClick = onIncrement,
                        shape = CircleShape,
                        color = if (isDone) accentColor else accentColor.copy(alpha = 0.14f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(38.dp)
                            .testTag("habit_inc_${habit.id}"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isDone) Icons.Rounded.Check else Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.cd_increment_progress),
                                tint = if (isDone) Color.White else accentColor,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            } else {
                val circleColor by animateColorAsState(
                    targetValue = if (isDone) accentColor else Color.Transparent,
                    label = "checkCircleBg",
                )
                Surface(
                    onClick = onToggleSingle,
                    shape = CircleShape,
                    color = circleColor,
                    border = if (isDone) null else BorderStroke(2.dp, accentColor.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(32.dp)
                        .testTag("habit_toggle_${habit.id}"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isDone) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = stringResource(R.string.cd_toggle_complete),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyHabitsCard(
    onAddHabit: () -> Unit,
    onLoadStarters: () -> Unit,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_habits)
    } else {
        null
    }
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = R.drawable.img_empty_habits,
                contentDescription = stringResource(R.string.cd_empty_sprout),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(150.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(24.dp)),
            )
            Text(
                text = stringResource(R.string.today_empty_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.today_empty_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onAddHabit,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("empty_add_habit_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.action_add_habit))
            }
            OutlinedButton(
                onClick = onLoadStarters,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("load_starter_habits_button"),
            ) {
                Text(stringResource(R.string.action_load_starters))
            }
        }
    }
}

@Composable
private fun DailyReflectionCard(
    dateKey: String,
    existing: DailyReflection?,
    onSave: (MoodLevel, String) -> Unit,
) {
    var selectedMood by remember(dateKey, existing?.mood) {
        mutableStateOf(existing?.parsedMood ?: MoodLevel.GOOD)
    }
    var winText by remember(dateKey, existing?.winText) {
        mutableStateOf(existing?.winText.orEmpty())
    }
    var expanded by remember(dateKey) { mutableStateOf(existing != null) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.today_checkin_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = existing?.let { "Mood: ${it.parsedMood.label}" }
                            ?: "Pause and log one small win",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = if (expanded) "Hide" else "Check in",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(MoodLevel.entries) { mood ->
                            FilterChip(
                                selected = selectedMood == mood,
                                onClick = { selectedMood = mood },
                                label = { Text(mood.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                                modifier = Modifier.testTag("mood_chip_${mood.name.lowercase()}"),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = winText,
                        onValueChange = { if (it.length <= 280) winText = it },
                        placeholder = { Text(stringResource(R.string.today_checkin_hint)) },
                        singleLine = false,
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reflection_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Button(
                            onClick = { onSave(selectedMood, winText) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("save_reflection_button"),
                        ) {
                            Text(stringResource(R.string.action_save))
                        }
                    }
                }
            }
        }
    }
}
