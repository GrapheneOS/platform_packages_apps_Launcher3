/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.launcher3.taskbar.remoteapps

import android.content.Context
import android.content.Intent
import android.graphics.Insets
import android.util.AttributeSet
import android.util.Size
import com.android.launcher3.Utilities
import com.android.launcher3.Utilities.dpToPx
import com.android.launcher3.taskbar.TaskbarActivityContext
import com.android.launcher3.taskbar.customization.TaskbarContainer
import com.android.launcher3.taskbar.remoteapps.RemoteAppsPackageProvider.Companion.EXTRA_IS_FULL_SCREEN
import com.android.launcher3.views.ActivityContext
import com.android.launcher3.views.IconButtonView

/** Taskbar remote apps button container for customizable taskbar. */
class TaskbarRemoteAppsButtonContainer
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) :
    IconButtonView(context, attrs, defStyleAttr), TaskbarContainer {

    private var packageInfo: RemoteAppsPackageInfo? = null

    private val taskbarActivityContext: TaskbarActivityContext =
        ActivityContext.lookupContext(context)

    override val isGroupIconContainer = false

    override var itemCount = 1

    override val minimumIconsToShowWithOverflow = 1

    override var shownItemCount = 1

    override val taskbarIconViewSize =
        dpToPx(
                taskbarActivityContext.taskbarSpecsEvaluator.taskbarIconTouchSize,
                taskbarActivityContext,
            )
            .let { Size(it, it) }

    override val taskbarIconViewPadding: Insets =
        dpToPx(
                taskbarActivityContext.taskbarSpecsEvaluator.taskbarIconPadding,
                taskbarActivityContext,
            )
            .let { Insets.of(it, it, it, it) }

    override val spaceNeeded: Int
        get() = taskbarIconViewSize.width

    init {
        setOnClickListener {
            togglePanel(fullscreen = !taskbarActivityContext.isTaskbarShowingDesktopTasks)
        }
        setPadding(
            taskbarIconViewPadding.left,
            taskbarIconViewPadding.top,
            taskbarIconViewPadding.right,
            taskbarIconViewPadding.bottom,
        )
        width = spaceNeeded
        height = spaceNeeded
    }

    fun update(packageInfo: RemoteAppsPackageInfo) {
        this.packageInfo = packageInfo
        setIconDrawable(packageInfo.icon.newDrawable(resources, context.theme))
        contentDescription = packageInfo.label
        icon?.isAnimationEnabled = false
        text = ""
    }

    private fun togglePanel(fullscreen: Boolean) {
        val intent = packageInfo?.intent ?: return
        val launchIntent =
            Intent(intent).apply {
                sourceBounds = Utilities.getViewBounds(this@TaskbarRemoteAppsButtonContainer)
                putExtra(EXTRA_IS_FULL_SCREEN, fullscreen)
            }
        context.startActivity(launchIntent)
    }
}
