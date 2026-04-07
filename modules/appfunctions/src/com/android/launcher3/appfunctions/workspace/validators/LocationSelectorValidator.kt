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
package com.android.launcher3.appfunctions.workspace.validators

import com.android.launcher3.appfunctions.workspace.ErrorCode
import com.android.launcher3.appfunctions.workspace.LocationSelectorSpec
import com.android.launcher3.appfunctions.workspace.WorkspaceRepository
import com.android.launcher3.appfunctions.workspace.WorkspaceSpec

/** Returns true if the hotseat rank is occupied by an item. */
fun WorkspaceSpec.isHotseatRankOccupied(rank: Int): Boolean {
    val item = hotseat.items.getOrNull(rank) ?: return false
    return item.packageName != null || item.items != null || item.title != null
}

/** Validates a [LocationSelectorSpec]. */
class LocationSelectorValidator(
    private val locationSelector: LocationSelectorSpec,
    private val repository: WorkspaceRepository,
) : SelectorValidator {
    override suspend fun validate(): ValidationResult {
        val workspace = repository.getWorkspace()

        return when {
            locationSelector.isCoordinates -> locationSelector.validateCoordinates(workspace)
            locationSelector.isFirstAvailable -> locationSelector.validateFirstAvailable(workspace)
            locationSelector.isHotseat -> locationSelector.validateHotseat(workspace)
            else ->
                ValidationResult.Invalid(
                    "Invalid location selector",
                    ErrorCode(ErrorCode.INVALID_PARAMETERS),
                )
        }
    }
}

private val LocationSelectorSpec.isCoordinates: Boolean
    get() = screenIndex != null && x != null && y != null

private val LocationSelectorSpec.isFirstAvailable: Boolean
    get() = firstAvailableScreenIndex != null && searchFrom != null

private val LocationSelectorSpec.isHotseat: Boolean
    get() =
        rank != null ||
            (screenIndex == null &&
                x == null &&
                y == null &&
                firstAvailableScreenIndex == null &&
                searchFrom == null)

private fun LocationSelectorSpec.validateCoordinates(workspace: WorkspaceSpec): ValidationResult {
    if (screenIndex!! !in workspace.screens.indices) {
        return ValidationResult.Invalid(
            "Target screen not found",
            ErrorCode(ErrorCode.SCREEN_NOT_FOUND),
        )
    }
    val screen = workspace.screens[screenIndex!!]
    val isOccupied =
        screen.items.any { item ->
            val spanX = item.spanX ?: 1
            val spanY = item.spanY ?: 1
            x!! >= item.x && x < item.x + spanX && y!! >= item.y && y < item.y + spanY
        }
    if (isOccupied) {

        return ValidationResult.Invalid(
            "Target location is occupied",
            ErrorCode(ErrorCode.LOCATION_OCCUPIED),
        )
    }
    return ValidationResult.Valid
}

private fun LocationSelectorSpec.validateFirstAvailable(
    workspace: WorkspaceSpec
): ValidationResult {
    if (firstAvailableScreenIndex!! !in workspace.screens.indices) {
        return ValidationResult.Invalid(
            "Target screen not found",
            ErrorCode(ErrorCode.SCREEN_NOT_FOUND),
        )
    }
    return ValidationResult.Valid
}

private fun LocationSelectorSpec.validateHotseat(workspace: WorkspaceSpec): ValidationResult {
    if (rank != null) {
        val maxHotseatSize = workspace.columns ?: 5
        if (rank >= maxHotseatSize) {
            return ValidationResult.Invalid(
                "Target hotseat location is out of bounds",
                ErrorCode(ErrorCode.INVALID_PARAMETERS),
            )
        }
        if (workspace.isHotseatRankOccupied(rank)) {
            return ValidationResult.Invalid(
                "Target hotseat location is occupied",
                ErrorCode(ErrorCode.LOCATION_OCCUPIED),
            )
        }
    }
    return ValidationResult.Valid
}
