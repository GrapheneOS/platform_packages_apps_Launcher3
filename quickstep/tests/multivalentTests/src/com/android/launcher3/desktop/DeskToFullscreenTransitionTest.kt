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

package com.android.launcher3.desktop

import android.app.ActivityManager
import android.app.WindowConfiguration.WINDOWING_MODE_FREEFORM
import android.app.WindowConfiguration.WINDOWING_MODE_FULLSCREEN
import android.content.Context
import android.content.res.Configuration
import android.graphics.Point
import android.graphics.Rect
import android.os.IBinder
import android.util.ArrayMap
import android.view.SurfaceControl
import android.view.WindowManager.TRANSIT_NONE
import android.view.WindowManager.TRANSIT_OPEN
import android.window.IRemoteTransitionFinishedCallback
import android.window.TransitionInfo
import android.window.WindowContainerToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import androidx.test.platform.app.InstrumentationRegistry
import com.android.launcher3.display.DisplayController
import com.android.launcher3.display.LauncherDisplayInfo
import com.android.launcher3.util.NavigationMode
import com.android.launcher3.util.WindowBounds
import com.android.launcher3.util.window.CachedDisplayInfo
import com.android.launcher3.util.window.WindowManagerProxy
import com.google.common.truth.Truth.assertThat
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.function.Supplier
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Answers
import org.mockito.Mockito.any
import org.mockito.Mockito.verify
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

@SmallTest
@RunWith(AndroidJUnit4::class)
class DeskToFullscreenTransitionTest {

    private val displayInfo = createLauncherDisplayInfo(DISPLAY_WIDTH, DISPLAY_HEIGHT)
    private val displayController = mock<DisplayController> { on { info } doReturn displayInfo }
    private val mockStartTransaction =
        mock<SurfaceControl.Transaction>(defaultAnswer = Answers.RETURNS_SELF)
    private val animatorTx = mock<SurfaceControl.Transaction>(defaultAnswer = Answers.RETURNS_SELF)
    private val mockFinishCallback = mock<IRemoteTransitionFinishedCallback>()
    private val onAnimEndLatch = CountDownLatch(1)
    private val mockOnEndCallback = Runnable(onAnimEndLatch::countDown)
    private val mockToken = mock<IBinder>()

    private val directExecutor = Executor { command -> command.run() }

    private lateinit var transition: DeskToFullscreenTransition

    @Before
    fun setUp() {
        transition =
            DeskToFullscreenTransition(
                displayController = displayController,
                onEndCallback = mockOnEndCallback,
                mainExecutor = directExecutor,
                transactionSupplier = Supplier { animatorTx },
            )
    }

    @Test
    fun testStartAnimation_invalidTransition_finishesImmediately() {
        val taskInfo = createTaskInfo(taskId = -1, windowingMode = WINDOWING_MODE_FREEFORM)
        val info =
            TransitionInfo(TRANSIT_OPEN, 0).apply {
                addChange(createChange(taskInfo, transitMode = TRANSIT_OPEN))
            }

        transition.startAnimation(mockToken, info, mockStartTransaction, mockFinishCallback)

        verify(mockFinishCallback).onTransitionFinished(anyOrNull(), anyOrNull())
    }

    @Test
    fun testStartAnimation_validTransition_appliesStartTransaction() {
        val fullscreenLeash = mock<SurfaceControl>()
        val deskLeash = mock<SurfaceControl>()
        val info =
            TransitionInfo(TRANSIT_OPEN, 0).apply {
                addChange(
                    createChange(
                        createTaskInfo(
                            taskId = FULLSCREEN_ID1,
                            windowingMode = WINDOWING_MODE_FULLSCREEN,
                        ),
                        transitMode = TRANSIT_OPEN,
                        leash = fullscreenLeash,
                    )
                )
                addChange(
                    createChange(
                        createTaskInfo(taskId = DESK_ID, windowingMode = WINDOWING_MODE_FREEFORM),
                        leash = deskLeash,
                    )
                )
                addChange(
                    createChange(createTaskInfo(taskId = DESK_CHILD_ID1, parentTaskId = DESK_ID))
                )
            }

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            transition.startAnimation(mockToken, info, mockStartTransaction, mockFinishCallback)
        }
        val isAnimationEnded = onAnimEndLatch.await(ANIMATION_DELAY, TimeUnit.SECONDS)

