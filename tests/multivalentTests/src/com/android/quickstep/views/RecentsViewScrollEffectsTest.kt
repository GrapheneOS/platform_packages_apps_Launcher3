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

import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.launcher3.Flags.FLAG_ENHANCE_OVERVIEW_SCROLL_ANIMATION_FOR_HANDHELD
import com.android.quickstep.views.RecentsViewScrollEffects.Companion.TASK_VIEW_MAX_SCALE
import com.android.quickstep.views.RecentsViewScrollEffects.Companion.TASK_VIEW_MIN_SCALE
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.verify
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class RecentsViewScrollEffectsTest {

    @get:Rule val setFlagsRule = SetFlagsRule()
    private val recentsView =
        mock<RecentsView<*, *>> {
            on { taskWidth } doReturn TASK_WIDTH
            on { pageSpacing } doReturn PAGE_SPACING
        }
    private val scrollEffects = RecentsViewScrollEffects(recentsView)

    @Test
    @EnableFlags(FLAG_ENHANCE_OVERVIEW_SCROLL_ANIMATION_FOR_HANDHELD)
    fun applyCurveScale_taskAtCenter_setsMaxScale() {
        val taskView = mock<TaskView>()
        val index = 0
        whenever(recentsView.getDisplacementFromScreenCenter(index)).thenReturn(0)

        scrollEffects.applyCurveScaleToTaskViews(sequenceOf(index to taskView))

        verify(taskView).curveScale = TASK_VIEW_MAX_SCALE
    }

    @Test
    @EnableFlags(FLAG_ENHANCE_OVERVIEW_SCROLL_ANIMATION_FOR_HANDHELD)
    fun applyCurveScale_taskAtMaxDisplacement_setsMinScale() {
        val taskView = mock<TaskView>()
        val index = 0
        whenever(recentsView.getDisplacementFromScreenCenter(index))
            .thenReturn(SINGLE_PAGE_DISPLACEMENT)

        scrollEffects.applyCurveScaleToTaskViews(sequenceOf(index to taskView))

        verify(taskView).curveScale = TASK_VIEW_MIN_SCALE
    }

    @Test
    @EnableFlags(FLAG_ENHANCE_OVERVIEW_SCROLL_ANIMATION_FOR_HANDHELD)
    fun applyCurveScale_taskAtInterpolatedDisplacement_setsInterpolatedScale() {
        val taskView = mock<TaskView>()
        val index = 0
        val displacement = (0.8 * SINGLE_PAGE_DISPLACEMENT).toInt()
        whenever(recentsView.getDisplacementFromScreenCenter(index)).thenReturn(displacement)

        scrollEffects.applyCurveScaleToTaskViews(sequenceOf(index to taskView))

        val scaleCaptor = argumentCaptor<Float>()
        verify(taskView).curveScale = scaleCaptor.capture()
        assertThat(scaleCaptor.firstValue).isGreaterThan(TASK_VIEW_MIN_SCALE)
        assertThat(scaleCaptor.firstValue).isLessThan(TASK_VIEW_MAX_SCALE)
    }

    companion object {
        private const val TASK_WIDTH = 800
        private const val PAGE_SPACING = 40
        private const val SINGLE_PAGE_DISPLACEMENT = TASK_WIDTH + PAGE_SPACING
    }
}
