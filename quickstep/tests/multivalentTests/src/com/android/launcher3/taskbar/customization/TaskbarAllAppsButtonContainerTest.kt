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

package com.android.launcher3.taskbar.customization

import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.content.res.Resources
import android.graphics.Color
import android.graphics.Rect
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import androidx.test.platform.app.InstrumentationRegistry
import com.android.launcher3.R
import com.android.launcher3.taskbar.TaskbarControllerTestUtil.runOnTaskbarUiThreadSync
import com.android.launcher3.taskbar.TaskbarViewCallbacks
import com.android.launcher3.taskbar.rules.TaskbarModeRule
import com.android.launcher3.taskbar.rules.TaskbarModeRule.Mode
import com.android.launcher3.taskbar.rules.TaskbarModeRule.TaskbarMode
import com.android.launcher3.taskbar.rules.TaskbarUnitTestRule
import com.android.launcher3.taskbar.rules.TaskbarUnitTestRule.ForceRtl
import com.android.launcher3.taskbar.rules.TaskbarWindowSandboxContext
import com.android.launcher3.util.TestUtil.getOnTaskbarUiThread
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@SmallTest
@RunWith(AndroidJUnit4::class)
class TaskbarAllAppsButtonContainerTest {

    @get:Rule(order = 0) val context = TaskbarWindowSandboxContext.create()
    @get:Rule(order = 1) val taskbarModeRule = TaskbarModeRule(context)
    @get:Rule(order = 2) val taskbarUnitTestRule = TaskbarUnitTestRule(context)

    private lateinit var testContext: Context
    private lateinit var spiedResources: Resources

    @Before
    fun setUp() {
        val baseContext = taskbarUnitTestRule.activityContext
        spiedResources = spy(baseContext.resources)

        testContext =
            object : ContextWrapper(baseContext) {
                override fun getResources(): Resources = spiedResources
            }
    }

    @Test
    @TaskbarMode(Mode.TRANSIENT)
    fun testPadding_defaultNoPadding_centered() {
        val container = getOnTaskbarUiThread { TaskbarAllAppsButtonContainer(testContext) }
        val realPadding = Rect()
        testContext.resources
            .getDrawable(R.drawable.transient_taskbar_all_apps_button_background, testContext.theme)
            ?.getPadding(realPadding)
        assertCenteringApplied(container, realPadding)
    }

    @Test
    @TaskbarMode(Mode.THREE_BUTTONS)
    fun testPadding_threeButtonsMode_symmetricPadding_centered() {
        val actualPadding =
            loadAndStubCustomDrawable(
                R.drawable.taskbar_all_apps_button_background,
                SYMMETRIC_TEST_BG,
            )

        val container = getOnTaskbarUiThread { TaskbarAllAppsButtonContainer(testContext) }
        assertCenteringApplied(container, actualPadding)
    }

    @Test
    @TaskbarMode(Mode.PINNED)
    fun testPadding_pinnedMode_loadsTransientBackground_centered() {
        // In Mode.PINNED, the taskbar supports transitioning to transient mode, so it loads the
        // transient background drawable to match the visual search icon style.
        val actualPadding =
            loadAndStubCustomDrawable(
                R.drawable.transient_taskbar_all_apps_button_background,
                ASYMMETRIC_TEST_BG,
            )

        val container = getOnTaskbarUiThread { TaskbarAllAppsButtonContainer(testContext) }
        assertCenteringApplied(container, actualPadding)
    }

    @Test
    @TaskbarMode(Mode.DESKTOP_TASKBAR)
    fun testPadding_desktopMode_loadsPersistentBackground_centered() {
        // Mode.DESKTOP_TASKBAR does not support transitioning to transient mode, so it loads the
        // persistent background drawable.
        val actualPadding =
            loadAndStubCustomDrawable(
                R.drawable.taskbar_all_apps_button_background,
                SYMMETRIC_TEST_BG,
            )

        val container = getOnTaskbarUiThread { TaskbarAllAppsButtonContainer(testContext) }
        assertCenteringApplied(container, actualPadding)
    }

    @Test
    @TaskbarMode(Mode.TRANSIENT)
    fun testPadding_transientMode_asymmetricPadding_offsetCorrectly() {
        val actualPadding =
            loadAndStubCustomDrawable(
                R.drawable.transient_taskbar_all_apps_button_background,
                ASYMMETRIC_TEST_BG,
            )

        val container = getOnTaskbarUiThread { TaskbarAllAppsButtonContainer(testContext) }
        assertCenteringApplied(container, actualPadding)
    }

    @Test
    @TaskbarMode(Mode.TRANSIENT)
    fun testPadding_extremeAsymmetricPadding_clampsToZero() {
        val actualPadding =
            loadAndStubCustomDrawable(
                R.drawable.transient_taskbar_all_apps_button_background,
                EXTREME_TEST_BG,
            )

        val container = getOnTaskbarUiThread { TaskbarAllAppsButtonContainer(testContext) }
        assertCenteringApplied(container, actualPadding)
    }

    @Test
    @TaskbarMode(Mode.TRANSIENT)
    @ForceRtl
    fun testPadding_transientMode_asymmetricPadding_rtl_offsetCorrectly() {
        val actualPadding =
            loadAndStubCustomDrawable(
                R.drawable.transient_taskbar_all_apps_button_background,
                ASYMMETRIC_TEST_BG,
            )

        val container = getOnTaskbarUiThread {
            TaskbarAllAppsButtonContainer(testContext).apply {
                layoutDirection = View.LAYOUT_DIRECTION_RTL
            }
        }
        assertCenteringApplied(container, actualPadding)
    }

