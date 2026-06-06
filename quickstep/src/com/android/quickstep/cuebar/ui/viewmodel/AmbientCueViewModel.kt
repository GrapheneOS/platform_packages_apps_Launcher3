/*
 * Copyright (C) 2025 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.quickstep.cuebar.ui.viewmodel

import android.app.ActivityTaskManager
import android.os.SystemClock
import android.service.personalcontext.insight.ContextInsight
import android.service.personalcontext.insight.interaction.InsightEvent
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toComposeRect
import com.android.cuebar.data.ActionModel
import com.android.cuebar.data.AmbientCueActions
import com.android.cuebar.logger.AceLoggingContext
import com.android.cuebar.logger.AmbientCueAceLogger
import com.android.cuebar.logger.AmbientCueLogger
import com.android.cuebar.ui.viewmodel.ActionType
import com.android.cuebar.ui.viewmodel.ActionViewModel
import com.android.cuebar.ui.viewmodel.IconViewModel
import com.android.cuebar.ui.viewmodel.PillStyleViewModel
import com.android.launcher3.Flags.enableCueBarDesktopFormFactor
import com.android.launcher3.LauncherPrefChangeListener
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.concurrent.annotations.Ui
import com.android.launcher3.util.OnboardingPrefs.AMBIENT_CUE_FIRST_TIME_SHOWN_AT
import com.android.launcher3.util.OnboardingPrefs.AMBIENT_CUE_LONG_PRESS_SEEN
import com.android.launcher3.util.SafeCloseable
import com.android.launcher3.widgetpicker.ui.ViewModel
import com.android.quickstep.cuebar.domain.interactor.AmbientCueInteractor
import com.android.systemui.shared.Flags.cueBarAceMigration
import com.android.systemui.shared.Flags.enableSage
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import java.io.PrintWriter
import java.util.concurrent.Executor
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AmbientCueViewModel
@AssistedInject
constructor(
    private val ambientCueInteractor: AmbientCueInteractor,
    private val launcherPrefs: LauncherPrefs,
    private val ambientCueLogger: AmbientCueLogger,
    private val ambientCueAceLogger: AmbientCueAceLogger,
    private val isDesktopFormFactor: Boolean,
    private val scope: CoroutineScope,
    @Ui private val uiExecutor: Executor,
) : ViewModel {
    var isVisible: Boolean by mutableStateOf(false)
        private set

    var isExpanded: Boolean by mutableStateOf(false)
        private set

    var showFirstTimeEducation: Boolean by mutableStateOf(false)
        private set

    var showLongPressEducation: Boolean by mutableStateOf(false)
        private set

    var pillStyle: PillStyleViewModel by mutableStateOf(PillStyleViewModel.Uninitialized)
        private set

    /** Indicates if the cuebar is currently fading out due to an egress (paste) event. */
    var isFadingForEgress: Boolean by mutableStateOf(false)
        private set

    // Hold the IME-filtered actions for the UI
    var actions: List<ActionViewModel> by mutableStateOf(emptyList())
        private set

    // Helper to find the rich card in the list of actions
    private val richCardAction: ActionViewModel?
        get() = actions.find { it.actionType == ActionType.RICH_CARD }

    // Internally hold the latest incoming actions
    private var currentUnfilteredActions: List<ActionModel> = emptyList()

    private var pendingUnfilteredActions: AmbientCueActions? = null

    // Caches the [AceLoggingContext] associated with the currently active
    // [currentUnfilteredActions].
    private var currentSessionContext: AceLoggingContext? = null

    var targetTaskId: Int by mutableIntStateOf(INVALID_TASK_ID)
        private set

    var onVisibilityChanged: (Boolean) -> Unit = {}
    private var isSessionStarted = false

    private val prefListener = LauncherPrefChangeListener { key ->
        if (
            key == AMBIENT_CUE_FIRST_TIME_SHOWN_AT.sharedPrefKey ||
                key == AMBIENT_CUE_LONG_PRESS_SEEN.sharedPrefKey
        ) {
            recalculateStates()
        }
    }

    override suspend fun onInit() {
        recalculateStates()
    }

    fun expand() {
        if (!isExpanded) {
            isExpanded = true
            disableFirstTimeHint()
        }
    }

    fun collapse() {
        if (isExpanded) {
            isExpanded = false
            disableLongPressHint()
        }
    }

    fun onCollapseAnimationCompleted() {
        pendingUnfilteredActions?.let { pending ->
            if (pending.actions.isNotEmpty()) {
                scope.launch {
                    delay(PENDING_ACTIONS_DELAY_MS)
                    pendingUnfilteredActions?.let { latestPending ->
                        if (latestPending.actions.isNotEmpty()) {
                            onUnfilteredActionsChange(latestPending)
                            pendingUnfilteredActions = null
                        }
                    }
                }
            }
        }
    }

    /**
     * Closes the ambient cue, treating it as a user-initiated close action. This deactivates the
     * cue, collapses it, suppresses future first-time education hints, and logs the close event.
     */
    fun close() {
        hide()
        disableFirstTimeHint()
        ambientCueLogger.setClickedCloseButtonStatus()
        ambientCueInteractor.reportCloseEvent(currentSessionContext)
        currentSessionContext = null
    }

    /**
     * Hides the ambient cue internally without treating it as a user close action. This deactivates
     * the cue and collapses it, but does not log a close event or affect onboarding hints.
     */
    private fun hide() {
        ambientCueInteractor.setDeactivated(true)
        isExpanded = false
        pendingUnfilteredActions = null
    }

    fun onInsightEgressed(insight: ContextInsight) {
        val loggingContext = currentSessionContext
        // Trigger fade out of AmbientCueContainer
        isFadingForEgress = true
        scope.launch {
            delay(INSIGHT_EGRESS_DELAY_MS)
            withContext(uiExecutor.asCoroutineDispatcher()) {
                ambientCueInteractor.onInsightEgressed(insight, loggingContext)
            }
        }
    }

    private val listeners = mutableListOf<SafeCloseable>()
    private var deactivateCueBarJob: Job? = null
    private var actionUpdateJob: Job? = null
    private var pendingClickJob: Job? = null

    fun onPillLongClick() {
        pendingClickJob?.cancel()
        val oneTapAction = actions.firstOrNull { it.oneTapEnabled }
        if (actions.size == 1 && oneTapAction != null) {
            pendingClickJob =
                scope.launch {
                    withContext(uiExecutor.asCoroutineDispatcher()) {
                        oneTapAction.onPerformSecondaryAction()
                    }
                }
        } else {
            richCardAction?.onPerformSecondaryAction?.let { secondaryAction ->
                pendingClickJob =
                    scope.launch {
                        withContext(uiExecutor.asCoroutineDispatcher()) { secondaryAction() }
                    }
            }
        }
    }

    fun onPillClicked(oneTapEnabled: Boolean = false) {
        pendingClickJob?.cancel()
        val currentRichCardAction = richCardAction
        when {
            oneTapEnabled && actions.size == 1 && actions[0].oneTapEnabled -> {
                pendingClickJob =
                    scope.launch {
                        delay(actions[0].oneTapDelayMs)
                        withContext(uiExecutor.asCoroutineDispatcher()) {
                            actions[0].onPerformAction()
                        }
                    }
            }
            currentRichCardAction != null -> {
                pendingClickJob =
                    scope.launch {
                        withContext(uiExecutor.asCoroutineDispatcher()) {
                            currentRichCardAction.onExpand()
                        }
                    }
                expand()
            }
            else -> expand()
        }
    }

    fun cancelClick() {
        pendingClickJob?.cancel()
    }

    init {
        if (cueBarAceMigration()) {
            registerListeners()
        }
    }

    private fun registerListeners() {
        // Recalculate everything whenever any of the source states change.
        listeners.add(ambientCueInteractor.isImeVisible.forEach(uiExecutor) { recalculateStates() })
        listeners.add(
            ambientCueInteractor.isOccludedBySystemUi.forEach(uiExecutor) { recalculateStates() }
        )
        listeners.add(
            ambientCueInteractor.isDeactivated.forEach(uiExecutor) { recalculateStates() }
        )
        listeners.add(
            ambientCueInteractor.isAmbientCueEnabled.forEach(uiExecutor) { recalculateStates() }
        )
        listeners.add(ambientCueInteractor.isGestureNav.forEach(uiExecutor) { recalculateStates() })
        listeners.add(
            ambientCueInteractor.isTaskBarVisible.forEach(uiExecutor) { recalculateStates() }
        )
        listeners.add(
            ambientCueInteractor.recentsButtonPosition.forEach(uiExecutor) { recalculateStates() }
        )
        listeners.add(
            ambientCueInteractor.globallyFocusedTaskId.forEach(uiExecutor) { recalculateStates() }
        )
        // Handles actions separately for debouncing empty lists and updating the internal state.
        listeners.add(ambientCueInteractor.actions.forEach(uiExecutor, ::onUnfilteredActionsChange))
        launcherPrefs.addListener(prefListener, AMBIENT_CUE_FIRST_TIME_SHOWN_AT)
        launcherPrefs.addListener(prefListener, AMBIENT_CUE_LONG_PRESS_SEEN)
    }

    private fun recalculateStates() {
        if (!cueBarAceMigration()) {
            return
        }
        val oldVisibility = isVisible
        val globallyFocusedTaskId = ambientCueInteractor.globallyFocusedTaskId.value
        val isRootAttached =
            ambientCueInteractor.isTestMode.value ||
                currentUnfilteredActions.isNotEmpty() &&
                    ambientCueInteractor.isAmbientCueEnabled.value &&
                    !ambientCueInteractor.isDeactivated.value &&
                    globallyFocusedTaskId == targetTaskId
        if (isRootAttached && !isSessionStarted) {
            isSessionStarted = true
            var maCount = 0
            var mrCount = 0
            val packageName = ambientCueInteractor.frontTaskPackageName.value
            currentUnfilteredActions.forEach { action ->
                when (action.actionType) {
                    "ma" -> maCount++
                    "mr" -> mrCount++
                    else -> {}
                }
            }
            ambientCueLogger.setPackageName(packageName)
            ambientCueLogger.setAmbientCueDisplayStatus(maCount, mrCount)
            currentSessionContext?.let { ctx ->
                ambientCueAceLogger.reportInsightEvent(
                    InsightEvent.EVENT_SHOW,
                    ctx.publishedInsight,
                    ctx.token,
                )
            }
        } else if (!isRootAttached && isSessionStarted) {
            if (globallyFocusedTaskId != targetTaskId) {
                ambientCueLogger.setLoseFocusMillis()
            }
            ambientCueLogger.flushAmbientCueEventReported()
            ambientCueLogger.clear()
            isSessionStarted = false
            currentSessionContext?.let { ctx ->
                ambientCueAceLogger.reportInsightEvent(
                    InsightEvent.EVENT_HIDE,
                    ctx.publishedInsight,
                    ctx.token,
                )
            }
        }
        val isGestureNav = ambientCueInteractor.isGestureNav.value
        val isTaskBarVisible = ambientCueInteractor.isTaskBarVisible.value
        pillStyle =
            when {
                enableCueBarDesktopFormFactor() && isDesktopFormFactor ->
                    PillStyleViewModel.DesktopPillStyle
                isGestureNav && !isTaskBarVisible -> PillStyleViewModel.NavBarPillStyle
                else -> {
                    val position =
                        if (isGestureNav) null else ambientCueInteractor.recentsButtonPosition.value
                    PillStyleViewModel.ShortPillStyle(position?.toComposeRect())
                }
            }
        // Handle timeout activation
        if (isRootAttached) {
            if (isExpanded) {
                cancelDeactivation()
            } else {
                scope.launch { delayAndDeactivateCueBar() }
            }
        } else {
            cancelDeactivation()
        }

        val firstTimeShown = launcherPrefs.get(AMBIENT_CUE_FIRST_TIME_SHOWN_AT)
        showFirstTimeEducation = firstTimeShown == -1L

        val shouldShowLongPress = launcherPrefs.get(AMBIENT_CUE_LONG_PRESS_SEEN)
        val firstTimeSeenAtMs =
            (if (firstTimeShown == -1L) SystemClock.elapsedRealtime() else firstTimeShown)
                .milliseconds
        showLongPressEducation =
            firstTimeSeenAtMs + ONBOARDING_DELAY < System.currentTimeMillis().milliseconds &&
                shouldShowLongPress

        updateActionViewModelList()

        isVisible =
            isRootAttached &&
                !ambientCueInteractor.isOccludedBySystemUi.value &&
                actions.isNotEmpty()

        if (!isVisible && isExpanded) {
            collapse()
        }

        if (oldVisibility != isVisible) {
            if (isVisible) {
                isFadingForEgress = false
            }
            onVisibilityChanged(isVisible)
        }
    }

    /**
     * Callback function invoked when the unfiltered [AmbientCueActions] bundle changes in the
     * [AmbientCueInteractor].
     *
     * This function updates the internal [currentUnfilteredActions] state and caches the associated
     * [AceLoggingContext] in [currentSessionContext] to guarantee robust session-level logging. To
     * prevent UI flickering, it debounces updates if the incoming actions list is empty. Non-empty
     * lists trigger an immediate state update and recalculation.
     *
     * @param actionsBundle The new [AmbientCueActions] bundle containing the actions list and
     *   logging context.
     */
    fun onUnfilteredActionsChange(actionsBundle: AmbientCueActions) {
        val newActions = actionsBundle.actions
        Log.d(TAG, "onUnfilteredActionsChange: $actionsBundle")

        if (enableSage() && isExpanded && !isFadingForEgress) {
            Log.d(TAG, "Ignoring new actions while expanded")
            pendingUnfilteredActions = actionsBundle
            return
        }

        val updateState = {
            currentUnfilteredActions = newActions
            currentSessionContext = actionsBundle.loggingContext
            targetTaskId =
                if (currentUnfilteredActions.isNotEmpty()) {
                    currentUnfilteredActions[0].taskId
                } else {
                    INVALID_TASK_ID
                }
            recalculateStates()
        }

        // Cancel any pending debounced (empty) action job
        actionUpdateJob?.cancel()
        if (newActions.isEmpty()) {
            // If the list is empty, DEBOUNCE it.
            // We only launch a coroutine if we need to delay.
            actionUpdateJob =
                scope.launch { // Use BG scope for delay
                    delay(ACTIONS_DEBOUNCE_MS)
                    withContext(uiExecutor.asCoroutineDispatcher()) {
                        Log.d(TAG, "Debounced empty action: updating state")
                        updateState()
                    }
                }
        } else {
            // If the list is NOT empty, update state IMMEDIATELY.
            // No coroutine needed, we are already on the main thread.
            updateState()
        }
    }

    /**
     * Updates the [actions] list, which is used by the UI.
     *
     * This method filters the [currentUnfilteredActions] based on IME visibility (Input Method
     * Editor, i.e., the on-screen keyboard). Actions not enabled with IME visible are removed when
     * the IME is shown.
     */
    private fun updateActionViewModelList() {
        val isImeVisible = ambientCueInteractor.isImeVisible.value
        val filteredActions =
            if (isImeVisible) {
                currentUnfilteredActions.filter { it.isEnabledWithImeVisible }
            } else {
                currentUnfilteredActions
            }

        actions =
            filteredActions
                .map { action ->
                    ActionViewModel(
                        icon =
                            IconViewModel(
                                large = action.icon.large,
                                small = action.icon.small,
                                iconId = action.icon.iconId,
                                repeatCount = 0,
                            ),
                        label = action.label,
                        attribution = action.attribution,
                        onExpand = { action.onPerformAction() },
                        onPerformAction = {
                            action.onPerformAction()
                            collapse()
                        },
                        onPerformSecondaryAction = {
                            action.onPerformSecondaryAction()
                            hide()
                            launcherPrefs.put(AMBIENT_CUE_LONG_PRESS_SEEN, false)
                        },
                        actionType =
                            when (action.actionType) {
                                "ma" -> ActionType.MA
                                "mr" -> ActionType.MR
                                "richcard" -> ActionType.RICH_CARD
                                else -> ActionType.Unknown
                            },
                        oneTapEnabled = action.oneTapEnabled,
                        oneTapDelayMs = action.oneTapDelayMs,
                        richCardContextHint = action.richCardContextHint,
                    )
                }
                .toList()
    }

    fun cancelDeactivation() {
        deactivateCueBarJob?.cancel()
    }

    suspend fun delayAndDeactivateCueBar() {
        deactivateCueBarJob?.cancel()
        deactivateCueBarJob =
            scope.launch {
                delay(ambientCueInteractor.ambientCueTimeoutMs.value.milliseconds)
                ambientCueInteractor.setDeactivated(true)
                Log.i(TAG, "Cuebar deactivated due to timeout")
                ambientCueLogger.setReachedTimeoutStatus()
            }
    }

    fun activate() {
        // Initial calculation when the viewmodel becomes active
        recalculateStates()
    }

    fun deactivate() {
        listeners.forEach { it.close() }
        listeners.clear()
        cancelDeactivation()
        actionUpdateJob?.cancel()
        onVisibilityChanged = {}
    }

    fun disableFirstTimeHint() {
        if (showFirstTimeEducation) {
            Log.i(TAG, "Suppressing first time tooltip")
            launcherPrefs.put(AMBIENT_CUE_FIRST_TIME_SHOWN_AT, SystemClock.elapsedRealtime())
            // Trigger a recalculation to update the education state immediately
            recalculateStates()
        }
    }

    private fun disableLongPressHint() {
        if (showLongPressEducation) {
            Log.i(TAG, "Suppressing long press tooltip")
            launcherPrefs.put(AMBIENT_CUE_LONG_PRESS_SEEN, false)
            // Trigger a recalculation to update the education state immediately
            recalculateStates()
        }
    }

    fun dump(pw: PrintWriter, prefix: String) {
        pw.println("$prefix AmbientCueViewModel:")
        pw.println("$prefix   isVisible: $isVisible")
        pw.println("$prefix   isExpanded: $isExpanded")
        pw.println("$prefix   pillStyle: ${pillStyle::class.simpleName}")
        pw.println("$prefix   actions: ${actions.size} actions")
        pw.println("$prefix   deactivateCueBarJob: $deactivateCueBarJob")
        pw.println("$prefix  targetTaskId: $targetTaskId")
        pw.println(
            "$prefix  frontTaskPackageName(source): ${ambientCueInteractor.frontTaskPackageName.value}"
        )
        pw.println("$prefix  isSessionStarted: $isSessionStarted")
        pw.println("$prefix   isImeVisible(source): ${ambientCueInteractor.isImeVisible.value}")
        pw.println(
            "$prefix   isOccluded(source): ${ambientCueInteractor.isOccludedBySystemUi.value}"
        )
    }

    @AssistedFactory
    interface Factory {
        fun create(): AmbientCueViewModel
    }

    companion object {
        private const val TAG = "LauncherAmbientCueVM"
        private val ONBOARDING_DELAY = 7.days
        @VisibleForTesting const val ACTIONS_DEBOUNCE_MS = 300L
        @VisibleForTesting const val PENDING_ACTIONS_DELAY_MS = 2000L
        @VisibleForTesting const val INSIGHT_EGRESS_DELAY_MS = 200L
        private const val INVALID_TASK_ID = ActivityTaskManager.INVALID_TASK_ID
    }
}
