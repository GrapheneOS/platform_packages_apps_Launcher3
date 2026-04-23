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

package com.android.launcher3.popup

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.platform.test.rule.LimitDevicesRule
import android.platform.test.rule.SkipOnDeviceless
import android.view.DragAndDropPermissions
import android.view.DragEvent
import android.view.LayoutInflater
import android.view.Window
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherState
import com.android.launcher3.dagger.LauncherAppComponent
import com.android.launcher3.homescreenfiles.HomeScreenFilesProvider
import com.android.launcher3.homescreenfiles.HomeScreenFilesUpdate
import com.android.launcher3.integration.util.LauncherActivityScenarioRule
import com.android.launcher3.integration.util.events.ActivityTestEvents.createStateWaiter
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.WorkspaceItemCoordinates
import com.android.launcher3.testutil.rule.TestRules.overrideApplicationInActivity
import com.android.launcher3.util.ApiWrapper
import com.android.launcher3.util.Executors
import com.android.launcher3.util.SandboxApplication
import com.android.launcher3.util.TestUtil
import com.android.tools.dagger.mutation.annotations.BindValue
import com.android.tools.dagger.mutation.annotations.MutatedComponent
import com.google.common.truth.Truth.assertWithMessage
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mock
import org.mockito.Mockito.doNothing
import org.mockito.Mockito.never
import org.mockito.Mockito.spy
import org.mockito.Mockito.verify
import org.mockito.junit.MockitoJUnit
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@SkipOnDeviceless
@MediumTest
@RunWith(AndroidJUnit4::class)
@MutatedComponent(target = LauncherAppComponent::class)
class WorkspaceLongPressOptionsTest {

    companion object {
        const val APPS_OPTION_LABEL = "Apps list"
        const val CREATE_NEW_FOLDER_OPTION_LABEL = "New folder"
        const val PASTE_OPTION_LABEL = "Paste"
        const val TAG = "WorkspaceLongPressOptionsTest"
    }

    @get:Rule val limitDevicesRule = LimitDevicesRule()
    @get:Rule val mockito = MockitoJUnit.rule()
    @get:Rule val app = SandboxApplication().withModelDependency()
    @get:Rule val appOverride = overrideApplicationInActivity(app, mockito)
    @get:Rule val launcherActivity = LauncherActivityScenarioRule<Launcher>()

    @BindValue @Mock lateinit var apiWrapper: ApiWrapper
    @BindValue @Mock lateinit var homeScreenFilesProvider: HomeScreenFilesProvider

    var targetContext: Context = getInstrumentation().targetContext

    @Before
    fun setUp() {
        whenever(homeScreenFilesProvider.onReady()).thenReturn(CompletableFuture())
        app.initDaggerComponent(mutatedComponentBuilder())
    }

    @Test
    fun testLongPressAppsOption() {
        val allAppsStateWaiter = launcherActivity.createStateWaiter(LauncherState.ALL_APPS)
        launcherActivity.executeOnLauncher {
            val appsOption = findOption(it, APPS_OPTION_LABEL)
            assertWithMessage("No option for apps found").that(appsOption).isNotNull()
            appsOption!!.popupAction.invoke(it, ItemInfo(), it.rootView)
        }
        allAppsStateWaiter.waitForSignal(TimeUnit.SECONDS.toMillis(10))
    }

    @Test
    fun testLongPressCreateNewFolderOptionWhenProviderCannotCreateNewFolder() {
        testLongPressCreateNewFolderOption(
            providerCanCreateNewFolder = false,
            expectCreateNewFolderOption = false,
        )
    }

    @Test
    fun testLongPressCreateNewFolderOptionWhenProviderCanCreateNewFolder() {
        testLongPressCreateNewFolderOption(
            providerCanCreateNewFolder = true,
            expectCreateNewFolderOption = true,
        )
    }

