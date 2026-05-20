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

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.os.UserHandle
import android.util.Log
import android.widget.Toast
import androidx.annotation.VisibleForTesting
import com.android.launcher3.Flags.enableHomeScreenFilesPerfMitigations
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.LauncherModel
import com.android.launcher3.R
import com.android.launcher3.Workspace
import com.android.launcher3.concurrent.annotations.Ui
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.icons.IconCache
import com.android.launcher3.logging.StatsLogManager
import com.android.launcher3.logging.StatsLogManager.LauncherEvent.LAUNCHER_HOME_SCREEN_FILES_COUNT
import com.android.launcher3.logging.StatsLogManager.LauncherEvent.LAUNCHER_HOME_SCREEN_FILES_MAX_ITEM_COUNT_EXCEEDED
import com.android.launcher3.model.AllAppsList
import com.android.launcher3.model.BgDataModel
import com.android.launcher3.model.ModelTaskController
import com.android.launcher3.model.WorkspaceItemSpaceFinder
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.ItemInfoWithIcon.FLAG_DISABLED_FILE_SYSTEM_NOT_READY
import com.android.launcher3.model.data.WorkspaceItemCoordinates
import com.android.launcher3.model.data.WorkspaceItemInfo
import com.android.launcher3.util.IntSet
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit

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

/**
 * A task which processes updates to file items shown on the home screen.
 *
 * @param context The application context used for stats logging.
 * @param iconCache The cache used to resolve file item icons.
 * @param idp The device profile used to conditionally reserve space for the search container.
 * @param uiExecutorService The executor service for performing work on the UI thread.
 * @param update The update to file items to be processed.
 * @param workspaceItemSpaceFinder The finder used to place any newly created file items.
 * @param statsLogManagerFactory The manager factory used for stats logging.
 */
