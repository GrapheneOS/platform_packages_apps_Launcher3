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

import android.content.Intent
import android.view.View
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.LauncherSettings.Favorites.CONTAINER_DESKTOP
import com.android.launcher3.LauncherSettings.Favorites.CONTAINER_HOTSEAT
import com.android.launcher3.R
import com.android.launcher3.Utilities
import com.android.launcher3.logging.StatsLogManager.LauncherEvent
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.repository.HomeScreenRepository
import com.android.launcher3.util.PackageManagerHelper
import com.android.launcher3.util.PackageUserKey
import com.android.launcher3.views.ActivityContext
import javax.inject.Inject

/** Popup action for AppIcon and deep shortcuts */
class IconPopupDataSource @Inject constructor(private val homeRepo: HomeScreenRepository) :
    PopupDataMapper {

    override fun getPopupDataByItemInfo(itemInfo: ItemInfo): List<PopupData> = buildList {

        // App Info
        add(
            PopupData(
                iconResId = R.drawable.info_24px,
                labelResId = R.string.app_info_drop_target_label,
                category = PopupCategory.SYSTEM_SHORTCUT,
                eventId = LauncherEvent.LAUNCHER_SYSTEM_SHORTCUT_APP_INFO_TAP,
                type = "app_info",
                popupAction = { activityContext: ActivityContext, itemInfo: ItemInfo, view: View ->
                    val sourceBounds = Utilities.getViewBounds(view)
                    PackageManagerHelper.startDetailsActivityForInfo(
                        view.context,
                        itemInfo,
                        sourceBounds,
                        activityContext.getActivityLaunchOptions(view, itemInfo).toBundle(),
                    )
                },
            )
        )

        // Widgets
        PackageUserKey.fromItemInfo(itemInfo)?.let { key ->
            if (homeRepo.allWidgets.value.findAllWidgetsForPackageUser(key).isNotEmpty()) {
                add(
                    PopupData(
                        iconResId = R.drawable.widgets_24px,
                        labelResId = R.string.widget_button_text,
                        category = PopupCategory.SYSTEM_SHORTCUT,
                        eventId = LauncherEvent.LAUNCHER_SYSTEM_SHORTCUT_WIDGETS_TAP,
                        type = "widgets",
                        popupAction = { activityContext, _, _ ->
                            AbstractFloatingView.closeAllOpenViews(activityContext)
                            val context = activityContext.asContext()
                            val intent =
                                Intent(Intent.ACTION_PICK)
                                    .putExtra(Intent.EXTRA_PACKAGE_NAME, key.mPackageName)
                                    .putExtra(Intent.EXTRA_USER, key.mUser)
                                    .setPackage(context.packageName)
                            context.startActivity(intent)
                        },
                    )
                )
            }
        }

        // Remove
        if (
            itemInfo.container == CONTAINER_DESKTOP ||
                itemInfo.container == CONTAINER_HOTSEAT ||
                itemInfo.container >= 0
        ) {
            add(PopupDataSource.removeDataSource)
        }
    }
}
