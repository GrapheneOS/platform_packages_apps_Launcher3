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
package com.android.launcher3.taskbar.bubbles

import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.view.MotionEvent
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.launcher3.R
import com.android.launcher3.taskbar.TaskbarControllerTestUtil.runOnTaskbarUiThreadSync
import com.android.launcher3.taskbar.TaskbarControllerTestUtil.waitForIdleSync
import com.android.launcher3.taskbar.bubbles.scheduler.Scheduler
import com.android.launcher3.taskbar.rules.TaskbarModeRule
import com.android.launcher3.taskbar.rules.TaskbarModeRule.Mode.TRANSIENT
import com.android.launcher3.taskbar.rules.TaskbarModeRule.TaskbarMode
import com.android.launcher3.taskbar.rules.TaskbarUnitTestRule
import com.android.launcher3.taskbar.rules.TaskbarWindowSandboxContext
import com.android.launcher3.util.Executors.getTaskbarUiThread
import com.android.wm.shell.Flags.FLAG_ENABLE_BUBBLE_BAR
import com.android.wm.shell.shared.animation.PhysicsAnimatorTestUtils
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

/** Unit tests for [BubbleDragController] */
@SmallTest
@EnableFlags(FLAG_ENABLE_BUBBLE_BAR)
@RunWith(AndroidJUnit4::class)
class BubbleDragControllerTest {

    @get:Rule(order = 0) val setFlagsRule = SetFlagsRule()
    @get:Rule(order = 1) val context = TaskbarWindowSandboxContext.create()
    @get:Rule(order = 2) val taskbarModeRule = TaskbarModeRule(context)
    @get:Rule(order = 3) val taskbarUnitTestRule = TaskbarUnitTestRule(context)

    private val bubbleDragController by
        taskbarUnitTestRule.delegate { it.bubbleControllers.orElseThrow().bubbleDragController }
    private val bubbleBarViewController by
        taskbarUnitTestRule.delegate { it.bubbleControllers.orElseThrow().bubbleBarViewController }
    private val bubbleStashController by
        taskbarUnitTestRule.delegate { it.bubbleControllers.orElseThrow().bubbleStashController }

    private val scheduler = TestScheduler()

    @Before
    fun setup() {
        PhysicsAnimatorTestUtils.prepareForTest()
        PhysicsAnimatorTestUtils.setLooper(getTaskbarUiThread().looper)
        bubbleDragController.setScheduler(scheduler)
        // use a different scheduler for BubbleBarViewAnimator so it doesn't interfere with the one
        // used for the drag controller
        bubbleBarViewController.bubbleBarViewAnimator.scheduler = TestScheduler()
    }

    @Test
    fun tapBubbleBar_whileAnimating_interruptsAnimationAndExpands() {
        val bubbleBarView =
            taskbarUnitTestRule.activityContext.dragLayer.findViewById<BubbleBarView>(
                R.id.taskbar_bubbles
            )

        val downEvent = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 0f, 0f, 0)
        val upEvent = MotionEvent.obtain(0, 0, MotionEvent.ACTION_UP, 0f, 0f, 0)

        val bubbleView = BubbleView(taskbarUnitTestRule.activityContext)
        val mockBubble = mock<BubbleBarBubble>() { on { view } doReturn bubbleView }

        runOnTaskbarUiThreadSync {
            bubbleBarViewController.setHiddenForBubbles(false)
            bubbleBarViewController.addBubble(mockBubble, false, false, mockBubble)
        }
        assertThat(bubbleBarViewController.isAnimatingNewBubble).isTrue()

        runOnTaskbarUiThreadSync {
            bubbleBarView.dispatchTouchEvent(downEvent)
            bubbleBarView.dispatchTouchEvent(upEvent)
        }

