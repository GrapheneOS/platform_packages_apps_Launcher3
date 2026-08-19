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

package com.android.launcher3

import android.content.pm.PackageManager
import android.content.res.Resources
import android.hardware.display.DisplayManager
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.view.Display
import android.view.View
import android.view.Window
import androidx.test.annotation.UiThreadTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.launcher3.Flags.FLAG_FALLBACK_REVEAL_ANIMATION
import com.android.launcher3.LauncherState.ALL_APPS
import com.android.launcher3.LauncherState.NORMAL
import com.android.launcher3.dagger.LauncherAppComponent
import com.android.launcher3.dragndrop.DragLayer
import com.android.launcher3.statemanager.StateManager
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.util.SandboxApplication
import com.android.launcher3.util.mutatedComponentBuilder
import com.android.quickstep.HomeVisibilityState
import com.android.quickstep.SystemUiProxy
import com.android.quickstep.TaskViewUtils
import com.android.quickstep.util.binder.OneWayBinderList
import com.android.tools.dagger.mutation.annotations.BindValue
import com.android.tools.dagger.mutation.annotations.MutatedComponent
import com.android.wm.shell.startingsurface.IStartingWindowListener
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.mockito.kotlin.whenever

@UiThreadTest
@SmallTest
@RunWith(AndroidJUnit4::class)
@MutatedComponent(target = LauncherAppComponent::class)
class QuickstepTransitionManagerTest {

    @get:Rule(order = 0) val setFlagsRule = SetFlagsRule()
    @get:Rule(order = 1) val appContext = SandboxApplication()
    @get:Rule(order = 2) val mockitoRule: MockitoRule = MockitoJUnit.rule()

    @BindValue @Mock lateinit var systemUiProxy: SystemUiProxy
    @BindValue @Mock lateinit var taskViewUtils: TaskViewUtils

    @Mock lateinit var launcher: QuickstepLauncher
    @Mock lateinit var stateManager: StateManager<LauncherState, Launcher>
    @Mock lateinit var dragLayer: DragLayer
    @Mock lateinit var deviceProfile: DeviceProfile
    @Mock lateinit var resources: Resources
    @Mock lateinit var window: Window
    @Mock lateinit var decorView: View
    @Mock lateinit var display: Display
    @Mock lateinit var packageManager: PackageManager

    private val homeVisibilityState = HomeVisibilityState()
    private val startingWindowListeners =
        OneWayBinderList(IStartingWindowListener.Stub::asInterface)
    private lateinit var transitionManager: QuickstepTransitionManager

    @Before
    fun setUp() {
        whenever(systemUiProxy.startingWindowListeners).thenReturn(startingWindowListeners)
        whenever(systemUiProxy.homeVisibilityState).thenReturn(homeVisibilityState)
        appContext.initDaggerComponent(mutatedComponentBuilder())

        whenever(launcher.applicationContext).thenReturn(appContext)
        whenever(launcher.stateManager).thenReturn(stateManager)
        whenever(stateManager.state).thenReturn(NORMAL)
        whenever(launcher.dragLayer).thenReturn(dragLayer)
        whenever(launcher.deviceProfile).thenReturn(deviceProfile)
        whenever(launcher.resources).thenReturn(appContext.resources)
        whenever(launcher.theme).thenReturn(appContext.theme)
        whenever(launcher.packageManager).thenReturn(appContext.packageManager)
        whenever(launcher.window).thenReturn(window)
        whenever(window.decorView).thenReturn(decorView)
        val realDisplay =
            appContext.display
                ?: appContext
                    .getSystemService(DisplayManager::class.java)
                    .getDisplay(Display.DEFAULT_DISPLAY)
        whenever(launcher.display).thenReturn(realDisplay)
        whenever(launcher.displayNoVerify).thenReturn(realDisplay)
    }

