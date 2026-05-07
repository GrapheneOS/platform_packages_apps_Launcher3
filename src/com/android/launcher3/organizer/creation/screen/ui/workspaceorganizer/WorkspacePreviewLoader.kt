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

package com.android.launcher3.organizer.creation.screen.ui.workspaceorganizer

import android.graphics.Bitmap
import com.android.launcher3.CellLayout
import com.android.launcher3.Launcher
import com.android.launcher3.concurrent.annotations.LightweightBackgroundContext
import com.android.launcher3.concurrent.annotations.LightweightBackgroundPriority.UI
import com.android.launcher3.icons.BitmapRenderer
import com.android.launcher3.organizer.dagger.OrganizerScope
import javax.inject.Inject
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.withContext

/** Handles lazy loading of workspace page preview bitmaps. */
@OrganizerScope
class WorkspacePreviewLoader
@Inject
constructor(
    @LightweightBackgroundContext(priority = UI)
    private val lightweightBackgroundContext: CoroutineContext
) {

    /**
     * Loads the bitmap for the workspace page at the given [index].
     *
     * @param index The index of the page in the workspace.
     * @return The rendered bitmap, or null if loading failed.
     */
    suspend fun loadPageBitmap(index: Int): Bitmap? =
        withContext(lightweightBackgroundContext) {
            val launcher =
                Launcher.ACTIVITY_TRACKER.getCreatedContext<Launcher>() ?: return@withContext null

            val workspace = launcher.workspace ?: return@withContext null
            val page = workspace.getPageAt(index) as? CellLayout ?: return@withContext null

            if (page.width <= 0 || page.height <= 0) return@withContext null

            BitmapRenderer.createHardwareBitmap(
                page.width / BITMAP_SCALE_FACTOR,
                page.height / BITMAP_SCALE_FACTOR,
            ) { canvas ->
                canvas.scale(CANVAS_SCALE_RATIO, CANVAS_SCALE_RATIO)
                page.draw(canvas)
            }
        }

    companion object {
        private const val BITMAP_SCALE_FACTOR = 4
        private const val CANVAS_SCALE_RATIO = 1f / BITMAP_SCALE_FACTOR
    }
}
