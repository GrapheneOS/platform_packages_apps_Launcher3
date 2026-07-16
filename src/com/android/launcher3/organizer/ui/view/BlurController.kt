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

package com.android.launcher3.organizer.ui.view

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.core.graphics.drawable.toDrawable
import com.android.launcher3.R

/** Logic for applying window-level background blurs. */
class BlurController(private val activity: ComponentActivity) {

    private val blurRadius =
        activity.resources.getDimensionPixelSize(R.dimen.home_organizer_background_blur_radius)

    private val dimDrawable = Color.BLACK.toDrawable().apply {
        alpha = 0 // Start fully translucent
    }

    init {
        activity.window.setBackgroundBlurRadius(blurRadius)
        activity.window.setBackgroundDrawable(dimDrawable)
    }

    fun updateBlurAndDim(progress: Float) {
        // Modulates both the background blur opacity and the dark dimming color
        dimDrawable.alpha = (progress * 255 * 0.4f).toInt()
    }
}
