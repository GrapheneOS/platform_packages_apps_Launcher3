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

import android.util.Log
import com.android.launcher3.AbstractFloatingView.TYPE_REMOTE_APPS_PANEL
import com.android.launcher3.taskbar.TaskbarActivityContext
import com.android.launcher3.taskbar.TaskbarControllers
import com.android.launcher3.taskbar.TaskbarViewController
import com.android.launcher3.util.Executors.getTaskbarUiThread
import com.android.launcher3.util.SafeCloseable
import com.android.launcher3.views.ListenerView
import com.android.systemui.shared.system.ActivityManagerWrapper
import java.util.concurrent.TimeUnit.SECONDS

/** Controller for the remote apps button in the taskbar. */
class TaskbarRemoteAppsController(
    private val activityContext: TaskbarActivityContext,
    private val activityManagerWrapper: ActivityManagerWrapper,
    private val packageProvider: RemoteAppsPackageProvider,
) {
    private lateinit var taskbarControllers: TaskbarControllers
    private lateinit var taskbarViewController: TaskbarViewController
    private var packageAvailabilityListener: SafeCloseable? = null
    private var packageTaskListenerView: ListenerView? = null
    private val mutableIsRemoteAppsPanelClosing = MutableBoolean(false)

    /** Indicates whether the remote apps panel is currently closing. */
    val isRemoteAppsPanelClosing: Boolean
        get() = mutableIsRemoteAppsPanelClosing.value

    fun init(taskbarControllers: TaskbarControllers) {
        this.taskbarControllers = taskbarControllers
        this.taskbarViewController = taskbarControllers.taskbarViewController
        this.packageAvailabilityListener =
            packageProvider.packageInfo.forEach(getTaskbarUiThread()) { packageInfo ->
                Log.d(TAG, "Package available: ${packageInfo != null}")
                mutableIsRemoteAppsPanelClosing.set(false)
                taskbarViewController.updateRemoteAppsButton(packageInfo)
                updatePackageTaskListenerView(packageInfo)
            }
    }

    fun onDestroy() {
        packageAvailabilityListener?.close()
        packageAvailabilityListener = null
        updatePackageTaskListenerView(null)
    }

    private fun updatePackageTaskListenerView(packageInfo: RemoteAppsPackageInfo?) {
        val displayId = activityContext.displayId
        val taskList = packageInfo?.taskList

        // Remove listeners when there is no remote apps panel on the associated display.
        if (taskList?.map(RemoteAppsPackageTask::displayId)?.contains(displayId) != true) {
            packageTaskListenerView?.run(activityContext.dragLayer::removeView)
            packageTaskListenerView = null
            return
        }

        // Otherwise, register a listener to receive requests to close the remote apps panel.
        if (packageTaskListenerView == null) {
            packageTaskListenerView =
                ListenerView(activityContext.asContext(), TYPE_REMOTE_APPS_PANEL)
                    .also(activityContext.dragLayer::addView)
        }

        // Handle requests to close the remote apps panel by removing the associated task.
        packageTaskListenerView?.setListener {
            taskList
                .filter { task -> task.displayId == displayId }
                .map(RemoteAppsPackageTask::taskId)
                .forEach { taskId ->
                    // NOTE: We reset state automatically to protect against the case where the
                    // activity manager fails to remove the associated remote apps task.
                    mutableIsRemoteAppsPanelClosing.set(true)
                    mutableIsRemoteAppsPanelClosing.set(false, delayMillis = SECONDS.toMillis(1L))
                    activityManagerWrapper.removeTask(taskId)
                }
        }
    }

    /** Wrapper around a [Boolean] value which supports setting with optional delay. */
    private class MutableBoolean(initialValue: Boolean) {
        private var runnable: Runnable? = null

        /** The wrapped [Boolean] value. */
        var value: Boolean = initialValue
            private set

        /** Sets the wrapped [Boolean] value with optional delay. */
        fun set(value: Boolean, delayMillis: Long = 0L) {
            this.runnable?.run(getTaskbarUiThread().handler::removeCallbacks)
            when {
                delayMillis <= 0L -> {
                    this.runnable = null
                    this.value = value
                }
                else -> {
                    val runnable = Runnable { set(value) }.also { this.runnable = it }
                    getTaskbarUiThread().handler.postDelayed(runnable, delayMillis)
                }
            }
        }
    }

    private companion object {
        const val TAG = "TaskbarRemoteAppsController"
    }
}
