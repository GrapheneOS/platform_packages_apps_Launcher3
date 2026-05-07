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
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.launcher3.util.Executors.UI_HELPER_EXECUTOR
import com.android.launcher3.util.SandboxApplication
import com.android.launcher3.util.SimpleBroadcastReceiver
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@SmallTest
@RunWith(AndroidJUnit4::class)
class RemoteAppsPackageProviderTest {

    @get:Rule val context = SandboxApplication()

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
    fun hasRemoteApps_initiallyFalse() {
        val provider = createRemoteAppsPackageProvider()

        assertThat(provider.hasRemoteApps).isFalse()
    }

    @Test
    fun updateCacheAndNotify_noActivities_keepsItemNull() {
        val provider = createRemoteAppsPackageProvider()

        assertThat(provider.isPackageAvailable.value).isFalse()
        assertThat(provider.hasRemoteApps).isFalse()
    }

    @Test
    fun updatePackageAvailability_withActivities_updatesRef() {
        val resolveInfo = createResolveInfo()
        whenever(mockPackageManager.queryIntentActivities(any<Intent>(), any<Int>()))
            .thenReturn(listOf(resolveInfo))

        val localProvider = createRemoteAppsPackageProvider()
        UI_HELPER_EXECUTOR.submit {}.get()

        assertThat(localProvider.isPackageAvailable.value).isTrue()
    }

    private fun createRemoteAppsPackageProvider() =
        RemoteAppsPackageProvider(
            context = testContext,
            backgroundExecutor = UI_HELPER_EXECUTOR,
            simpleBroadcastReceiverFactory = mockSimpleBroadcastReceiverFactory,
            daggerSingletonTracker = context.appComponent.daggerSingletonTracker,
            packageName = "com.test.package",
        )

    private fun createResolveInfo() =
        ResolveInfo().apply {
            activityInfo =
                ActivityInfo().apply {
                    packageName = "com.test.package"
                    name = "TestActivity"
                    applicationInfo = ApplicationInfo().apply { packageName = "com.test.package" }
                }
        }
}
