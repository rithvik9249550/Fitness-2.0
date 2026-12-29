package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.signOut
import com.example.data.Habit
import com.example.data.HabitRepository
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    TODAY("today", R.string.nav_today, Icons.Rounded.Today, Icons.Outlined.Today),
    HABITS("habits", R.string.nav_habits, Icons.Rounded.Checklist, Icons.Outlined.Checklist),
    COACH("coach", R.string.nav_coach, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    INSIGHTS("insights", R.string.nav_insights, Icons.Rounded.AutoGraph, Icons.Outlined.AutoGraph),
    PROFILE("profile", R.string.nav_profile, Icons.Rounded.Person, Icons.Outlined.Person),
}

@Composable
fun BetterEverydayApp(user: FirebaseUser) {
    val currentUserId = user.uid
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MainViewModel(HabitRepository(db), currentUserId)
            }
        },
    )

    val coachViewModel: CoachViewModel = viewModel(
        key = "coach_$currentUserId",
        factory = viewModelFactory {
            initializer { CoachViewModel() }
        },
    )

    val overviewState by viewModel.overviewState.collectAsStateWithLifecycle()
    val selectedDateKey by viewModel.selectedDateKey.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val adviceState by coachViewModel.adviceState.collectAsStateWithLifecycle()
    val suggestionsState by coachViewModel.suggestionsState.collectAsStateWithLifecycle()
    val addedTitles by coachViewModel.addedTitles.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.TODAY) }
    var showEditorSheet by remember { mutableStateOf(false) }
    var editingHabit by remember { mutableStateOf<Habit?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Back gesture from secondary tabs returns to Today
    BackHandler(enabled = currentTab != AppTab.TODAY) {
        currentTab = AppTab.TODAY
    }

    val userFirstName = remember(user.displayName) {
        user.displayName?.trim()?.substringBefore(' ')?.takeIf { it.isNotBlank() }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                if (currentTab == AppTab.TODAY || currentTab == AppTab.HABITS) {
                    FloatingActionButton(
                        onClick = {
                            editingHabit = null
                            showEditorSheet = true
                        },
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.testTag("fab_add_habit"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.action_add_habit),
                        )
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag("nav_${tab.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag("rail_${tab.route}"),
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (val state = overviewState) {
                        is UiState.Loading -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(36.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }

                        is UiState.Error -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "Unable to sync habits",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                        }

                        is UiState.Success -> {
                            val overview = state.data
                            when (currentTab) {
                                AppTab.TODAY -> TodayScreen(
                                    overview = overview,
                                    selectedDateKey = selectedDateKey,
                                    userFirstName = userFirstName,
                                    onSelectDate = viewModel::selectDate,
                                    onToggleSingle = { habit ->
                                        viewModel.toggleSingleHabit(
                                            habit = habit,
                                            dateKey = selectedDateKey,
                                            existingLogs = overview.logsForHabit(habit.id),
                                        )
                                    },
                                    onIncrement = { habit ->
                                        viewModel.incrementHabit(
                                            habit = habit,
                                            dateKey = selectedDateKey,
                                            existingLogs = overview.logsForHabit(habit.id),
                                        )
                                    },
                                    onDecrement = { habit ->
                                        viewModel.decrementHabit(
                                            habit = habit,
                                            dateKey = selectedDateKey,
                                            existingLogs = overview.logsForHabit(habit.id),
                                        )
                                    },
                                    onEditHabit = { habit ->
                                        editingHabit = habit
                                        showEditorSheet = true
                                    },
                                    onAddHabit = {
                                        editingHabit = null
                                        showEditorSheet = true
                                    },
                                    onLoadStarters = viewModel::addStarterHabits,
                                    onSaveReflection = { mood, text ->
                                        viewModel.saveReflection(selectedDateKey, mood, text)
                                    },
                                )

                                AppTab.HABITS -> HabitsScreen(
                                    overview = overview,
                                    onEditHabit = { habit ->
                                        editingHabit = habit
                                        showEditorSheet = true
                                    },
                                    onArchiveToggle = viewModel::setHabitArchived,
                                    onDeleteHabit = viewModel::deleteHabit,
                                )

                                AppTab.COACH -> CoachScreen(
                                    overview = overview,
                                    selectedDateKey = selectedDateKey,
                                    adviceState = adviceState,
                                    suggestionsState = suggestionsState,
                                    addedTitles = addedTitles,
                                    onAskCoach = { prompt ->
                                        coachViewModel.askCoach(prompt, overview, selectedDateKey)
                                    },
                                    onGenerateSuggestions = { goal ->
                                        coachViewModel.generateHabitSuggestions(
                                            focusGoal = goal,
                                            overview = overview,
                                            selectedDateKey = selectedDateKey,
                                        )
                                    },
                                    onAddSuggestedHabit = { draft ->
                                        viewModel.addHabit(draft) { success ->
                                            if (success) {
                                                coachViewModel.markSuggestionAdded(draft.title)
                                            }
                                        }
                                    },
                                )

                                AppTab.INSIGHTS -> InsightsScreen(overview = overview)

                                AppTab.PROFILE -> ProfileScreen(
                                    user = user,
                                    overview = overview,
                                    onSignOut = {
                                        signOut(
                                            credentialManager = credentialManager,
                                            scope = scope,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditorSheet) {
        HabitEditorSheet(
            editingHabit = editingHabit,
            isBusy = isBusy,
            onDismiss = {
                showEditorSheet = false
                editingHabit = null
            },
            onSave = { draft ->
                val target = editingHabit
                if (target == null) {
                    viewModel.addHabit(draft) { success ->
                        if (success) {
                            showEditorSheet = false
                        }
                    }
                } else {
                    viewModel.updateHabit(
                        habitId = target.id,
                        draft = draft,
                        archived = target.archived,
                    ) { success ->
                        if (success) {
                            showEditorSheet = false
                            editingHabit = null
                        }
                    }
                }
            },
        )
    }
}
