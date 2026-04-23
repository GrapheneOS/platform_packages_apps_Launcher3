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

package com.android.launcher3.organizer.generator

import android.Manifest
import android.app.usage.UsageStatsManager
import android.content.Context
import androidx.annotation.RequiresPermission
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.model.data.ItemInfo
import javax.inject.Inject

/** A [ItemInfoClassifier] that uses usage statistics to identify the most used apps. */
class MostUsedItemInfoClassifier
@Inject
constructor(@ApplicationContext private val context: Context) : ItemInfoClassifier {

    private val usageStatsManager = context.getSystemService(UsageStatsManager::class.java)

    @RequiresPermission(Manifest.permission.PACKAGE_USAGE_STATS)
    override suspend fun classify(
        items: List<ItemInfo>,
        topics: List<Topic>,
    ): List<TopicClassifiedItem> {
        val mostUsedTopic = topics.find { it.id == "MOST_USED" } ?: return emptyList()

        val endTime = System.currentTimeMillis()
        val beginTime = endTime - USAGE_STATS_PERIOD
        val usageStatsMap =
            usageStatsManager?.queryAndAggregateUsageStats(beginTime, endTime) ?: return emptyList()

        // This algorithm filters out all apps that have usage stats of less than
        // HIGH_CONFIDENCE_THRESHOLD_MS (1 minute) in foreground. We take the top 20 most used apps.
        // If no items meet the minimum usage, we return an empty list.
        val usedItems =
            items.mapNotNull { item ->
                val packageName = item.targetPackage
                val stats = usageStatsMap[packageName]
                val usageTime = stats?.totalTimeInForeground ?: 0L
                if (usageTime >= HIGH_CONFIDENCE_THRESHOLD_MS) {
                    item to usageTime
                } else {
                    null
                }
            }

        if (usedItems.isEmpty()) {
            return emptyList()
        }

        return usedItems
            .sortedByDescending { it.second }
            .take(MAX_MOST_USED_ITEMS)
            .map { (item, _) -> TopicClassifiedItem(item, mostUsedTopic) }
    }

    companion object {
        private const val USAGE_STATS_PERIOD = 1000L * 60 * 60 * 24 // 24 hours
        private const val HIGH_CONFIDENCE_THRESHOLD_MS = 60 * 1000L // 1 minute
        private const val MAX_MOST_USED_ITEMS = 20
    }
}
