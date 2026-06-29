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

package com.android.quickstep

import android.app.ActivityManager.RunningTaskInfo
import android.content.ComponentName
import android.content.Intent
import android.os.UserHandle
import android.view.Display.DEFAULT_DISPLAY
import android.view.SurfaceControl
import android.view.View
import android.view.WindowManager
import android.window.TransitionInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import androidx.test.platform.app.InstrumentationRegistry
import com.android.launcher3.display.DisplayController
import com.android.launcher3.model.data.WorkspaceItemInfo
import com.android.launcher3.util.TaskKeyUtil
import com.android.quickstep.views.DesktopTaskView
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.RecentsViewUtils
import com.android.quickstep.views.TaskView
import com.android.systemui.shared.recents.model.Task
import com.android.wm.shell.shared.compat.AnimatedSurface
import com.android.wm.shell.shared.desktopmode.FakeDesktopState
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

@SmallTest
@RunWith(AndroidJUnit4::class)
class TaskViewUtilsTest {

    private val visibleTaskView =
        mock<TaskView> {
            on { firstTask } doReturn
                Task(
                    TaskKeyUtil.createTaskKey(
                        taskId = VISIBLE_TASK_ID,
                        intent = Intent().setComponent(VISIBLE_TASK_COMPONENT),
                    )
                )
        }

    private val invisibleTaskView =
        mock<TaskView> {
            on { firstTask } doReturn
                Task(
                    TaskKeyUtil.createTaskKey(
                        taskId = INVISIBLE_TASK_ID,
                        intent = Intent().setComponent(INVISIBLE_TASK_COMPONENT),
                    )
                )
        }

    private val mockTaskViews =
        mock<RecentsViewUtils.TaskViewsIterable> {
            on { iterator() } doReturn listOf(visibleTaskView, invisibleTaskView).iterator()
        }

    private val recentsView =
        mock<RecentsView<*, *>> {
            on { isTaskViewVisible(visibleTaskView) } doReturn true
            on { isTaskViewVisible(invisibleTaskView) } doReturn false
            on { taskViews } doReturn mockTaskViews
            on { getTaskViewByTaskId(VISIBLE_TASK_ID) } doReturn visibleTaskView
            on { getTaskViewByTaskId(INVISIBLE_TASK_ID) } doReturn invisibleTaskView
        }

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val mockDisplayController: DisplayController = mock()
    private val mockDesktopState = FakeDesktopState()
    private val taskViewUtils = TaskViewUtils(mockDisplayController, mockDesktopState)

    @Test
    fun findTaskViewToLaunch_viewIsVisibleTaskView_returnsTaskView() {
        val result =
            taskViewUtils.findTaskViewToLaunch(
                recentsView,
                visibleTaskView,
                /* surfaces= */ null,
                /* info= */ null,
            )
        assertThat(visibleTaskView).isEqualTo(result)
    }

    @Test
    fun findTaskViewToLaunch_viewIsInvisibleTaskView_returnsNull() {
        val result =
            taskViewUtils.findTaskViewToLaunch(
                recentsView,
                invisibleTaskView,
                /* surfaces= */ null,
                /* info= */ null,
            )
        assertThat(result).isNull()
    }

    @Test
    fun findTaskViewToLaunch_viewHasMatchingItemInfo_returnsTaskView() {
        val itemInfo =
            WorkspaceItemInfo().apply {
                intent = Intent().setComponent(VISIBLE_TASK_COMPONENT)
                user = TEST_USER
            }
        val view = View(context).apply { tag = itemInfo }

        val result =
            taskViewUtils.findTaskViewToLaunch(
                recentsView,
                view,
                /* surfaces= */ null,
                /* info= */ null,
            )
        assertThat(visibleTaskView).isEqualTo(result)
    }

    @Test
    fun findTaskViewToLaunch_viewHasMatchingItemInfoButTaskInvisible_returnsNull() {
        val itemInfo =
            WorkspaceItemInfo().apply {
                intent = Intent().setComponent(INVISIBLE_TASK_COMPONENT)
                user = TEST_USER
            }
        val view = View(context).apply { tag = itemInfo }

        val result =
            taskViewUtils.findTaskViewToLaunch(
                recentsView,
                view,
                /* surfaces= */ null,
                /* info= */ null,
            )
        assertThat(result).isNull()
    }

    @Test
    fun findTaskViewToLaunch_viewHasMatchingItemInfoButNoTaskMatch_returnsNull() {
        val differentComponent = ComponentName("com.different", "Activity")
        val itemInfo =
            WorkspaceItemInfo().apply {
                intent = Intent().setComponent(differentComponent)
                user = TEST_USER
            }
        val view = View(context).apply { tag = itemInfo }

        val result =
            taskViewUtils.findTaskViewToLaunch(
                recentsView,
                view,
                /* surfaces= */ null,
                /* info= */ null,
            )
        assertThat(result).isNull()
    }

    @Test
    fun findTaskViewToLaunch_matchingOpeningSurface_returnsTaskView() {
        val surface =
            AnimatedSurface().apply {
                taskId = VISIBLE_TASK_ID
                mode = AnimatedSurface.Mode.OPENING
            }
        val surfaces = arrayOf(surface)

        val result =
            taskViewUtils.findTaskViewToLaunch(
                recentsView,
                View(context),
                surfaces,
                /* info= */ null,
            )
        assertThat(visibleTaskView).isEqualTo(result)
    }

