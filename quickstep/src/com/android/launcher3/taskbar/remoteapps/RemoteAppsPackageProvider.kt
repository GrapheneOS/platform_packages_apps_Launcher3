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

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.android.launcher3.R
import com.android.launcher3.concurrent.annotations.LightweightBackground
import com.android.launcher3.concurrent.annotations.LightweightBackgroundPriority.UI
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.util.DaggerSingletonTracker
import com.android.launcher3.util.ListenableRef
import com.android.launcher3.util.LooperExecutor
import com.android.launcher3.util.MutableListenableRef
import com.android.launcher3.util.SimpleBroadcastReceiver
import javax.inject.Inject

@LauncherAppSingleton
class RemoteAppsPackageProvider(
    @param:ApplicationContext private val context: Context,
    @param:LightweightBackground(priority = UI) val backgroundExecutor: LooperExecutor,
    simpleBroadcastReceiverFactory: SimpleBroadcastReceiver.Factory,
    daggerSingletonTracker: DaggerSingletonTracker,
    private val packageName: String?,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        @LightweightBackground(priority = UI) backgroundExecutor: LooperExecutor,
        simpleBroadcastReceiverFactory: SimpleBroadcastReceiver.Factory,
        daggerSingletonTracker: DaggerSingletonTracker,
    ) : this(
        context,
        backgroundExecutor,
        simpleBroadcastReceiverFactory,
        daggerSingletonTracker,
        context.getString(R.string.remote_apps_package_name).takeIf { it.isNotEmpty() },
    )

    private val mutableIsPackageAvailable = MutableListenableRef(false)
    val isPackageAvailable: ListenableRef<Boolean> = mutableIsPackageAvailable.asListenable()

    init {
        if (packageName != null) {
            val receiver =
                simpleBroadcastReceiverFactory.create(
                    executor = backgroundExecutor,
                    intentConsumer = { updatePackageAvailability() },
                )
            receiver.register(
                SimpleBroadcastReceiver.packageFilter(
                    packageName,
                    Intent.ACTION_PACKAGE_ADDED,
                    Intent.ACTION_PACKAGE_CHANGED,
                    Intent.ACTION_PACKAGE_REMOVED,
                    Intent.ACTION_PACKAGE_REPLACED,
                )
            )
            daggerSingletonTracker.addCloseable(receiver)
            updatePackageAvailability()
        }
    }

    val hasRemoteApps: Boolean
        get() = isPackageAvailable.value

    private fun updatePackageAvailability() {
        if (packageName == null) return
        backgroundExecutor.execute {
            val activities =
                context.packageManager.queryIntentActivities(
                    Intent(REMOTE_APPS_INTENT_ACTION).apply { setPackage(packageName) },
                    PackageManager.MATCH_SYSTEM_ONLY,
                )
            mutableIsPackageAvailable.dispatchValue(activities.isNotEmpty())
        }
    }

    private companion object {
        const val REMOTE_APPS_INTENT_ACTION = "android.launcher.action.SHOW_REMOTE_APPS_OVERLAY"
    }
}
