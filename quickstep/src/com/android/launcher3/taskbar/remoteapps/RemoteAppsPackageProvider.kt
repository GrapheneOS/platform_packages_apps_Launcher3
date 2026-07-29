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

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.LauncherSettings.Favorites.ITEM_TYPE_CUSTOM_VIEW
import com.android.launcher3.R
import com.android.launcher3.concurrent.annotations.LightweightBackground
import com.android.launcher3.concurrent.annotations.LightweightBackgroundPriority.UI
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.icons.LauncherIconProvider
import com.android.launcher3.icons.LauncherIcons.IconPool
import com.android.launcher3.model.data.WorkspaceItemInfo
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
    private val iconProvider: LauncherIconProvider,
    private val iconPool: IconPool,
    idp: InvariantDeviceProfile,
    private val packageName: String?,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        @LightweightBackground(priority = UI) backgroundExecutor: LooperExecutor,
        simpleBroadcastReceiverFactory: SimpleBroadcastReceiver.Factory,
        daggerSingletonTracker: DaggerSingletonTracker,
        iconProvider: LauncherIconProvider,
        iconPool: IconPool,
        idp: InvariantDeviceProfile,
    ) : this(
        context,
        backgroundExecutor,
        simpleBroadcastReceiverFactory,
        daggerSingletonTracker,
        iconProvider,
        iconPool,
        idp,
        context.getString(R.string.remote_apps_package_name).takeIf { it.isNotEmpty() },
    )

    private val mutableWorkspaceItem = MutableListenableRef<WorkspaceItemInfo?>(null)

    val workspaceItem: ListenableRef<WorkspaceItemInfo?> = mutableWorkspaceItem.asListenable()

    init {
        if (packageName != null) {
            initBroadcastReceiver(daggerSingletonTracker, simpleBroadcastReceiverFactory)
            initInvariantDeviceProfileChangeListener(daggerSingletonTracker, idp)
            updateResources()
        }
    }

    private fun initBroadcastReceiver(
        daggerSingletonTracker: DaggerSingletonTracker,
        simpleBroadcastReceiverFactory: SimpleBroadcastReceiver.Factory,
    ) {
        val receiver =
            simpleBroadcastReceiverFactory.create(
                executor = backgroundExecutor,
                intentConsumer = { updateResources() },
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
    }

    private fun initInvariantDeviceProfileChangeListener(
        daggerSingletonTracker: DaggerSingletonTracker,
        idp: InvariantDeviceProfile,
    ) {
        val listener = InvariantDeviceProfile.OnIDPChangeListener { updateResources() }
        idp.addOnChangeListener(listener)
        daggerSingletonTracker.addCloseable { idp.removeOnChangeListener(listener) }
    }

    fun updateResources() =
        backgroundExecutor.execute {
            val pkgName = packageName ?: return@execute
            val resolveInfo = findResolveInfo(pkgName)
            val workspaceItemInfo = createWorkspaceItem(resolveInfo)
            mutableWorkspaceItem.dispatchValue(workspaceItemInfo)
        }

    private fun findResolveInfo(packageName: String): ResolveInfo? {
        val intent = Intent(REMOTE_APPS_INTENT_ACTION).apply { setPackage(packageName) }
        val activities =
            context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_SYSTEM_ONLY)
        return activities.firstOrNull()
    }

    private fun createWorkspaceItem(resolveInfo: ResolveInfo?): WorkspaceItemInfo? {
        if (resolveInfo == null) return null
        val drawable = iconProvider.getIcon(resolveInfo.activityInfo) ?: return null
        val label = resolveInfo.loadLabel(context.packageManager)

        return WorkspaceItemInfo().apply {
            bitmap = iconPool.obtain().use { it.createBadgedIconBitmap(drawable) }
            title = label
            contentDescription = label
            itemType = ITEM_TYPE_CUSTOM_VIEW
            intent = createLaunchIntent(resolveInfo.activityInfo)
        }
    }

    private fun createLaunchIntent(activityInfo: ActivityInfo) =
        Intent(REMOTE_APPS_INTENT_ACTION).apply {
            component = ComponentName(activityInfo.packageName, activityInfo.name)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }

    companion object {
        private const val TAG = "RemoteAppsPackageProvider"

        // Action to show the Remote Apps overlay panel.
        const val REMOTE_APPS_INTENT_ACTION = "android.launcher.action.SHOW_REMOTE_APPS_OVERLAY"

        // Whether the panel should be drawn floating over the icon, or fullscreen.
        const val EXTRA_IS_FULL_SCREEN = "extra_is_full_screen"
    }
}
