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

import android.view.animation.PathInterpolator
import com.android.launcher3.Utilities.mapToRange
import kotlin.math.abs

/**
 * Helper class for managing scrolling effects (scaling and translation) on [TaskView]s in
 * [RecentsView].
 */
class RecentsViewScrollEffects(private val recentsView: RecentsView<*, *>) {

    /**
     * Calculates and applies curve scale to the visible [TaskView]s based on their normalized
     * distance from the screen center.
     */
    fun applyCurveScaleToTaskViews(tasksInRange: Sequence<Pair<Int, TaskView>>) {
        with(recentsView) {
            val minScaleDisplacement = (taskWidth + pageSpacing).toFloat()
            tasksInRange.forEach { (index, taskView) ->
                val distanceFromCenter = abs(getDisplacementFromScreenCenter(index)).toFloat()
                val boundedDistanceFromCenter =
                    distanceFromCenter.coerceAtMost(minScaleDisplacement)
                val taskViewCurveScale =
                    mapToRange(
                        boundedDistanceFromCenter,
                        0f,
                        minScaleDisplacement,
                        TASK_VIEW_MAX_SCALE,
                        TASK_VIEW_MIN_SCALE,
                        TASK_VIEW_SCALE_INTERPOLATOR,
                    )
                taskView.curveScale = taskViewCurveScale
            }
        }
    }

    companion object {
        val TASK_VIEW_SCALE_INTERPOLATOR = PathInterpolator(0.45f, 0.20f, 0.80f, 0.55f)

        const val TASK_VIEW_MIN_SCALE = 0.85f
        const val TASK_VIEW_MAX_SCALE = 1.0f
    }
}