        assertThat(bubbleBarViewController.isAnimatingNewBubble).isFalse()
        assertThat(bubbleBarViewController.isExpanded).isTrue()
    }

    @Test
    fun dragBubbleBar_whileAnimating_interruptsAnimationAndStartsDragging() {
        val bubbleBarView =
            taskbarUnitTestRule.activityContext.dragLayer.findViewById<BubbleBarView>(
                R.id.taskbar_bubbles
            )

        val downEvent = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 0f, 0f, 0)
        val moveEvent = MotionEvent.obtain(0, 0, MotionEvent.ACTION_MOVE, 100f, 100f, 0)
        val upEvent = MotionEvent.obtain(0, 0, MotionEvent.ACTION_UP, 100f, 100f, 0)

        val bubbleView = BubbleView(taskbarUnitTestRule.activityContext)
        val mockBubble = mock<BubbleBarBubble>() { on { view } doReturn bubbleView }

        runOnTaskbarUiThreadSync {
            bubbleBarViewController.setHiddenForBubbles(false)
            bubbleBarViewController.addBubble(mockBubble, false, false, mockBubble)
        }
        assertThat(bubbleBarViewController.isAnimatingNewBubble).isTrue()

        runOnTaskbarUiThreadSync { bubbleBarView.dispatchTouchEvent(downEvent) }
        assertThat(bubbleBarViewController.isAnimatingNewBubble).isFalse()
        assertThat(scheduler.runnable).isNotNull()
        runOnTaskbarUiThreadSync { scheduler.runnable!!.run() }
        assertThat(bubbleDragController.isDragging).isTrue()

        runOnTaskbarUiThreadSync {
            bubbleBarView.dispatchTouchEvent(moveEvent)
            bubbleBarView.dispatchTouchEvent(upEvent)
        }
        assertThat(bubbleDragController.isDragging).isFalse()
    }

    @TaskbarMode(TRANSIENT)
    @Ignore("b/503508252")
    fun dragBubbleBar_whileAnimating_stashesAtEnd() {
        val bubbleBarView =
            taskbarUnitTestRule.activityContext.dragLayer.findViewById<BubbleBarView>(
                R.id.taskbar_bubbles
            )

        val downEvent = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 0f, 0f, 0)
        val moveEvent = MotionEvent.obtain(0, 0, MotionEvent.ACTION_MOVE, 100f, 100f, 0)
        val upEvent = MotionEvent.obtain(0, 0, MotionEvent.ACTION_UP, 100f, 100f, 0)

        val bubbleView = BubbleView(taskbarUnitTestRule.activityContext)
        val mockBubble = mock<BubbleBarBubble>() { on { view } doReturn bubbleView }

        runOnTaskbarUiThreadSync {
            bubbleBarViewController.setHiddenForBubbles(false)
            bubbleBarViewController.addBubble(mockBubble, false, false, mockBubble)
            bubbleStashController.stashBubbleBarImmediate()
        }
        assertThat(bubbleBarViewController.isAnimatingNewBubble).isTrue()
        assertThat(bubbleStashController.isStashed).isTrue()

        runOnTaskbarUiThreadSync { bubbleBarView.dispatchTouchEvent(downEvent) }
        assertThat(bubbleBarViewController.isAnimatingNewBubble).isFalse()
        assertThat(bubbleStashController.isStashed).isFalse()
        assertThat(scheduler.runnable).isNotNull()
        runOnTaskbarUiThreadSync { scheduler.runnable!!.run() }
        assertThat(bubbleDragController.isDragging).isTrue()

        runOnTaskbarUiThreadSync {
            bubbleBarView.dispatchTouchEvent(moveEvent)
            bubbleBarView.dispatchTouchEvent(upEvent)
        }
        assertThat(bubbleDragController.isDragging).isFalse()

        getTaskbarUiThread().waitForIdleSync()
        // wait for the animation back to the resting location to finish
        PhysicsAnimatorTestUtils.blockUntilAnimationsEnd(
            DynamicAnimation.TRANSLATION_Y,
            BubbleDragController.DRAG_TRANSLATION_X,
            DynamicAnimation.SCALE_X,
            DynamicAnimation.SCALE_Y,
        )
        getTaskbarUiThread().waitForIdleSync()
        assertThat(bubbleStashController.isStashed).isTrue()
    }

    private class TestScheduler : Scheduler {

        var runnable: Runnable? = null

        override fun post(block: Runnable) {
            block.run()
        }

        override fun postDelayed(delayMillis: Long, block: Runnable) {
            runnable = block
        }

        override fun cancel(block: Runnable) {
            runnable = null
        }
    }
}
