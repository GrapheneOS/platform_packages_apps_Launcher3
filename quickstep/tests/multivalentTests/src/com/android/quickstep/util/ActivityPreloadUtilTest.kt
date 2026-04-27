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

package com.android.quickstep.util

import android.content.Context
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.app.displaylib.PerDisplayRepository
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.LauncherPrefs.Companion.RESTORE_DEVICE
import com.android.launcher3.display.DisplayController
import com.android.launcher3.display.LauncherDisplayInfo
import com.android.launcher3.util.LockedUserState
import com.android.launcher3.util.PostUnlockObject
import com.android.quickstep.FallbackWindowInterface
import com.android.quickstep.OverviewComponentObserver
import com.android.quickstep.RecentsAnimationDeviceState
import com.android.quickstep.window.RecentsWindowManager
import com.android.systemui.shared.system.ActivityManagerWrapper
import java.util.concurrent.Executor
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@SmallTest
@RunWith(AndroidJUnit4::class)
class ActivityPreloadUtilTest {
    private val context = mock<Context>()
    private val lockedUserState = mock<LockedUserState>()
    private val deviceStateRepo = mock<PerDisplayRepository<RecentsAnimationDeviceState>>()
    private val deviceState = mock<RecentsAnimationDeviceState>()
    private val overviewComponentObserverPostUnlockObject =
        mock<PostUnlockObject<OverviewComponentObserver>>()
    private val overviewComponentObserver = mock<OverviewComponentObserver>()
    private val displayController = mock<DisplayController>()
    private val uiExecutor = Executor { it.run() }
    private val activityManagerWrapper = mock<ActivityManagerWrapper>()
    private val launcherPrefs = mock<LauncherPrefs>()

    private lateinit var sut: ActivityPreloadUtil

    @Before
    fun setup() {
        whenever(context.displayId).thenReturn(DISPLAY_ID)
        whenever(deviceStateRepo[DISPLAY_ID]).thenReturn(deviceState)

        // Setup default valid state for preloading
        whenever(lockedUserState.isUserUnlocked).thenReturn(true)
        whenever(deviceState.isUserSetupComplete).thenReturn(true)
        whenever(overviewComponentObserverPostUnlockObject.getIfReady())
            .thenReturn(overviewComponentObserver)
        whenever(overviewComponentObserver.overviewIntentIgnoreSysUiState)
            .thenReturn(OVERVIEW_INTENT)

        sut =
            ActivityPreloadUtil(
                lockedUserState,
                deviceStateRepo,
                overviewComponentObserverPostUnlockObject,
                displayController,
                uiExecutor,
                activityManagerWrapper,
                launcherPrefs,
            )
    }

    @Test
    fun skipPreloadWhenLocked() {
        whenever(lockedUserState.isUserUnlocked).thenReturn(false)
        whenever(overviewComponentObserverPostUnlockObject.getIfReady()).thenReturn(null)
        sut.preloadOverviewForTIS(context, fromInit = false)
        verify(activityManagerWrapper, never()).preloadRecentsActivity(any())
    }

    @Test
    fun skipPreloadWhenDeviceStateMissing() {
        whenever(deviceStateRepo[DISPLAY_ID]).thenReturn(null)
        sut.preloadOverviewForTIS(context, fromInit = false)
        verify(activityManagerWrapper, never()).preloadRecentsActivity(any())
    }

    @Test
    fun skipPreloadInButtonNavWithDifferentHome() {
        whenever(deviceState.isButtonNavMode).thenReturn(true)
        whenever(overviewComponentObserver.isHomeAndOverviewSame).thenReturn(false)
        sut.preloadOverviewForTIS(context, fromInit = false)
        verify(activityManagerWrapper, never()).preloadRecentsActivity(any())
    }

    @Test
    fun skipPreloadWhenSetupIncomplete() {
        whenever(deviceState.isUserSetupComplete).thenReturn(false)
        sut.preloadOverviewForTIS(context, fromInit = false)
        verify(activityManagerWrapper, never()).preloadRecentsActivity(any())
    }

    @Test
    fun skipPreloadWhenRestoreDbTaskPending() {
        whenever(launcherPrefs.has(RESTORE_DEVICE)).thenReturn(true)
        sut.preloadOverviewForTIS(context, fromInit = false)
        verify(activityManagerWrapper, never()).preloadRecentsActivity(any())
    }

    @Test
    fun skipPreloadInDesktopFirstMode() {
        val displayInfo =
            mock<LauncherDisplayInfo>().apply { whenever(isInDesktopFirstMode).thenReturn(true) }
        whenever(displayController.getInfoForDisplay(DISPLAY_ID)).thenReturn(displayInfo)
        whenever(overviewComponentObserver.isHomeAndOverviewSame).thenReturn(false)
        sut.preloadOverviewForTIS(context, fromInit = false)
        verify(activityManagerWrapper, never()).preloadRecentsActivity(any())
    }

    @Test
    fun skipPreloadWhenFromInitWithCreatedContainer() {
        val windowInterface =
            mock<FallbackWindowInterface>().apply {
                whenever(createdContainer).thenReturn(mock<RecentsWindowManager>())
            }
        whenever(overviewComponentObserver.getContainerInterface(DISPLAY_ID))
            .thenReturn(windowInterface)
        sut.preloadOverviewForTIS(context, fromInit = true)
        verify(activityManagerWrapper, never()).preloadRecentsActivity(any())
    }

    @Test
    fun executePreloadWhenValid() {
        sut.preloadOverviewForTIS(context, fromInit = false)
        verify(activityManagerWrapper)
            .preloadRecentsActivity(argThat { action == OVERVIEW_INTENT_ACTION })
    }

    @Test
    fun executePreloadForSUWAllSetWhenRestoreDbTaskPending() {
        whenever(launcherPrefs.has(RESTORE_DEVICE)).thenReturn(true)
        sut.preloadOverviewForSUWAllSet(context)
        verify(activityManagerWrapper)
            .preloadRecentsActivity(argThat { action == OVERVIEW_INTENT_ACTION })
    }

    companion object {
        private const val DISPLAY_ID = 10
        private const val OVERVIEW_INTENT_ACTION = "test_action"
        private val OVERVIEW_INTENT = Intent(OVERVIEW_INTENT_ACTION)
    }
}
