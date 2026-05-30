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

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.provider.DocumentsContract.Document.MIME_TYPE_DIR
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.launcher3.LauncherSettings.Favorites.ITEM_TYPE_APPLICATION
import com.android.launcher3.LauncherSettings.Favorites.ITEM_TYPE_FILE_SYSTEM_FOLDER
import com.android.launcher3.dagger.LauncherAppComponent
import com.android.launcher3.model.data.WorkspaceItemInfo
import com.android.launcher3.util.ApiWrapper
import com.android.launcher3.util.SandboxApplication
import com.android.tools.dagger.mutation.annotations.BindValue
import com.android.tools.dagger.mutation.annotations.MutatedComponent
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.junit.MockitoJUnit
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/** Tests for [HomeScreenFilesUtils]. */
@SmallTest
@RunWith(AndroidJUnit4::class)
@MutatedComponent(target = LauncherAppComponent::class)
class HomeScreenFilesUtilsTest {

    @get:Rule(order = 1) val mockito = MockitoJUnit.rule()
    @get:Rule(order = 2) val app = SandboxApplication()

    @BindValue @Mock lateinit var apiWrapper: ApiWrapper
    @BindValue @Mock lateinit var fileOperationServiceProxy: FileOperationServiceProxy
    @BindValue @Mock lateinit var homeScreenFilesProvider: HomeScreenFilesProvider

    @Before
    fun setUp() {
        app.initDaggerComponent(mutatedComponentBuilder())
    }

    @Test
    fun testCanPasteFromClipboard() {
        // Case: Not supported by item info.
        testCanPasteFromClipboard(itemType = ITEM_TYPE_APPLICATION, expectCanPaste = false)

        // Case: Not supported by file operation service proxy.
        testCanPasteFromClipboard(
            isSupportedByFileOperationServiceProxy = false,
            expectCanPaste = false,
        )

        // Case: Not supported by home screen files provider.
        testCanPasteFromClipboard(
            isSupportedByHomeScreenFilesProvider = false,
            expectCanPaste = false,
        )

        // Case: Not supported for clipboard contents.
        testCanPasteFromClipboard(isSupportedForClipboardContents = false, expectCanPaste = false)

        // Case: Supported with [null] item info.
        testCanPasteFromClipboard(itemType = null, expectCanPaste = true)

        // Case: Supported with [ITEM_TYPE_FILE_SYSTEM_FOLDER] item info.
        testCanPasteFromClipboard(itemType = ITEM_TYPE_FILE_SYSTEM_FOLDER, expectCanPaste = true)
    }

    private fun testCanPasteFromClipboard(
        itemType: Int? = null,
        isSupportedByFileOperationServiceProxy: Boolean = true,
        isSupportedByHomeScreenFilesProvider: Boolean = true,
        isSupportedForClipboardContents: Boolean = true,
        expectCanPaste: Boolean,
    ) {
        val item = itemType?.let { mock<WorkspaceItemInfo>().apply { this.itemType = itemType } }
        val clipDescription = mock<ClipDescription>()
        val clipData = mock<ClipData>()

        // Mock API wrapper.
        whenever(apiWrapper.containsContentUri(clipDescription))
            .thenReturn(isSupportedForClipboardContents)

        // Mock clipboard.
        app.mockService(
            Context.CLIPBOARD_SERVICE,
            ClipboardManager::class.java,
            mock<ClipboardManager> {
                on { primaryClipDescription } doReturn clipDescription
                on { primaryClip } doReturn clipData
            },
        )

        // Mock file operation service proxy.
        whenever(fileOperationServiceProxy.isSupportedUntrusted(clipDescription))
            .thenReturn(isSupportedByFileOperationServiceProxy)

        // Mock home screen files provider.
        whenever(homeScreenFilesProvider.canCopyToHomeScreen())
            .thenReturn(isSupportedByHomeScreenFilesProvider)

        // Assert expectations.
        assertThat(HomeScreenFilesUtils.canPasteFromClipboard(app, item)).isEqualTo(expectCanPaste)
    }

    @Test
    fun testCopyToClipboard() {
        testCopyToClipboard(useDirectory = false)
        testCopyToClipboard(useDirectory = true)
    }

    private fun testCopyToClipboard(useDirectory: Boolean) {
        val file =
            HomeScreenFile(
                uri = mock(),
                displayName = if (useDirectory) "Folder" else "File",
                mimeType = if (useDirectory) MIME_TYPE_DIR else "text/plain",
                isDirectory = useDirectory,
                user = mock(),
            )

        // Mock clipboard.
        val clipboardManager =
            mock<ClipboardManager>().also { clipboardManager ->
                app.mockService(
                    Context.CLIPBOARD_SERVICE,
                    ClipboardManager::class.java,
                    clipboardManager,
                )
            }

        // Attempt to copy to clipboard.
        assertTrue(HomeScreenFilesUtils.copyToClipboard(app, file))

        // Verify expected clipboard interactions.
        val clipData = argumentCaptor<ClipData>()
        verify(clipboardManager).setPrimaryClip(clipData.capture())
        with(clipData.firstValue) {

            // Verify expected description.
            assertThat(description.label.isEmpty()).isTrue()
            assertThat(description.mimeTypeCount).isEqualTo(1)
            assertThat(description.getMimeType(0)).isEqualTo(file.mimeType)

            // Verify expected item.
            assertThat(itemCount).isEqualTo(1)
            assertThat(getItemAt(0).uri).isEqualTo(file.uri)

            // Verify the description has been marked as supported.
            verify(fileOperationServiceProxy).markSupportedUntrusted(description)
        }
    }
}
