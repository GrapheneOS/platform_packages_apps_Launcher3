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

import com.android.launcher3.appfunctions.workspace.AppInFolderSpec
import com.android.launcher3.appfunctions.workspace.ErrorCode
import com.android.launcher3.appfunctions.workspace.HotseatItemSpec
import com.android.launcher3.appfunctions.workspace.ItemSelectorSpec
import com.android.launcher3.appfunctions.workspace.WorkspaceItemSpec
import com.android.launcher3.appfunctions.workspace.WorkspaceSpec

/**
 * Validates that an [ItemSelectorSpec] is correctly specified. Responsible for logic to find any
 * existing item placed in the Launcher model.
 *
 * @property selector The selector to validate.
 */
class ItemSelectorValidator(private val selector: ItemSelectorSpec) : SelectorValidator {
    override suspend fun validate(): ValidationResult {
        return if (selector.isComplete()) {
            ValidationResult.Valid
        } else {
            ValidationResult.Invalid(
                message = "Invalid item selector",
                errorCode = ErrorCode(ErrorCode.INVALID_PARAMETERS),
            )
        }
    }
}

/** Returns true if the selector has enough information to identify an item. */
fun ItemSelectorSpec.isComplete(): Boolean {
    return (label != null) ||
        (hotseatRank != null) ||
        (screenIndex != null && x != null && y != null) ||
        (packageName != null && className != null)
}

/** Matches a [WorkspaceItemSpec] at a specific screen index. */
fun ItemSelectorSpec.matchesItemSpec(item: WorkspaceItemSpec, screenIndex: Int): Boolean {
    return matchesItemSpec(
        packageName = item.packageName,
        className = item.className,
        labels = listOf(item.label, item.appLabel, item.title),
        screenIndex = screenIndex,
        x = item.x,
        y = item.y,
        isInDesktop = true,
    )
}

/** Matches a [HotseatItemSpec] at a specific hotseat rank. */
fun ItemSelectorSpec.matchesItemSpec(item: HotseatItemSpec, hotseatRank: Int): Boolean {
    return matchesItemSpec(
        packageName = item.packageName,
        className = item.className,
        labels = listOf(item.label, item.appLabel, item.title),
        hotseatRank = hotseatRank,
        isInHotseat = true,
    )
}

/** Matches an [AppInFolderSpec] */
fun ItemSelectorSpec.matchesItemSpec(item: AppInFolderSpec): Boolean {
    return matchesItemSpec(
        packageName = item.packageName,
        className = item.className,
        labels = listOf(item.label),
    )
}

/**
 * Base matching logic shared across all item types.
 *
 * This function handles the actual property comparison logic of the [ItemSelectorSpec].
 */
fun ItemSelectorSpec.matchesItemSpec(
    packageName: String? = null,
    className: String? = null,
    labels: List<CharSequence?> = emptyList(),
    screenIndex: Int? = null,
    x: Int? = null,
    y: Int? = null,
    hotseatRank: Int? = null,
    isInHotseat: Boolean = false,
    isInDesktop: Boolean = false,
): Boolean {
    return when {
        this.hotseatRank != null -> {
            isInHotseat && this.hotseatRank == hotseatRank
        }
        this.screenIndex != null && this.x != null && this.y != null -> {
            isInDesktop && this.screenIndex == screenIndex && this.x == x && this.y == y
        }
        this.label != null -> {
            labels.any { it?.toString()?.equals(this.label, ignoreCase = true) == true }
        }
        this.packageName != null && this.className != null -> {
            this.packageName == packageName && this.className == className
        }
        else -> false
    }
}

/** Finds an item in the [WorkspaceSpec] matching the [ItemSelectorSpec]. */
fun ItemSelectorSpec.findItem(workspace: WorkspaceSpec): WorkspaceItemSpec? {
    // Targeted workspace search
    if (screenIndex != null && x != null && y != null) {
        val item = workspace.screens.getOrNull(screenIndex)?.items?.find { it.x == x && it.y == y }
        return item?.takeIf { matchesItemSpec(it, screenIndex) } ?: findInFolder(item?.items, x, y)
    }

    // Targeted hotseat search
    hotseatRank?.let { rank ->
        val item = workspace.hotseat.items.getOrNull(rank)
        return item?.takeIf { matchesItemSpec(it, rank) }?.toWorkspaceItemSpec()
            ?: findInFolder(item?.items, -1, -1)
    }

    // Global search fallback
    return findInWorkspace(workspace) ?: findInHotseat(workspace) ?: findInFolders(workspace)
}

private fun ItemSelectorSpec.findInFolder(
    items: List<AppInFolderSpec>?,
    x: Int,
    y: Int,
): WorkspaceItemSpec? {
    return items
        ?.find { matchesItemSpec(it) }
        ?.let { matched ->
            WorkspaceItemSpec(
                packageName = matched.packageName,
                className = matched.className,
                label = matched.label,
                x = x,
                y = y,
                spanX = 1,
                spanY = 1,
            )
        }
}

private fun ItemSelectorSpec.findInWorkspace(workspace: WorkspaceSpec): WorkspaceItemSpec? {
    for ((screenIndex, screen) in workspace.screens.withIndex()) {
        val item = screen.items.find { matchesItemSpec(it, screenIndex) }
        if (item != null) return item
    }
    return null
}

private fun ItemSelectorSpec.findInHotseat(workspace: WorkspaceSpec): WorkspaceItemSpec? {
    for ((index, item) in workspace.hotseat.items.withIndex()) {
        if (matchesItemSpec(item, index)) return item.toWorkspaceItemSpec()
    }
    return null
}

private fun ItemSelectorSpec.findInFolders(workspace: WorkspaceSpec): WorkspaceItemSpec? {
    // Search screens
    for (screen in workspace.screens) {
        for (item in screen.items) {
            findInFolder(item.items, item.x, item.y)?.let {
                return it
            }
        }
    }
    // Search hotseat
    for ((index, item) in workspace.hotseat.items.withIndex()) {
        findInFolder(item.items, -1, -1)?.let {
            return it
        }
    }
    return null
}

/** Converts a [HotseatItemSpec] to a [WorkspaceItemSpec]. */
fun HotseatItemSpec.toWorkspaceItemSpec(): WorkspaceItemSpec {
    return WorkspaceItemSpec(
        appLabel = this.appLabel,
        packageName = this.packageName,
        className = this.className,
        label = this.label,
        category = this.category,
        title = this.title,
        items = this.items,
        x = -1, // Use sentinel for hotseat items
        y = -1,
    )
}

/** Returns true if the [WorkspaceItemSpec] represents a widget. */
val WorkspaceItemSpec.isWidget: Boolean
    get() =
        packageName != null &&
            className != null &&
            (spanX != null || spanY != null || description != null)

/** Returns true if the [WorkspaceItemSpec] represents a folder. */
val WorkspaceItemSpec.isFolder: Boolean
    get() = items != null

/** Returns true if this item is allowed to be placed inside a folder. */
val WorkspaceItemSpec.canBeInFolder: Boolean
    get() = !isWidget && !isFolder