    @Test
    @TaskbarMode(Mode.TRANSIENT)
    fun testColors_initiallyInactive() {
        stubColors()
        val container = getOnTaskbarUiThread { TaskbarAllAppsButtonContainer(testContext) }

        assertThat(container.backgroundTintList).isEqualTo(INACTIVE_BG_TINT)
    }

    @Test
    @TaskbarMode(Mode.TRANSIENT)
    fun testColors_setAppsViewActive_updatesColors() {
        stubColors()
        val container = getOnTaskbarUiThread { TaskbarAllAppsButtonContainer(testContext) }
        val spiedContainer = spy(container)

        // Set active
        getOnTaskbarUiThread { spiedContainer.setAppsViewActive(true) }
        assertThat(spiedContainer.backgroundTintList).isEqualTo(ACTIVE_BG_TINT)
        verify(spiedContainer).setForegroundTint(ACTIVE_FG_TINT)

        // Set inactive
        getOnTaskbarUiThread { spiedContainer.setAppsViewActive(false) }
        assertThat(spiedContainer.backgroundTintList).isEqualTo(INACTIVE_BG_TINT)
        verify(spiedContainer).setForegroundTint(INACTIVE_FG_TINT)
    }

    @Test
    @TaskbarMode(Mode.TRANSIENT)
    fun testSetUpCallbacks_allAppsClosed_initializesInactive() {
        stubColors()
        val allAppsController =
            taskbarUnitTestRule.activityContext.controllers.taskbarAllAppsController
        runOnTaskbarUiThreadSync {
            if (allAppsController.isOpen) {
                allAppsController.toggle()
            }
        }
        assertThat(allAppsController.isOpen).isFalse()

        val container = getOnTaskbarUiThread { TaskbarAllAppsButtonContainer(testContext) }
        val mockCallbacks = mock<TaskbarViewCallbacks>()

        getOnTaskbarUiThread { container.setUpCallbacks(mockCallbacks) }

        assertThat(container.isAppsViewActiveForTesting()).isFalse()
        assertThat(container.backgroundTintList).isEqualTo(INACTIVE_BG_TINT)
    }

    @Test
    @TaskbarMode(Mode.TRANSIENT)
    fun testSetUpCallbacks_allAppsOpen_initializesActive() {
        stubColors()
        val allAppsController =
            taskbarUnitTestRule.activityContext.controllers.taskbarAllAppsController
        runOnTaskbarUiThreadSync {
            if (!allAppsController.isOpen) {
                allAppsController.toggle()
            }
        }
        assertThat(allAppsController.isOpen).isTrue()

        val container = getOnTaskbarUiThread { TaskbarAllAppsButtonContainer(testContext) }
        val mockCallbacks = mock<TaskbarViewCallbacks>()

        getOnTaskbarUiThread { container.setUpCallbacks(mockCallbacks) }

        assertThat(container.isAppsViewActiveForTesting()).isTrue()
        assertThat(container.backgroundTintList).isEqualTo(ACTIVE_BG_TINT)
    }

    private fun stubColors() {
        doReturn(ACTIVE_BG_TINT)
            .whenever(spiedResources)
            .getColorStateList(eq(R.color.taskbar_all_apps_button_background_tint_active), any())
        doReturn(INACTIVE_BG_TINT)
            .whenever(spiedResources)
            .getColorStateList(eq(R.color.taskbar_all_apps_button_background_tint_inactive), any())
        doReturn(ACTIVE_FG_TINT)
            .whenever(spiedResources)
            .getColor(eq(R.color.taskbar_all_apps_button_icon_tint_active), any())
        doReturn(INACTIVE_FG_TINT)
            .whenever(spiedResources)
            .getColor(eq(R.color.taskbar_all_apps_button_icon_tint_inactive), any())
    }

    private fun loadAndStubCustomDrawable(targetResId: Int, customTestResId: Int): Rect {
        val testApkContext = InstrumentationRegistry.getInstrumentation().context
        val customDrawable =
            checkNotNull(
                testApkContext.resources.getDrawable(customTestResId, testApkContext.theme)
            )
        doReturn(customDrawable).whenever(spiedResources).getDrawable(eq(targetResId), any())
        val actualPadding = Rect()
        customDrawable.getPadding(actualPadding)
        return actualPadding
    }

    private fun assertCenteringApplied(container: TaskbarAllAppsButtonContainer, bgPadding: Rect) {
        val expected = container.taskbarIconViewPadding
        val paddingOffsetX = (bgPadding.left - bgPadding.right) / 2
        val paddingOffsetY = (bgPadding.top - bgPadding.bottom) / 2

        assertThat(container.paddingLeft)
            .isEqualTo((expected.left + paddingOffsetX).coerceAtLeast(0))
        assertThat(container.paddingTop).isEqualTo((expected.top + paddingOffsetY).coerceAtLeast(0))
        assertThat(container.paddingRight)
            .isEqualTo((expected.right - paddingOffsetX).coerceAtLeast(0))
        assertThat(container.paddingBottom)
            .isEqualTo((expected.bottom - paddingOffsetY).coerceAtLeast(0))
    }

    private companion object {
        val SYMMETRIC_TEST_BG =
            com.android.launcher3.tests.R.drawable.test_taskbar_all_apps_button_bg_symmetric
        val ASYMMETRIC_TEST_BG =
            com.android.launcher3.tests.R.drawable
                .test_transient_taskbar_all_apps_button_bg_asymmetric
        val EXTREME_TEST_BG =
            com.android.launcher3.tests.R.drawable.test_transient_taskbar_all_apps_button_bg_extreme

        val ACTIVE_BG_TINT = ColorStateList.valueOf(Color.RED)
        val INACTIVE_BG_TINT = ColorStateList.valueOf(Color.BLUE)
        val ACTIVE_FG_TINT = Color.GREEN
        val INACTIVE_FG_TINT = Color.YELLOW
    }
}