class HomeScreenFilesUpdateTask
@AssistedInject
constructor(
    @ApplicationContext private val context: Context,
    private val iconCache: IconCache,
    private val idp: InvariantDeviceProfile,
    @Ui private val uiExecutorService: ExecutorService,
    @Assisted @get:VisibleForTesting val update: HomeScreenFilesUpdate,
    private val workspaceItemSpaceFinder: WorkspaceItemSpaceFinder,
    private val statsLogManagerFactory: StatsLogManager.StatsLogManagerFactory,
) : LauncherModel.ModelUpdateTask {

    companion object {
        private const val TAG = "HomeScreenFilesUpdateTask"
        private const val HOME_SCREEN_FILE_ICON_SPAN = 1

        // NOTE: This value is only modifiable for testing purposes.
        @VisibleForTesting var MAX_ITEM_COUNT = HomeScreenFilesProvider.MAX_ITEM_COUNT
    }

    override fun execute(
        taskController: ModelTaskController,
        dataModel: BgDataModel,
        apps: AllAppsList,
    ) {
        val filesByUri = update.filesByUri.get()
        val addedItems = filesByUri.values.filterNotNull().distinct().toMutableList()
        val deletedItems = mutableSetOf<Int>()
        val existingItems = mutableListOf<ItemInfo>()
        val isDelayedInit = update.extras.isDelayedInit

        dataModel
            .updateAndCollectWorkspaceItemInfos(
                update.user,
                { itemInfo ->
                    // NOTE: Updates only affect file system items.
                    if (!itemInfo.isFileSystemItem()) {
                        return@updateAndCollectWorkspaceItemInfos false
                    }

                    existingItems.add(itemInfo)

                    val uri = itemInfo.intent?.data
                    val file = if (uri != null) filesByUri[uri] else null

                    if (file == null) {
                        // NOTE: File items which are absent from an update should only result in
                        // removal from the workspace if: (a) this is a delayed initialization of
                        // all file system items, or (b) we are processing a file item deletion.
                        if (isDelayedInit || filesByUri.containsKey(uri)) {
                            deletedItems.add(itemInfo.id)
                        }
                        return@updateAndCollectWorkspaceItemInfos false
                    }

                    addedItems.remove(file)

                    // NOTE: If a file item is not disabled due to file system readiness, it has
                    // already been initialized and can be ignored during delayed initialization.
                    // This avoids unnecessary rework and interruption of any scheduled animations.
                    if (isDelayedInit && !itemInfo.hasDisabledFileSystemNotReadyFlag()) {
                        return@updateAndCollectWorkspaceItemInfos false
                    }

                    // NOTE: The presence of a file item in an update implies that the file system
                    // is ready so the associated shortcut no longer needs to be disabled.
                    itemInfo.apply(file, forceIconUpdate = true)
                    itemInfo.removeDisabledFileSystemNotReadyFlag()

                    return@updateAndCollectWorkspaceItemInfos true
                },
            )
            .also {
                val updatedItems = it.toMutableList()
                if (enableHomeScreenFilesPerfMitigations()) {
                    enforceMaxItemCount(addedItems, deletedItems, existingItems, updatedItems)
                }
                processUpdatedItems(updatedItems, taskController)
                processDeletedItems(deletedItems, taskController)
                processAddedItems(addedItems, update.extras, taskController)
            }

        if (isDelayedInit) {
            filesByUri.values
                .count { it != null }
                .takeIf { it > 0 }
                ?.let { count ->
                    statsLogManagerFactory
                        .create(context)
                        .logger()
                        .withCardinality(count)
                        .log(LAUNCHER_HOME_SCREEN_FILES_COUNT)
                }
        }
    }

    // NOTE: We intentionally do *not* back-fill when deleting items mid-session because doing so
    // might break CUJs like "restore from trash". Instead, back-filling will only happen during
    // data model initialization.
    private fun enforceMaxItemCount(
        addedItems: MutableList<HomeScreenFile>,
        deletedItems: MutableSet<Int>,
        existingItems: MutableList<ItemInfo>,
        updatedItems: MutableList<ItemInfo>,
    ) {
        val itemCount = existingItems.size + addedItems.size - deletedItems.size
        if (itemCount <= MAX_ITEM_COUNT) {
            return
        }

        var didSortExistingItems = false
        val excessItemCount = itemCount - MAX_ITEM_COUNT

        Log.i(TAG, "Dropping $excessItemCount item(s) to satisfy max item count restriction")

        repeat(excessItemCount) {
            if (addedItems.isNotEmpty()) {
                addedItems.removeLast()
                return@repeat
            }
            if (existingItems.isNotEmpty()) {
                if (!didSortExistingItems) {
                    // NOTE: The `id` field is a proxy for age.
                    existingItems.sortBy(ItemInfo::id)
                    didSortExistingItems = true
                }
                val existingItem = existingItems.removeLast()
                deletedItems.add(existingItem.id)
                updatedItems.remove(existingItem)
                return@repeat
            }
        }

        MaxItemCountExceededToast.showRateLimited(
            context,
            statsLogManagerFactory,
            uiExecutorService,
        )
    }

    private fun processAddedItems(
        addedItems: List<HomeScreenFile>,
        extras: HomeScreenFilesUpdate.Extras,
        taskController: ModelTaskController,
    ) {
        if (addedItems.isEmpty()) {
            return
        }

        val knownItems = ArrayList<ItemInfo>()
        addedItems
            .mapNotNull { file ->
                // NOTE: The icon will be updated when the workspace item is bound to the view
                // hierarchy so we don't need to forcibly update it here.
                runCatching {
                        workspaceItemSpaceFinder.findSpaceForItem(
                            knownItems,
                            /* spanX= */ HOME_SCREEN_FILE_ICON_SPAN,
                            /* spanY= */ HOME_SCREEN_FILE_ICON_SPAN,
                            /* excludedScreens= */ IntSet(),
                            extras.findSpaceStartingFrom,
                        )
                    }
                    .map { coords ->
                        WorkspaceItemInfo()
                            .apply(file, forceIconUpdate = false)
                            .apply(coords::applyTo)
                            .also { knownItems.add(it) }
                    }
                    .getOrElse { exception ->
                        Log.e(TAG, "Failed to find space, discarding item", exception)
                        null
                    }
            }
            .toList()
            .run {
                taskController.getModelWriter().addItemsToDatabase(this)
                taskController.scheduleCallbackTask { it.bindItemsAdded(this) }
            }
    }

    private fun processDeletedItems(deletedItems: Set<Int>, taskController: ModelTaskController) {
        if (deletedItems.isNotEmpty()) {
            taskController.deleteAndBindComponentsRemoved(
                { deletedItems.contains(it?.id) },
                "The file system item no longer exists",
            )
        }
    }

    private fun processUpdatedItems(
        updatedItems: List<ItemInfo>,
        taskController: ModelTaskController,
    ) {
        if (updatedItems.isNotEmpty()) {
            taskController.getModelWriter().run { updatedItems.forEach(::updateItemInDatabase) }
            taskController.bindUpdatedWorkspaceItems(updatedItems)
        }
    }

    private fun WorkspaceItemInfo.apply(file: HomeScreenFile, forceIconUpdate: Boolean) = apply {
        intent = HomeScreenFilesUtils.buildLaunchIntent(file.uri, file)
        itemType = HomeScreenFilesUtils.buildItemType(file)
        title = file.displayName
        user = file.user

        if (forceIconUpdate) {
            // Update icon in cache.
            iconCache.addIconToDBAndMemCache(
                file,
                HomeScreenFilesCachingLogic,
                iconCache.getSerialNumberForUser(file.user),
            )

            // Apply icon from cache.
            iconCache.getTitleAndIcon(this, matchingLookupFlag)
        }
    }

    private fun WorkspaceItemInfo.hasDisabledFileSystemNotReadyFlag(): Boolean =
        (runtimeStatusFlags and FLAG_DISABLED_FILE_SYSTEM_NOT_READY) != 0

    private fun WorkspaceItemInfo.removeDisabledFileSystemNotReadyFlag() {
        runtimeStatusFlags = runtimeStatusFlags and FLAG_DISABLED_FILE_SYSTEM_NOT_READY.inv()
    }

    @AssistedFactory
    interface Factory {
        fun create(update: HomeScreenFilesUpdate): HomeScreenFilesUpdateTask
    }
}

/**
 * Helper to show a rate-limited toast when the max number of items that can be shown on the home
 * screen has been exceeded. Rate-limiting prevents the user from being spammed by the toast while
 * performing bulk file management operations.
 */
@VisibleForTesting
object MaxItemCountExceededToast {

    @VisibleForTesting val SHOW_TIMEOUT_MILLIS = TimeUnit.MINUTES.toMillis(5L)
    @VisibleForTesting var lastShownUptimeMillis = -1L

    @Synchronized
    fun showRateLimited(
        context: Context,
        statsLogManagerFactory: StatsLogManager.StatsLogManagerFactory,
        uiExecutorService: ExecutorService,
    ) {
        val uptimeMillis = SystemClock.uptimeMillis()
        if (uptimeMillis < lastShownUptimeMillis + SHOW_TIMEOUT_MILLIS) {
            return
        }

        lastShownUptimeMillis = uptimeMillis

        statsLogManagerFactory
            .create(context)
            .logger()
            .log(LAUNCHER_HOME_SCREEN_FILES_MAX_ITEM_COUNT_EXCEEDED)

        uiExecutorService.execute {
            Toast.makeText(
                    context,
                    R.string.home_screen_files_max_item_count_exceeded,
                    Toast.LENGTH_SHORT,
                )
                .show()
        }
    }
}
