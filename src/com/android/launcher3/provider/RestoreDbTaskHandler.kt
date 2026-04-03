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
package com.android.launcher3.provider

import android.app.backup.BackupManager
import android.appwidget.AppWidgetHost
import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.android.launcher3.Flags
import com.android.launcher3.LauncherFiles
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.celllayout.CellPosMapper
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.logging.FileLog
import com.android.launcher3.model.BgDataModel.ModificationSource.ModelTask
import com.android.launcher3.model.DeviceGridState
import com.android.launcher3.model.ModelDbController
import com.android.launcher3.model.ModelWriterFactory
import com.android.launcher3.model.scheduleTransactionSuspending
import com.android.launcher3.provider.LauncherDbUtils.SQLiteTransaction
import com.android.launcher3.widget.LauncherWidgetHolder
import java.util.function.Consumer
import javax.inject.Inject
import kotlinx.coroutines.runBlocking

/**
 * Handles the restore task for Launcher3. It has the below responsibilities:
 * - Creating and executing the RestoreDbTask
 * - Creating empty DB if restore fails
 * - Cleaning up LauncherPrefs
 */
class RestoreDbTaskHandler
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val launcherPrefs: LauncherPrefs,
    private val modelWriterFactory: ModelWriterFactory,
    private val factory: RestoreDbTask.Factory,
) {

    fun create(): Consumer<ModelDbController> {
        if (!RestoreDbTask.isPending(launcherPrefs)) {
            Log.d(TAG, "No restore task pending, exiting RestoreDbTask")
            return Consumer {}
        }

        // Perform any disk updates before accessing the actual database.
        val deviceGridState = DeviceGridState(context)
        FileLog.d(TAG, "restoreIfNeeded: deviceGridState from context: $deviceGridState")
        removeOldDBs(oldPhoneDbFileName = deviceGridState.dbFile)

        return Consumer { dbController: ModelDbController ->
            if (!performRestore(dbController)) {
                dbController.createEmptyDB()
            }
            // Set is pending to false irrespective of the result, so that it doesn't get
            // executed again.
            launcherPrefs.removeSync(LauncherPrefs.RESTORE_DEVICE)
        }
    }

    private fun performRestore(controller: ModelDbController): Boolean {
        val db = controller.db

        FileLog.d(TAG, "performRestore: starting restore from db")
        try {
            if (Flags.enableRestoredbtaskModelwriterRefactor()) {
                FileLog.d(TAG, "performRestore: Using atomic path (IModelWriter)")
                val modelWriter =
                    modelWriterFactory.create(
                        verifyChanges = false,
                        cellPosMapper = CellPosMapper.DEFAULT,
                        modificationSource = ModelTask,
                        owner = null,
                    )

                runBlocking {
                    modelWriter.scheduleTransactionSuspending { transactionContext ->
                        val writeDao = RestoreDbTaskWriteDao(controller)
                        val transactionWriteDao =
                            RestoreDbTransactionContext(transactionContext, writeDao)
                        val task =
                            factory.create(BackupManager(context), transactionWriteDao, controller)

                        task.sanitizeDB(db)
                        task.restoreAppWidgetIdsIfExists {
                            AppWidgetHost(context, LauncherWidgetHolder.APPWIDGET_HOST_ID)
                        }
                    }
                }
                return true
            }

            FileLog.d(TAG, "performRestore: Using legacy path (SQLiteTransaction)")
            val writeDao = LegacyRestoreDbTaskWriteDao(db)
            SQLiteTransaction(db).use { t ->
                val task = factory.create(BackupManager(context), writeDao, controller)
                task.sanitizeDB(db)
                task.restoreAppWidgetIdsIfExists {
                    AppWidgetHost(context, LauncherWidgetHolder.APPWIDGET_HOST_ID)
                }
                t.commit()
                return true
            }
        } catch (e: Exception) {
            FileLog.e(TAG, "Failed to verify db", e)
            return false
        }
    }

    /** Only keep the last database used on the previous device. */
    @VisibleForTesting
    fun removeOldDBs(oldPhoneDbFileName: String) {
        // At this point idp.dbFile contains the name of the dbFile from the previous phone
        LauncherFiles.GRID_DB_FILES.stream()
            .filter { dbName: String -> dbName != oldPhoneDbFileName }
            .forEach { dbName: String ->
                if (context.deleteDatabase(dbName)) {
                    FileLog.d(TAG, "Removed old grid db file: $dbName")
                }
            }
    }

    companion object {

        // Keep it consistent with RestoreDbTask since it is commonly used filtering logcat
        private const val TAG = "RestoreDbTask"
    }
}
