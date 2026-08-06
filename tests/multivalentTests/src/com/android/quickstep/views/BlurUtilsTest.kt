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

package com.android.quickstep.views

import android.app.ActivityManager
import android.app.WindowConfiguration
import android.app.WindowConfiguration.ACTIVITY_TYPE_HOME
import android.app.WindowConfiguration.ACTIVITY_TYPE_STANDARD
import android.graphics.Rect
import android.view.RemoteAnimationTarget
import android.view.SurfaceControl
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.quickstep.RecentsAnimationController
import com.android.quickstep.RemoteAnimationTargets
import com.android.quickstep.RemoteTargetGluer.RemoteTargetHandle
import com.android.quickstep.util.TaskViewSimulator
import com.android.quickstep.util.TransformParams
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/** Tests for [BlurUtils]. */
@RunWith(AndroidJUnit4::class)
class BlurUtilsTest {

    private val recentsView = mock<RecentsView<*, *>>()
    private val recentsAnimationController = mock<RecentsAnimationController>()

    private lateinit var blurUtils: BlurUtils

    @Before
    fun setUp() {
        whenever(recentsView.recentsAnimationController).thenReturn(recentsAnimationController)
        blurUtils = BlurUtils(recentsView)
    }

    @Test
    fun getLowestLiveTileSurfaceBelowRecents_noHandles_returnsNull() {
        whenever(recentsView.remoteTargetHandles).thenReturn(null)

        val lowestSurface = blurUtils.getLowestLiveTileSurfaceBelowRecents()

        assertThat(lowestSurface).isNull()
    }

    @Test
    fun getLowestLiveTileSurfaceBelowRecents_noRecentsAnimationController_returnsNull() {
        whenever(recentsView.recentsAnimationController).thenReturn(null)
        val handle = createRemoteTargetHandle(drawsBelowRecents = true)
        whenever(recentsView.remoteTargetHandles).thenReturn(arrayOf(handle))

        val lowestSurface = blurUtils.getLowestLiveTileSurfaceBelowRecents()

        assertThat(lowestSurface).isNull()
    }

    @Test
    fun getLowestLiveTileSurfaceBelowRecents_filtersOutHomeActivity() {
        val homeHandle =
            createRemoteTargetHandle(drawsBelowRecents = true, activityType = ACTIVITY_TYPE_HOME)
        whenever(recentsView.remoteTargetHandles).thenReturn(arrayOf(homeHandle))

        val lowestSurface = blurUtils.getLowestLiveTileSurfaceBelowRecents()

        assertThat(lowestSurface).isNull()
    }

    @Test
    fun getLowestLiveTileSurfaceBelowRecents_filtersOutNotDrawsBelowRecents() {
        val handle = createRemoteTargetHandle(drawsBelowRecents = false)
        whenever(recentsView.remoteTargetHandles).thenReturn(arrayOf(handle))

        val lowestSurface = blurUtils.getLowestLiveTileSurfaceBelowRecents()

        assertThat(lowestSurface).isNull()
    }

    @Test
    fun getLowestLiveTileSurfaceBelowRecents_noExcludedHandle_returnsSurfaceWithHighestLayerId() {
        val leash1 = mock<SurfaceControl>()
        val leash2 = mock<SurfaceControl>()
        val leash3 = mock<SurfaceControl>()
        whenever(leash1.getLayerId()).thenReturn(1)
        whenever(leash2.getLayerId()).thenReturn(2)
        whenever(leash3.getLayerId()).thenReturn(3)

        val handle1 = createRemoteTargetHandle(leash = leash1, drawsBelowRecents = true)
        val handle2 = createRemoteTargetHandle(leash = leash2, drawsBelowRecents = true)
        val handle3 = createRemoteTargetHandle(leash = leash3, drawsBelowRecents = true)

        whenever(recentsView.remoteTargetHandles).thenReturn(arrayOf(handle1, handle2, handle3))

        val lowestSurface = blurUtils.getLowestLiveTileSurfaceBelowRecents(handleToExclude = null)

        assertThat(lowestSurface).isEqualTo(leash3)
    }

    @Test
    fun getLowestLiveTileSurfaceBelowRecents_excludedHandle_returnsSurfaceWithHighestLayerId() {
        val leash1 = mock<SurfaceControl>()
        val leash2 = mock<SurfaceControl>()
        val leash3 = mock<SurfaceControl>()
        whenever(leash1.getLayerId()).thenReturn(1)
        whenever(leash2.getLayerId()).thenReturn(2)
        whenever(leash3.getLayerId()).thenReturn(3)

        val handle1 = createRemoteTargetHandle(leash = leash1, drawsBelowRecents = true)
        val handle2 = createRemoteTargetHandle(leash = leash2, drawsBelowRecents = true)
        val handle3 = createRemoteTargetHandle(leash = leash3, drawsBelowRecents = true)

        whenever(recentsView.remoteTargetHandles).thenReturn(arrayOf(handle1, handle2, handle3))

        // Exclude handle2
        val lowestSurface =
            blurUtils.getLowestLiveTileSurfaceBelowRecents(handleToExclude = handle2)

        assertThat(lowestSurface).isEqualTo(leash3)
        assertThat(lowestSurface).isNotEqualTo(leash2)
    }

    private fun createRemoteTargetHandle(
        leash: SurfaceControl? = null,
        drawsBelowRecents: Boolean = true,
        activityType: Int = ACTIVITY_TYPE_STANDARD,
    ): RemoteTargetHandle {
        val actualLeash = leash ?: mock<SurfaceControl>()
        val windowConfig = WindowConfiguration()
        windowConfig.setActivityType(activityType)
        val appTarget =
            RemoteAnimationTarget(
                /* taskId= */ 1,
                /* mode= */ RemoteAnimationTarget.MODE_CLOSING,
                /* leash= */ actualLeash,
                /* isTranslucent= */ false,
                /* clipRect= */ null,
                /* contentInsets= */ Rect(),
                /* prefixOrderIndex= */ 0,
                /* position= */ null,
                /* localBounds= */ Rect(),
                /* screenSpaceBounds= */ Rect(),
                /* windowConfig= */ windowConfig,
                /* isNotInRecents= */ false,
                /* startLeash= */ null,
                /* startBounds= */ null,
                /* taskInfo= */ ActivityManager.RunningTaskInfo(),
                /* allowEnterPip= */ false,
            )
        val targetSet =
            RemoteAnimationTargets(
                arrayOf(appTarget),
                emptyArray(),
                emptyArray(),
                RemoteAnimationTarget.MODE_CLOSING,
            )

        val transformParams = mock<TransformParams>()
        whenever(transformParams.targetSet).thenReturn(targetSet)

        val taskViewSimulator = mock<TaskViewSimulator>()
        whenever(taskViewSimulator.drawsBelowRecents).thenReturn(drawsBelowRecents)

        val handle = mock<RemoteTargetHandle>()
        whenever(handle.transformParams).thenReturn(transformParams)
        whenever(handle.taskViewSimulator).thenReturn(taskViewSimulator)

        return handle
    }
}
