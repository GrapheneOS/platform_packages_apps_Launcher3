/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.launcher3.taskbar.customization

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Insets
import android.graphics.Rect
import android.util.AttributeSet
import android.util.Size
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.annotation.DimenRes
import androidx.annotation.DrawableRes
import androidx.annotation.VisibleForTesting
import com.android.launcher3.R
import com.android.launcher3.taskbar.TaskbarActivityContext
import com.android.launcher3.taskbar.TaskbarViewCallbacks
import com.android.launcher3.util.Executors.getTaskbarUiThread
import com.android.launcher3.views.ActivityContext
import com.android.launcher3.views.IconButtonView
import com.android.quickstep.DeviceConfigWrapper
import com.android.quickstep.util.ContextualSearchStateManager
import com.android.wm.shell.Flags

/** Taskbar all apps button container for customizable taskbar. */
class TaskbarAllAppsButtonContainer
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) :
    IconButtonView(context, attrs), TaskbarContainer {

    private val activityContext: TaskbarActivityContext = ActivityContext.lookupContext(context)
    private var allAppsTouchTriggered = false
    private var allAppsTouchRunnable: Runnable? = null
    private var allAppsButtonTouchDelayMs: Long = ViewConfiguration.getLongPressTimeout().toLong()
    private var isTaskbarInMinimalState = false
    private lateinit var taskbarViewCallbacks: TaskbarViewCallbacks
    private var isAppsViewActive = false

    override val minimumIconsToShowWithOverflow: Int = 1

    override val isGroupIconContainer: Boolean = false

    override var itemCount = 1

    override var shownItemCount = 1

    override val spaceNeeded: Int
        get() {
            return taskbarIconViewSize.width
        }

    override val taskbarIconViewSize: Size by lazy {
        val width = activityContext.taskbarSpecsEvaluator.taskbarAllAppsButtonWidth.toInt()
        val height = activityContext.taskbarSpecsEvaluator.taskbarAllAppsButtonHeight.toInt()
        Size(width, height)
    }

    override val taskbarIconViewPadding: Insets by lazy {
        val iconWidth =
            activityContext.taskbarSpecsEvaluator.taskbarAllAppsButtonIconViewWidth.toInt()
        val iconHeight =
            activityContext.taskbarSpecsEvaluator.taskbarAllAppsButtonIconViewHeight.toInt()
        val leftRight = (taskbarIconViewSize.width - iconWidth) / 2
        val topDown = (taskbarIconViewSize.height - iconHeight) / 2
        Insets.of(leftRight, topDown, leftRight, topDown)
    }

    init {
        contentDescription = context.getString(R.string.all_apps_button_label)
        setUpIcon()
    }

    @SuppressLint("UseCompatLoadingForDrawables")
    private fun setUpIcon() {
        val shouldUseTransientBg =
            activityContext.taskbarFeatureEvaluator.isTransient ||
                activityContext.taskbarFeatureEvaluator.supportsTransitionToTransientTaskbar
        background =
            resources.getDrawable(
                if (shouldUseTransientBg) {
                    R.drawable.transient_taskbar_all_apps_button_background
                } else {
                    R.drawable.taskbar_all_apps_button_background
                },
                context.theme,
            )

        val taskbarBackgroundPadding = Rect()
        background.getPadding(taskbarBackgroundPadding)
        val paddingOffsetX = (taskbarBackgroundPadding.left - taskbarBackgroundPadding.right) / 2
        val paddingOffsetY = (taskbarBackgroundPadding.top - taskbarBackgroundPadding.bottom) / 2
        setPadding(
            (taskbarIconViewPadding.left + paddingOffsetX).coerceAtLeast(0),
            (taskbarIconViewPadding.top + paddingOffsetY).coerceAtLeast(0),
            (taskbarIconViewPadding.right - paddingOffsetX).coerceAtLeast(0),
            (taskbarIconViewPadding.bottom - paddingOffsetY).coerceAtLeast(0),
        )

        val drawable =
            resources.getDrawable(
                getAllAppsButton(activityContext.taskbarFeatureEvaluator.isTransient),
                context.theme,
            )
        setIconDrawable(drawable)
        icon.setBounds(
            0,
            0,
            activityContext.taskbarSpecsEvaluator.taskbarAllAppsButtonIconViewWidth.toInt(),
            activityContext.taskbarSpecsEvaluator.taskbarAllAppsButtonIconViewHeight.toInt(),
        )
        // Call updateIcon to apply the icon's updated bounds.
        updateIcon(icon)
        width = taskbarIconViewSize.width
        height = taskbarIconViewSize.height
        updateColors()
    }

    @SuppressLint("ClickableViewAccessibility")
    fun setUpCallbacks(callbacks: TaskbarViewCallbacks) {
        taskbarViewCallbacks = callbacks
        setOnClickListener(this::onAllAppsButtonClick)
        setOnLongClickListener(this::onAllAppsButtonLongClick)
        setOnTouchListener(this::onAllAppsButtonTouch)
        isHapticFeedbackEnabled =
            taskbarViewCallbacks.isAllAppsButtonHapticFeedbackEnabled(mContext)
        allAppsTouchRunnable = Runnable {
            taskbarViewCallbacks.triggerAllAppsButtonLongClick()
            allAppsTouchTriggered = true
        }
        val contextualSearchStateManager = ContextualSearchStateManager.INSTANCE[mContext]
        if (
            DeviceConfigWrapper.get().customLpaaThresholds &&
                contextualSearchStateManager.lpnhDurationMillis.isPresent
        ) {
            allAppsButtonTouchDelayMs = contextualSearchStateManager.lpnhDurationMillis.get()
        }
        isAppsViewActive = activityContext.controllers?.taskbarAllAppsController?.isOpen ?: false
        updateColors()
    }

    @DrawableRes
    private fun getAllAppsButton(isTransientTaskbar: Boolean): Int {
        if (Flags.enableGsf()) {
            return getAllAppsButtonForExpressiveTheme()
        }
        val shouldSelectTransientIcon =
            isTransientTaskbar ||
                activityContext.taskbarFeatureEvaluator.supportsTransitionToTransientTaskbar
        return if (shouldSelectTransientIcon) R.drawable.ic_transient_taskbar_all_apps_search_button
        else R.drawable.ic_taskbar_all_apps_search_button
    }

    @DrawableRes
    private fun getAllAppsButtonForExpressiveTheme(): Int {
        return if (isTaskbarInMinimalState) {
            R.drawable.ic_taskbar_minimal_state_all_apps_search_button_expressive_theme
        } else {
            R.drawable.ic_taskbar_all_apps_search_button_expressive_theme
        }
    }

    @DimenRes
    fun getAllAppsButtonTranslationXOffset(isTransientTaskbar: Boolean): Int {
        if (Flags.enableGsf()) {
            return R.dimen.taskbar_all_apps_search_button_translation_x_offset_for_expressive_theme
        }
        return if (isTransientTaskbar) {
            R.dimen.transient_taskbar_all_apps_button_translation_x_offset
        } else {
            R.dimen.taskbar_all_apps_search_button_translation_x_offset
        }
    }

    /** Taskbar minimal state is that taskbar does not host anything other than all apps button. */
    fun updateTaskbarMinimalState(isInMinimalState: Boolean) {
        if (isTaskbarInMinimalState != isInMinimalState) {
            isTaskbarInMinimalState = isInMinimalState
            setUpIcon()
        }
    }

    private fun onAllAppsButtonTouch(view: View, ev: MotionEvent): Boolean {
        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                allAppsTouchTriggered = false
                getTaskbarUiThread()
                    .handler
                    .postDelayed(allAppsTouchRunnable!!, allAppsButtonTouchDelayMs)
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> cancelAllAppsButtonTouch()
        }
        return false
    }

    private fun cancelAllAppsButtonTouch() {
        getTaskbarUiThread().handler.removeCallbacks(allAppsTouchRunnable!!)
        // ACTION_UP is first triggered, then click listener / long-click listener is triggered on
        // the next frame, so we need to post twice and delay the reset.
        this.post { this.post { allAppsTouchTriggered = false } }
    }

    private fun onAllAppsButtonClick(view: View) {
        if (!allAppsTouchTriggered) {
            taskbarViewCallbacks.triggerAllAppsButtonClick(view)
        }
    }

    // Handle long click from Switch Access and Voice Access
    private fun onAllAppsButtonLongClick(view: View): Boolean {
        if (
            !getTaskbarUiThread().handler.hasCallbacks(allAppsTouchRunnable!!) &&
                !allAppsTouchTriggered
        ) {
            taskbarViewCallbacks.triggerAllAppsButtonLongClick()
        }
        return true
    }

    fun setAppsViewActive(active: Boolean) {
        if (isAppsViewActive != active) {
            isAppsViewActive = active
            updateColors()
        }
    }

    @VisibleForTesting fun isAppsViewActiveForTesting(): Boolean = isAppsViewActive

    private fun updateColors() {
        val (bgTint, fgTint) =
            if (isAppsViewActive) {
                R.color.taskbar_all_apps_button_background_tint_active to
                    R.color.taskbar_all_apps_button_icon_tint_active
            } else {
                R.color.taskbar_all_apps_button_background_tint_inactive to
                    R.color.taskbar_all_apps_button_icon_tint_inactive
            }

        backgroundTintList = context.getColorStateList(bgTint)
        setForegroundTint(context.getColor(fgTint))
    }
}
