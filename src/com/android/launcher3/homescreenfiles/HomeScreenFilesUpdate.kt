/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.launcher3.homescreenfiles

import android.net.Uri
import android.os.UserHandle
import com.android.launcher3.Workspace
import com.android.launcher3.model.WorkspaceItemSpaceFinder
import com.android.launcher3.model.data.ItemInfoWithIcon.FLAG_DISABLED_FILE_SYSTEM_NOT_READY
import com.android.launcher3.model.data.WorkspaceItemCoordinates
import java.util.concurrent.CompletableFuture

/**
 * Represents an update to file items shown on the home screen.
 *
 * If this update is a delayed initialization of all file items, any files absent from the update
 * will be removed from the workspace. Additionally, any file items which have already been
 * initialized as indicated by the absence of the [FLAG_DISABLED_FILE_SYSTEM_NOT_READY] runtime
 * status flag are ignored.
 *
 * @param filesByUri The collection of file items that were updated.
 * @param user The user for which file items were updated.
 * @param extras Used to apply special behaviors/properties when updating the launcher model.
 */
data class HomeScreenFilesUpdate(
    val filesByUri: CompletableFuture<Map<Uri, HomeScreenFile?>>,
    val user: UserHandle,
    val extras: Extras,
) {
    /**
     * Used to apply special behaviors/properties when updating the launcher model.
     *
     * @param findSpaceStartingFrom Coords passed to [WorkspaceItemSpaceFinder] when adding items.
     * @param isDelayedInit Whether this update is a delayed initialization of all file items.
     */
    data class Extras
    private constructor(
        val findSpaceStartingFrom: WorkspaceItemCoordinates,
        val isDelayedInit: Boolean,
    ) {
        companion object {
            @JvmStatic fun builder() = Builder()
        }

        private constructor(
            builder: Builder
        ) : this(builder.findSpaceStartingFrom, builder.isDelayedInit)

        // NOTE: We use the builder pattern because [Extras] are predominantly created from Java
        // which does not benefit from kotlin's support for default arguments. Using @JvmOverloads
        // would be onerous as the number of possible extras continues to grow.
        class Builder {
            var findSpaceStartingFrom: WorkspaceItemCoordinates =
                WorkspaceItemCoordinates(screenId = Workspace.FIRST_SCREEN_ID, cellX = 0, cellY = 0)
                private set

            var isDelayedInit: Boolean = false
                private set

            fun build() = Extras(this)

            fun isDelayedInit(v: Boolean) = apply { isDelayedInit = v }

            fun findSpaceStartingFrom(v: WorkspaceItemCoordinates) = apply {
                findSpaceStartingFrom = v
            }
        }
    }
}
