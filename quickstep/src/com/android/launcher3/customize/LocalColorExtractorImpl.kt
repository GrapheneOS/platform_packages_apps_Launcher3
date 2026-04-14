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
package com.android.launcher3.customize

import android.content.Context
import android.util.SparseIntArray
import android.widget.RemoteViews.ColorResources
import com.android.launcher3.preview.ColorsOverride
import com.android.launcher3.preview.LocalColorExtractor
import javax.inject.Inject

/** System implementation of the color extraction using the hidden [ColorResources] API. */
class LocalColorExtractorImpl @Inject constructor() : LocalColorExtractor() {

    override fun applyColorsOverride(base: Context, override: SparseIntArray): ColorsOverride? =
        ColorResources.createWithOverlay(base, override)?.let {
            it.apply(base)
            ColorsOverrideImpl(it)
        }

    override fun applyColorOverlay(
        base: Context,
        seedColors: IntArray,
        style: Int,
    ): ColorsOverride? =
        ColorResources.createWithOverlay(base, seedColors, style)?.let {
            it.apply(base)
            ColorsOverrideImpl(it)
        }
}