    @Test
    @EnableFlags(FLAG_FALLBACK_REVEAL_ANIMATION)
    fun homeVisibilityChangeListener_handleDesktopVisibilityOnlyChanges_returnsFalse() {
        transitionManager = QuickstepTransitionManager(launcher)
        val listener = transitionManager.mHomeVisibilityChangeListener

        assertThat(listener.handleDesktopVisibilityOnlyChanges()).isFalse()
    }

    @Test
    @EnableFlags(FLAG_FALLBACK_REVEAL_ANIMATION)
    fun onHomeVisibilityChanged_whenSkipHomeRevealAnimationTrue_doesNotStartRevealAnimation() {
        whenever(launcher.isInState(NORMAL)).thenReturn(true)
        transitionManager = QuickstepTransitionManager(launcher)
        val listener = transitionManager.mHomeVisibilityChangeListener

        listener.onHomeVisibilityChanged(
            /* isVisible = */ true,
            /* keyguardGoingAwayOrWaking = */ false,
            /* behindDesktop = */ false,
            /* skipHomeRevealAnimation = */ true,
        )

        assertThat(transitionManager.mIsLauncherAnimating).isFalse()
    }

    @Test
    @EnableFlags(FLAG_FALLBACK_REVEAL_ANIMATION)
    fun onHomeVisibilityChanged_whenNotVisible_doesNotStartRevealAnimation() {
        whenever(launcher.isInState(NORMAL)).thenReturn(true)
        transitionManager = QuickstepTransitionManager(launcher)
        val listener = transitionManager.mHomeVisibilityChangeListener

        listener.onHomeVisibilityChanged(
            /* isVisible = */ false,
            /* keyguardGoingAwayOrWaking = */ false,
            /* behindDesktop = */ false,
            /* skipHomeRevealAnimation = */ false,
        )

        assertThat(transitionManager.mIsLauncherAnimating).isFalse()
    }

    @Test
    @EnableFlags(FLAG_FALLBACK_REVEAL_ANIMATION)
    fun onHomeVisibilityChanged_whenKeyguardGoingAwayOrWaking_doesNotStartRevealAnimation() {
        whenever(launcher.isInState(NORMAL)).thenReturn(true)
        transitionManager = QuickstepTransitionManager(launcher)
        val listener = transitionManager.mHomeVisibilityChangeListener

        listener.onHomeVisibilityChanged(
            /* isVisible = */ true,
            /* keyguardGoingAwayOrWaking = */ true,
            /* behindDesktop = */ false,
            /* skipHomeRevealAnimation = */ false,
        )

        assertThat(transitionManager.mIsLauncherAnimating).isFalse()
    }

    @Test
    @EnableFlags(FLAG_FALLBACK_REVEAL_ANIMATION)
    fun onHomeVisibilityChanged_whenNotInNormalState_doesNotStartRevealAnimation() {
        whenever(stateManager.state).thenReturn(ALL_APPS)
        whenever(launcher.isInState(NORMAL)).thenReturn(false)
        transitionManager = QuickstepTransitionManager(launcher)
        val listener = transitionManager.mHomeVisibilityChangeListener

        listener.onHomeVisibilityChanged(
            /* isVisible = */ true,
            /* keyguardGoingAwayOrWaking = */ false,
            /* behindDesktop = */ false,
            /* skipHomeRevealAnimation = */ false,
        )

        assertThat(transitionManager.mIsLauncherAnimating).isFalse()
    }

    @Test
    @EnableFlags(FLAG_FALLBACK_REVEAL_ANIMATION)
    fun onHomeVisibilityChanged_whenAlreadyAnimating_doesNotStartRevealAnimation() {
        whenever(launcher.isInState(NORMAL)).thenReturn(true)
        transitionManager = QuickstepTransitionManager(launcher)
        transitionManager.mIsLauncherAnimating = true
        val listener = transitionManager.mHomeVisibilityChangeListener

        listener.onHomeVisibilityChanged(
            /* isVisible = */ true,
            /* keyguardGoingAwayOrWaking = */ false,
            /* behindDesktop = */ false,
            /* skipHomeRevealAnimation = */ false,
        )

        assertThat(transitionManager.mIsLauncherAnimating).isTrue()
    }
}
