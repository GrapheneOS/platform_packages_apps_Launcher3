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

package com.android.launcher3.homescreenfiles

import android.content.Context
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.homescreenfiles.FileOperationServiceProxy.Method
import com.android.launcher3.homescreenfiles.FileOperationServiceProxy.Method.COPY
import com.android.launcher3.homescreenfiles.FileOperationServiceProxy.Method.COPY_OR_MOVE
import com.android.launcher3.logging.StatsLogManager
import com.android.launcher3.logging.StatsLogManager.LauncherEvent.LAUNCHER_HOME_SCREEN_FILES_COPY_OR_MOVE_TO_HOME_SCREEN_ATTEMPT
import com.android.launcher3.logging.StatsLogManager.LauncherEvent.LAUNCHER_HOME_SCREEN_FILES_COPY_OR_MOVE_TO_HOME_SCREEN_RESULT
import com.android.launcher3.logging.StatsLogManager.LauncherEvent.LAUNCHER_HOME_SCREEN_FILES_COPY_TO_HOME_SCREEN_ATTEMPT
import com.android.launcher3.logging.StatsLogManager.LauncherEvent.LAUNCHER_HOME_SCREEN_FILES_COPY_TO_HOME_SCREEN_RESULT
import com.android.launcher3.logging.StatsLogManager.LauncherEvent.LAUNCHER_HOME_SCREEN_FILES_RENAME_ATTEMPT
import com.android.launcher3.logging.StatsLogManager.LauncherEvent.LAUNCHER_HOME_SCREEN_FILES_RENAME_RESULT
import javax.inject.Inject

/** Used to log stats for the home screen files feature. */
@LauncherAppSingleton
class HomeScreenFilesStats
@Inject
constructor(
    @ApplicationContext context: Context,
    statsLogManagerFactory: StatsLogManager.StatsLogManagerFactory,
) {

    // Used to log stats.
    private val statsLogManager = statsLogManagerFactory.create(context)

    /**
     * Represents the result for a copy/move to home screen attempt. Note that cardinalities are
     * logged so should only be appended to and their meanings should never change.
     */
    enum class CopyOrMoveToHomeScreenResult(val cardinality: Int) {
        COMPLETE_SUCCESS(1),
        PARTIAL_SUCCESS(0),
        FAILURE_DUE_TO_EMPTY_BATCH(-1),
        FAILURE_DUE_TO_FILE_OPERATION_SERVICE_PROXY(-2),
        FAILURE_DUE_TO_MAX_BATCH_SIZE(-3),
        FAILURE_DUE_TO_TEMP_DIR(-4),
        FAILURE_DUE_TO_UNSUPPORTED_URIS(-5),
    }

    /** Logs an attempt to copy/move to home screen. */
    fun logCopyOrMoveToHomeScreenAttempt(method: Method, batchSize: Int) {
        statsLogManager
            .logger()
            .withCardinality(batchSize)
            .log(
                when (method) {
                    COPY -> LAUNCHER_HOME_SCREEN_FILES_COPY_TO_HOME_SCREEN_ATTEMPT
                    COPY_OR_MOVE -> LAUNCHER_HOME_SCREEN_FILES_COPY_OR_MOVE_TO_HOME_SCREEN_ATTEMPT
                }
            )
    }

    /** Logs the result of an attempt to copy/move to home screen. */
    fun logCopyOrMoveToHomeScreenResult(method: Method, result: CopyOrMoveToHomeScreenResult) {
        statsLogManager
            .logger()
            .withCardinality(result.cardinality)
            .log(
                when (method) {
                    COPY -> LAUNCHER_HOME_SCREEN_FILES_COPY_TO_HOME_SCREEN_RESULT
                    COPY_OR_MOVE -> LAUNCHER_HOME_SCREEN_FILES_COPY_OR_MOVE_TO_HOME_SCREEN_RESULT
                }
            )
    }

    /**
     * Represents the result for a rename attempt. Note that cardinalities are logged so should only
     * be appended to and their meanings should never change.
     */
    enum class RenameResult(val cardinality: Int) {
        SUCCESS(1),
        FAILURE_DUE_TO_BACKING_FILE_QUERY(-1),
        FAILURE_DUE_TO_EXCEPTION(-2),
        FAILURE_DUE_TO_MEDIA_PROVIDER(-3),
        FAILURE_DUE_TO_UNSUPPORTED_URI(-4),
    }

    /** Logs an attempt to rename. */
    fun logRenameAttempt() {
        statsLogManager.logger().log(LAUNCHER_HOME_SCREEN_FILES_RENAME_ATTEMPT)
    }

    /** Logs the result for an attempt to rename. */
    fun logRenameResult(result: RenameResult) {
        statsLogManager
            .logger()
            .withCardinality(result.cardinality)
            .log(LAUNCHER_HOME_SCREEN_FILES_RENAME_RESULT)
    }
}
