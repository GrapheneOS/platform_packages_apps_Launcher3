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

package com.android.launcher3.backuprestore

import android.database.Cursor
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.model.data.LauncherAppWidgetInfo
import com.android.launcher3.model.data.WorkspaceItemInfo
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

@RunWith(AndroidJUnit4::class)
class LauncherRestoreEventLoggerTest {

    @Test
    fun testGetRestoreFlagString_Completed() {
        val result =
            LauncherRestoreEventLogger.getRestoreFlagString(0, Favorites.ITEM_TYPE_APPLICATION)
        assertThat(result).isEqualTo("RESTORE_COMPLETED")
    }

    @Test
    fun testGetRestoreFlagString_AppFlags() {
        val flags = WorkspaceItemInfo.FLAG_RESTORED_ICON or WorkspaceItemInfo.FLAG_RESTORE_STARTED
        val result =
            LauncherRestoreEventLogger.getRestoreFlagString(flags, Favorites.ITEM_TYPE_APPLICATION)
        assertThat(result).contains("FLAG_RESTORED_ICON")
        assertThat(result).contains("FLAG_RESTORE_STARTED")
        assertThat(result).contains("($flags)")
    }

    @Test
    fun testGetRestoreFlagString_WidgetFlags() {
        val flags =
            LauncherAppWidgetInfo.FLAG_ID_NOT_VALID or LauncherAppWidgetInfo.FLAG_PROVIDER_NOT_READY
        val result =
            LauncherRestoreEventLogger.getRestoreFlagString(flags, Favorites.ITEM_TYPE_APPWIDGET)
        assertThat(result).contains("FLAG_ID_NOT_VALID")
        assertThat(result).contains("FLAG_PROVIDER_NOT_READY")
        assertThat(result).contains("($flags)")
    }

    @Test
    fun testGetColumnValueString_ItemType() {
        val cursor = mock<Cursor>()
        val result =
            LauncherRestoreEventLogger.getColumnValueString(
                cursor,
                Favorites.ITEM_TYPE,
                Favorites.ITEM_TYPE_APPLICATION,
                null,
            )
        assertThat(result).isEqualTo("APP")
    }

    @Test
    fun testGetColumnValueString_Container() {
        val cursor =
            mock<Cursor> {
                on { getColumnIndex(Favorites.CONTAINER) } doReturn 0
                on { getInt(0) } doReturn Favorites.CONTAINER_HOTSEAT
            }
        val result =
            LauncherRestoreEventLogger.getColumnValueString(
                cursor,
                Favorites.CONTAINER,
                Favorites.ITEM_TYPE_APPLICATION,
                null,
            )
        assertThat(result).isEqualTo("hotseat")
    }

    @Test
    fun testGetColumnValueString_Restored() {
        val cursor =
            mock<Cursor> {
                on { getColumnIndex(Favorites.RESTORED) } doReturn 0
                on { getInt(0) } doReturn 0
            }
        val result =
            LauncherRestoreEventLogger.getColumnValueString(
                cursor,
                Favorites.RESTORED,
                Favorites.ITEM_TYPE_APPLICATION,
                null,
            )
        assertThat(result).isEqualTo("RESTORE_COMPLETED")
    }

    @Test
    fun testGetColumnValueString_ProfileId_Personal() {
        val profileId = 10L
        val cursor =
            mock<Cursor> {
                on { getColumnIndex(Favorites.PROFILE_ID) } doReturn 0
                on { getLong(0) } doReturn profileId
            }
        val result =
            LauncherRestoreEventLogger.getColumnValueString(
                cursor,
                Favorites.PROFILE_ID,
                Favorites.ITEM_TYPE_APPLICATION,
                profileId,
            )
        assertThat(result).isEqualTo("$profileId (Personal)")
    }

    @Test
    fun testGetColumnValueString_ProfileId_Work() {
        val profileId = 10L
        val otherId = 11L
        val cursor =
            mock<Cursor> {
                on { getColumnIndex(Favorites.PROFILE_ID) } doReturn 0
                on { getLong(0) } doReturn otherId
            }
        val result =
            LauncherRestoreEventLogger.getColumnValueString(
                cursor,
                Favorites.PROFILE_ID,
                Favorites.ITEM_TYPE_APPLICATION,
                profileId,
            )
        assertThat(result).isEqualTo(otherId.toString())
    }

    @Test
    fun testGetColumnValueString_Other() {
        val columnName = "title"
        val columnValue = "My App"
        val cursor =
            mock<Cursor> {
                on { getColumnIndex(columnName) } doReturn 0
                on { getString(0) } doReturn columnValue
            }
        val result =
            LauncherRestoreEventLogger.getColumnValueString(
                cursor,
                columnName,
                Favorites.ITEM_TYPE_APPLICATION,
                null,
            )
        assertThat(result).isEqualTo(columnValue)
    }

    @Test
    fun testGetColumnValueString_NullValue() {
        val columnName = "title"
        val cursor =
            mock<Cursor> {
                on { getColumnIndex(columnName) } doReturn 0
                on { isNull(0) } doReturn true
            }
        val result =
            LauncherRestoreEventLogger.getColumnValueString(
                cursor,
                columnName,
                Favorites.ITEM_TYPE_APPLICATION,
                null,
            )
        assertThat(result).isEqualTo("null")
    }

    @Test
    fun testGetColumnValueString_MissingColumn() {
        val columnName = "non_existent"
        val cursor = mock<Cursor> { on { getColumnIndex(columnName) } doReturn -1 }
        val result =
            LauncherRestoreEventLogger.getColumnValueString(
                cursor,
                columnName,
                Favorites.ITEM_TYPE_APPLICATION,
                null,
            )
        assertThat(result).isEqualTo("MISSING_COLUMN")
    }
}