    private fun testLongPressCreateNewFolderOption(
        providerCanCreateNewFolder: Boolean,
        expectCreateNewFolderOption: Boolean,
    ) {
        launcherActivity.executeOnLauncher { launcher ->
            // Mock provider.
            with(homeScreenFilesProvider) {
                whenever(canCreateNewFolder()).thenReturn(providerCanCreateNewFolder)
                whenever(createNewFolder(any())).thenReturn(CompletableFuture())
            }

            // Verify option (in-)existence and invoke if applicable.
            val createNewFolderOption = findOption(launcher, CREATE_NEW_FOLDER_OPTION_LABEL)
            when (expectCreateNewFolderOption) {
                false -> {
                    assertWithMessage("Option for create new folder found")
                        .that(createNewFolderOption)
                        .isNull()
                }
                true -> {
                    assertWithMessage("No option for create new folder found")
                        .that(createNewFolderOption)
                        .isNotNull()

                    createNewFolderOption!!
                        .popupAction
                        .invoke(launcher, ItemInfo(), launcher.rootView)

                    val screenId = launcher.workspace.run { getScreenIdForPageIndex(currentPage) }

                    verify(homeScreenFilesProvider)
                        .createNewFolder(
                            HomeScreenFilesUpdate.Extras.builder()
                                .findSpaceStartingFrom(WorkspaceItemCoordinates(screenId))
                                .build()
                        )
                }
            }
        }
    }

    @Test
    fun testLongPressPasteOptionWhenClipboardContainsContentUri() {
        testLongPressPasteOption(
            clipboardContainsContentUri = true,
            providerCanCopyToHomeScreen = true,
            expectPasteOption = true,
        )
        testLongPressPasteOption(
            clipboardContainsContentUri = true,
            providerCanCopyToHomeScreen = false,
            expectPasteOption = false,
        )
    }

    @Test
    fun testLongPressPasteOptionWhenClipboardDoesNotContainContentUri() {
        testLongPressPasteOption(
            clipboardContainsContentUri = false,
            providerCanCopyToHomeScreen = true,
            expectPasteOption = false,
        )
        testLongPressPasteOption(
            clipboardContainsContentUri = false,
            providerCanCopyToHomeScreen = false,
            expectPasteOption = false,
        )
    }

    private fun testLongPressPasteOption(
        clipboardContainsContentUri: Boolean,
        providerCanCopyToHomeScreen: Boolean,
        expectPasteOption: Boolean,
    ) {
        launcherActivity.executeOnLauncher { launcher ->
            val uriList = buildList {
                if (clipboardContainsContentUri) {
                    add(Uri.parse("content://foo/1"))
                    add(Uri.parse("content://foo/2"))
                }
                add(Uri.parse("foo://bar/3"))
                add(Uri.parse("https://foo.com/4"))
            }

            // Initialize clipboard.
            launcher
                .getSystemService(ClipboardManager::class.java)
                ?.setPrimaryClip(
                    ClipData.newPlainText("label", "text").apply {
                        uriList.map(ClipData::Item).forEach(::addItem)
                    }
                )

            // Mock API wrapper.
            whenever(apiWrapper.clipboardContainsContentUri(any()))
                .thenReturn(clipboardContainsContentUri)

            // Mock provider.
            with(homeScreenFilesProvider) {
                whenever(canCopyToHomeScreen()).thenReturn(providerCanCopyToHomeScreen)
                whenever(copyToHomeScreen(any(), any(), anyOrNull())).thenAnswer {
                    val size = it.getArgument<List<Uri>>(0).size
                    List<CompletableFuture<Boolean>>(size) { CompletableFuture() }
                }
            }

            // Verify option (in-)existence and invoke if applicable.
            val pasteOption = findOption(launcher, PASTE_OPTION_LABEL)
            when (expectPasteOption) {
                false -> {
                    assertWithMessage("Option for paste found").that(pasteOption).isNull()
                }
                true -> {
                    assertWithMessage("No option for paste found").that(pasteOption).isNotNull()

                    pasteOption!!.popupAction.invoke(launcher, ItemInfo(), launcher.rootView)

                    val screenId = launcher.workspace.run { getScreenIdForPageIndex(currentPage) }

                    verify(homeScreenFilesProvider)
                        .copyToHomeScreen(
                            uriList =
                                uriList.filter { it.scheme == ContentResolver.SCHEME_CONTENT },
                            extras =
                                HomeScreenFilesUpdate.Extras.builder()
                                    .findSpaceStartingFrom(WorkspaceItemCoordinates(screenId))
                                    .build(),
                            relativeFolderPath = null,
                        )
                }
            }
        }
    }