        assertThat(isAnimationEnded).isTrue()
        verify(mockStartTransaction).setPosition(fullscreenLeash, -DISPLAY_WIDTH.toFloat(), 0f)
        verify(mockStartTransaction).setAlpha(fullscreenLeash, 0f)
        verify(mockStartTransaction).setPosition(deskLeash, 0f, 0f)
        verify(mockStartTransaction).setAlpha(deskLeash, 1f)
        verify(mockStartTransaction).apply()
    }

    @Test
    fun testStartAnimation_validTransition_finishesSuccessfully() {
        val fullscreenLeash = mock<SurfaceControl>()
        val deskLeash = mock<SurfaceControl>()
        val info =
            TransitionInfo(TRANSIT_OPEN, 0).apply {
                addChange(
                    createChange(
                        createTaskInfo(
                            taskId = FULLSCREEN_ID1,
                            windowingMode = WINDOWING_MODE_FULLSCREEN,
                        ),
                        transitMode = TRANSIT_OPEN,
                        leash = fullscreenLeash,
                    )
                )
                addChange(
                    createChange(
                        createTaskInfo(taskId = DESK_ID, windowingMode = WINDOWING_MODE_FREEFORM),
                        leash = deskLeash,
                    )
                )
                addChange(
                    createChange(createTaskInfo(taskId = DESK_CHILD_ID1, parentTaskId = DESK_ID))
                )
            }

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            transition.startAnimation(mockToken, info, mockStartTransaction, mockFinishCallback)
        }
        val isAnimationEnded = onAnimEndLatch.await(ANIMATION_DELAY, TimeUnit.SECONDS)

        assertThat(isAnimationEnded).isTrue()
        verify(mockFinishCallback).onTransitionFinished(anyOrNull(), any())
    }

    private fun createLauncherDisplayInfo(width: Int, height: Int): LauncherDisplayInfo {
        val context = mock<Context>()
        val size = Point(width, height)
        val cachedDisplayInfo = CachedDisplayInfo(size, 0)
        val windowBounds = WindowBounds(Rect(0, 0, width, height), Rect())
        val boundsMap = ArrayMap<CachedDisplayInfo, List<WindowBounds>>()
        boundsMap[cachedDisplayInfo] = listOf(windowBounds)

        val wmProxy =
            mock<WindowManagerProxy> {
                on { getNavigationMode(context) } doReturn NavigationMode.NO_BUTTON
                on { getRealBounds(context, cachedDisplayInfo) } doReturn windowBounds
                on { estimateInternalDisplayBounds(context) } doReturn boundsMap
            }

        return LauncherDisplayInfo(
            context = context,
            wmProxy = wmProxy,
            displayInfo = cachedDisplayInfo,
            config = Configuration(),
        )
    }

    private fun createTaskInfo(
        taskId: Int,
        parentTaskId: Int = -1,
        windowingMode: Int = WINDOWING_MODE_FREEFORM,
    ): ActivityManager.RunningTaskInfo {
        return ActivityManager.RunningTaskInfo().apply {
            this.taskId = taskId
            this.parentTaskId = parentTaskId
            this.configuration.windowConfiguration.windowingMode = windowingMode
        }
    }

    private fun createChange(
        taskInfo: ActivityManager.RunningTaskInfo,
        transitMode: Int = TRANSIT_NONE,
        leash: SurfaceControl = mock(),
    ): TransitionInfo.Change {
        return TransitionInfo.Change(null as WindowContainerToken?, leash).apply {
            this.mode = transitMode
            this.taskInfo = taskInfo
        }
    }

    private companion object {
        const val ANIMATION_DELAY = 5L
        const val FULLSCREEN_ID1 = 10
        const val DESK_ID = 11
        const val DESK_CHILD_ID1 = 1001
        const val DISPLAY_WIDTH = 1920
        const val DISPLAY_HEIGHT = 1080
    }
}
