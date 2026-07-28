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

package com.android.launcher3.taskbar.remoteapps

import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.LauncherIconProvider
import com.android.launcher3.icons.LauncherIcons
import com.android.launcher3.util.Executors.UI_HELPER_EXECUTOR
import com.android.launcher3.util.SandboxApplication
import com.android.launcher3.util.SimpleBroadcastReceiver
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@SmallTest
@RunWith(AndroidJUnit4::class)
class RemoteAppsPackageProviderTest {

    @get:Rule val context = SandboxApplication()

    private val mockIconProvider = mock<LauncherIconProvider>()
    private val mockLauncherIcons = mock<LauncherIcons>()
    private val mockIconPool =
        mock<LauncherIcons.IconPool> { on { obtain() } doReturn mockLauncherIcons }
    private val mockIdp = mock<InvariantDeviceProfile>()
    private val mockReceiver = mock<SimpleBroadcastReceiver>()
    private val mockSimpleBroadcastReceiverFactory =
        mock<SimpleBroadcastReceiver.Factory> {
            on { create(any(), any(), any()) } doReturn mockReceiver
        }

    private val mockPackageManager =
        mock<PackageManager> {
            on { queryIntentActivities(any<Intent>(), any<Int>()) } doReturn
                emptyList<ResolveInfo>()
        }

    private val testContext by lazy {
        object : ContextWrapper(context) {
            override fun getPackageManager() = mockPackageManager

            override fun getApplicationContext() = this
        }
    }

    @Test
    fun updateCacheAndNotify_noActivities_keepsItemNull() {
        val provider = createRemoteAppsPackageProvider()

        assertThat(provider.workspaceItem.value).isNull()
    }

    @Test
    fun updateCacheAndNotify_withActivities_updatesResolveInfo() {
        val resolveInfo = createResolveInfo()
        whenever(mockPackageManager.queryIntentActivities(any<Intent>(), any<Int>()))
            .thenReturn(listOf(resolveInfo))
        whenever(mockIconProvider.getIcon(any<ActivityInfo>())).thenReturn(ColorDrawable(Color.RED))

        val localProvider = createRemoteAppsPackageProvider()
        UI_HELPER_EXECUTOR.submit {}.get()

        val item = localProvider.workspaceItem.value
        assertThat(item).isNotNull()
        assertThat(item?.intent?.component?.packageName).isEqualTo(TEST_PACKAGE)
    }

    @Test
    fun updateInvariantDeviceProfileAndNotify_updatesBitmap() {
        val icon = ColorDrawable(Color.RED)
        val resolveInfo = createResolveInfo()

        // Set up mocks.
        whenever(mockIconProvider.getIcon(any<ActivityInfo>())).thenReturn(icon)
        whenever(mockLauncherIcons.createBadgedIconBitmap(eq(icon), any()))
            .thenAnswer { mock<BitmapInfo>() }
        whenever(mockPackageManager.queryIntentActivities(any<Intent>(), any<Int>()))
            .thenReturn(listOf(resolveInfo))

        // Set up provider.
        val provider = createRemoteAppsPackageProvider()
        UI_HELPER_EXECUTOR.submit {}.get()

        // Verify initial item bitmap.
        val initialItem = provider.workspaceItem.value
        assertThat(initialItem).isNotNull()
        assertThat(initialItem?.bitmap).isNotNull()

        // Simulate invariant device profile change.
        val listener = argumentCaptor<InvariantDeviceProfile.OnIDPChangeListener>()
        verify(mockIdp).addOnChangeListener(listener.capture())
        assertThat(listener.firstValue).isNotNull()
        listener.firstValue.onIdpChanged(true)
        UI_HELPER_EXECUTOR.submit {}.get()

        // Verify updated item bitmap.
        val updatedItem = provider.workspaceItem.value
        assertThat(updatedItem).isNotNull()
        assertThat(updatedItem?.bitmap).isNotNull()
        assertThat(updatedItem?.bitmap).isNotSameInstanceAs(initialItem?.bitmap)
    }

    private fun createRemoteAppsPackageProvider() =
        RemoteAppsPackageProvider(
            context = testContext,
            backgroundExecutor = UI_HELPER_EXECUTOR,
            simpleBroadcastReceiverFactory = mockSimpleBroadcastReceiverFactory,
            daggerSingletonTracker = context.appComponent.daggerSingletonTracker,
            iconProvider = mockIconProvider,
            iconPool = mockIconPool,
            idp = mockIdp,
            packageName = TEST_PACKAGE,
        )

    private fun createResolveInfo() =
        ResolveInfo().apply {
            activityInfo =
                ActivityInfo().apply {
                    packageName = TEST_PACKAGE
                    name = TEST_ACTIVITY
                    applicationInfo = ApplicationInfo().apply { packageName = TEST_PACKAGE }
                }
        }

    private companion object {
        const val TEST_PACKAGE = "com.test.package"
        const val TEST_ACTIVITY = "TestActivity"
    }
}