    @Test
    fun openWidgetPicker_safeMode_returnsFalse() {
        val mockContext = spy(targetContext)

        val pm = mock<PackageManager>()
        whenever(pm.isSafeMode()).thenReturn(true)
        whenever(mockContext.getPackageManager()).thenReturn(pm)

        var result = true
        TestUtil.runOnExecutorSync(Executors.MAIN_EXECUTOR) {
            result = WorkspaceLongPressOptions.openWidgetPicker(mockContext)
        }

        assertFalse(result)
        verify(mockContext, never()).startActivity(any())
    }

    @Test
    fun openWidgetPicker_notSafeMode_notActivity_startsHomeIntentWithExtra() {
        val mockContext = spy(targetContext)

        val pm = mock<PackageManager>()
        whenever(pm.isSafeMode()).thenReturn(false)
        whenever(mockContext.getPackageManager()).thenReturn(pm)
        whenever(mockContext.getPackageName()).thenReturn("com.test")

        doNothing().`when`(mockContext).startActivity(any())

        assertTrue(WorkspaceLongPressOptions.openWidgetPicker(mockContext))

        val intentCaptor = ArgumentCaptor.forClass(Intent::class.java)
        verify(mockContext).startActivity(intentCaptor.capture())

        val intent = intentCaptor.value
        assertEquals(Intent.ACTION_MAIN, intent.action)
        assertTrue(intent.hasCategory(Intent.CATEGORY_HOME))
        assertEquals("com.test", intent.`package`)
        assertTrue(intent.getBooleanExtra(Launcher.EXTRA_OPEN_WIDGET_PICKER, false))
        assertTrue((intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        assertTrue((intent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP) != 0)
    }

    @Test
    fun openWidgetPicker_notSafeMode_isActivity_startsActivityWithoutNewTaskFlag() {
        abstract class MockActivity : Activity() {
            override fun getWindow(): Window? = super<Activity>.getWindow()

            override fun getLayoutInflater(): LayoutInflater = super<Activity>.getLayoutInflater()

            override fun getComponentName(): ComponentName? = super<Activity>.getComponentName()

            override fun requestDragAndDropPermissions(event: DragEvent?): DragAndDropPermissions? =
                super<Activity>.requestDragAndDropPermissions(event)
        }
        val mockActivity = mock<MockActivity>()

        val pm = mock<PackageManager>()
        whenever(pm.isSafeMode()).thenReturn(false)
        whenever(mockActivity.getPackageManager()).thenReturn(pm)
        whenever(mockActivity.getPackageName()).thenReturn("com.test")

        assertTrue(WorkspaceLongPressOptions.openWidgetPicker(mockActivity))

        val intentCaptor = ArgumentCaptor.forClass(Intent::class.java)
        verify(mockActivity).startActivity(intentCaptor.capture())

        val intent = intentCaptor.value
        assertEquals(Intent.ACTION_PICK, intent.action)
        assertEquals("com.test", intent.`package`)
        assertTrue((intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) == 0)
    }

    private fun findOption(launcher: Launcher, label: String): PopupData? =
        WorkspaceLongPressOptions.getAll(launcher).find {
            launcher.getString(it.labelResId) == label
        }
}
