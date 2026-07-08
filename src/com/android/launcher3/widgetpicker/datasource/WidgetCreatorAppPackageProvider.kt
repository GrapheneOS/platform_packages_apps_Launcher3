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

package com.android.launcher3.widgetpicker.datasource

import android.annotation.AnyThread
import android.annotation.WorkerThread
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import com.android.launcher3.BuildConfig
import com.android.launcher3.concurrent.annotations.LightweightBackground
import com.android.launcher3.concurrent.annotations.LightweightBackgroundPriority
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.dagger.LauncherBaseAppComponent
import com.android.launcher3.util.DaggerSingletonObject
import com.android.launcher3.util.DaggerSingletonTracker
import com.android.launcher3.util.Executors.UI_HELPER_EXECUTOR
import com.android.launcher3.util.LooperExecutor
import com.android.launcher3.util.SimpleBroadcastReceiver
import com.google.common.annotations.VisibleForTesting
import javax.annotation.concurrent.ThreadSafe
import javax.inject.Inject

/** Data source for fetching the information about the activity for creating custom widgets. */
@ThreadSafe
interface WidgetCreatorAppPackageProvider {
    /**
     * Returns the [ComponentName] of the activity for creating custom widgets, or `null` if none is
     * available or configured.
     *
     * This method returns a cached value in `O(1)` time and does not perform synchronous Binder IPC
     * calls, making it safe to call from the UI (Main) thread.
     */
    @AnyThread fun get(): ComponentName?

    companion object {
        @JvmField
        val INSTANCE =
            DaggerSingletonObject(LauncherBaseAppComponent::getWidgetCreatorAppPackageProvider)
    }
}

@LauncherAppSingleton
@ThreadSafe
class WidgetCreatorAppPackageProviderImpl
@Inject
constructor(
    @param:ApplicationContext private val appContext: Context,
    tracker: DaggerSingletonTracker?,
    @LightweightBackground(LightweightBackgroundPriority.UI) private val bgExecutor: LooperExecutor,
) : WidgetCreatorAppPackageProvider {

    @VisibleForTesting constructor(appContext: Context) : this(appContext, null, UI_HELPER_EXECUTOR)

    @Volatile private var cachedComponentName: ComponentName? = null
    @Volatile private var isLoaded = false

    /**
     * Broadcast receiver that keeps [cachedComponentName] updated across app installs/removals and
     * performs the initial background pre-fetching via [completionCallback] on [bgExecutor].
     */
    private val receiver =
        SimpleBroadcastReceiver(appContext, bgExecutor) { reload() }
            .register(
                SimpleBroadcastReceiver.packageFilter(
                    /* pkg= */ null,
                    Intent.ACTION_PACKAGE_ADDED,
                    Intent.ACTION_PACKAGE_CHANGED,
                    Intent.ACTION_PACKAGE_REMOVED,
                ),
                completionCallback = { reload() },
            )

    init {
        tracker?.addCloseable(receiver)
    }

    @WorkerThread
    private fun reload() {
        val packageManager = appContext.packageManager
        val flags = if (BuildConfig.IS_STUDIO_BUILD) 0 else PackageManager.MATCH_SYSTEM_ONLY
        val resolveInfos = packageManager.queryIntentActivities(Intent(WIDGET_CREATE_ACTION), flags)
        val activityInfo = resolveInfos.firstOrNull { it.activityInfo != null }?.activityInfo
        cachedComponentName = activityInfo?.let { ComponentName(it.packageName, it.name) }
        isLoaded = true
    }

    @AnyThread
    override fun get(): ComponentName? {
        if (!isLoaded || cachedComponentName == null) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                bgExecutor.execute { reload() }
            } else {
                reload()
            }
        }
        return cachedComponentName
    }

    companion object {
        // Intent action to discover an app activity that allows creating custom widget.
        const val WIDGET_CREATE_ACTION = "com.android.launcher3.widgets.ACTION_CREATE"
    }
}