    @Test
    fun findTaskViewToLaunch_matchingOpeningSurfaceButInvisible_returnsNull() {
        val surface =
            AnimatedSurface().apply {
                taskId = INVISIBLE_TASK_ID
                mode = AnimatedSurface.Mode.OPENING
            }
        val surfaces = arrayOf(surface)

        val result =
            taskViewUtils.findTaskViewToLaunch(
                recentsView,
                View(context),
                surfaces,
                /* info= */ null,
            )
        assertThat(result).isNull()
    }

    @Test
    fun findTaskViewToLaunch_transitionInfoHasTransitOpen_returnsTaskView() {
        val taskInfo = createRunningTaskInfo(VISIBLE_TASK_ID)
        val change = createChange(WindowManager.TRANSIT_OPEN, taskInfo)
        val transitionInfo = createTransitionInfo(listOf(change))

        val result =
            taskViewUtils.findTaskViewToLaunch(
                recentsView,
                View(context),
                /* surfaces= */ null,
                transitionInfo,
            )
        assertThat(visibleTaskView).isEqualTo(result)
    }

    @Test
    fun findTaskViewToLaunch_transitionInfoHasTransitToFront_returnsTaskView() {
        val taskInfo = createRunningTaskInfo(VISIBLE_TASK_ID)
        val change = createChange(WindowManager.TRANSIT_TO_FRONT, taskInfo)
        val transitionInfo = createTransitionInfo(listOf(change))

        val result =
            taskViewUtils.findTaskViewToLaunch(
                recentsView,
                View(context),
                /* surfaces= */ null,
                transitionInfo,
            )
        assertThat(visibleTaskView).isEqualTo(result)
    }

    @Test
    fun findTaskViewToLaunch_transitionInfoHasOtherTransitMode_returnsNull() {
        val taskInfo = createRunningTaskInfo(VISIBLE_TASK_ID)
        val change = createChange(WindowManager.TRANSIT_CLOSE, taskInfo)
        val transitionInfo = createTransitionInfo(listOf(change))

        val result =
            taskViewUtils.findTaskViewToLaunch(
                recentsView,
                View(context),
                /* surfaces= */ null,
                transitionInfo,
            )
        assertThat(result).isNull()
    }

    @Test
    fun findTaskViewToLaunch_transitionInfoHasTransitOpenButInvisible_returnsNull() {
        val taskInfo = createRunningTaskInfo(INVISIBLE_TASK_ID)
        val change = createChange(WindowManager.TRANSIT_OPEN, taskInfo)
        val transitionInfo = createTransitionInfo(listOf(change))

        val result =
            taskViewUtils.findTaskViewToLaunch(
                recentsView,
                View(context),
                /* surfaces= */ null,
                transitionInfo,
            )
        assertThat(result).isNull()
    }

    @Test
    fun findTaskViewToLaunch_noMatchingTaskView_returnsNull() {
        val view = View(context)

        val result =
            taskViewUtils.findTaskViewToLaunch(
                recentsView,
                view,
                /* surfaces= */ null,
                /* info= */ null,
            )
        assertThat(result).isNull()
    }

    @Test
    fun isLaunchingHome_notDesktopTaskView_returnsFalse() {
        val taskView = mock<TaskView>()

        assertThat(taskViewUtils.isLaunchingHome(taskView)).isFalse()
    }

    @Test
    fun isLaunchingHome_desktopTaskViewNotAllTasksMinimized_returnsFalse() {
        val desktopTaskView = mock<DesktopTaskView> { on { areAllTasksMinimized() } doReturn false }

        assertThat(taskViewUtils.isLaunchingHome(desktopTaskView)).isFalse()
    }

    @Test
    fun isLaunchingHome_desktopTaskViewMinimizedButNotShowHomeBehind_returnsFalse() {
        val desktopTaskView =
            mock<DesktopTaskView> {
                on { areAllTasksMinimized() } doReturn true
                on { displayId } doReturn DEFAULT_DISPLAY
            }
        mockDesktopState.shouldShowHomeBehindDesktop = false

        assertThat(taskViewUtils.isLaunchingHome(desktopTaskView)).isFalse()
    }

    @Test
    fun isLaunchingHome_desktopTaskViewMinimizedAndShowHomeBehind_returnsTrue() {
        val desktopTaskView =
            mock<DesktopTaskView> {
                on { areAllTasksMinimized() } doReturn true
                on { displayId } doReturn DEFAULT_DISPLAY
            }
        mockDesktopState.shouldShowHomeBehindDesktop = true

        assertThat(taskViewUtils.isLaunchingHome(desktopTaskView)).isTrue()
    }

    private fun createRunningTaskInfo(taskId: Int): RunningTaskInfo {
        return RunningTaskInfo().apply { this.taskId = taskId }
    }

    private fun createChange(mode: Int, taskInfo: RunningTaskInfo?): TransitionInfo.Change =
        TransitionInfo.Change(null, SurfaceControl()).apply {
            setMode(mode)
            setTaskInfo(taskInfo)
        }

    private fun createTransitionInfo(changes: List<TransitionInfo.Change>): TransitionInfo {
        val info = TransitionInfo(WindowManager.TRANSIT_OPEN, 0)
        changes.forEach { change -> info.addChange(change) }
        return info
    }

    private companion object {
        const val VISIBLE_TASK_ID = 123
        const val INVISIBLE_TASK_ID = 456
        val VISIBLE_TASK_COMPONENT = ComponentName("com.android.launcher3", "VisibleActivity")
        val INVISIBLE_TASK_COMPONENT = ComponentName("com.android.launcher3", "InvisibleActivity")
        val TEST_USER: UserHandle = UserHandle.of(0)
    }
}
