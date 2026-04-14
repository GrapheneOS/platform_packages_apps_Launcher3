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

package com.android.launcher3.touch

import android.graphics.Rect
import android.graphics.Region
import android.view.MotionEvent
import android.view.TouchDelegate
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo.TouchDelegateInfo

/**
 * [TouchDelegate] implementation that combines multiple touch delegates. Touch events are
 * dispatched to the first delegate that consumes the event.
 */
class TouchDelegateGroup(private val touchDelegates: Map<TouchDelegate, View>, parent: View?) :
    TouchDelegate(Rect(), parent) {
    override fun onTouchEvent(event: MotionEvent): Boolean {
        for (touchDelegate in touchDelegates.keys) {
            if (touchDelegate.onTouchEvent(event)) {
                return true
            }
        }
        return false
    }

    override fun onTouchExplorationHoverEvent(event: MotionEvent): Boolean {
        for (touchDelegate in touchDelegates.keys) {
            if (touchDelegate.onTouchExplorationHoverEvent(event)) {
                return true
            }
        }
        return false
    }

    override fun getTouchDelegateInfo(): TouchDelegateInfo {
        val targetMap: MutableMap<Region, View?> = HashMap()
        for (touchDelegate in touchDelegates.keys) {
            val touchDelegateInfo = touchDelegate.touchDelegateInfo
            for (i in 0..<touchDelegateInfo.regionCount) {
                targetMap[touchDelegateInfo.getRegionAt(i)] = touchDelegates[touchDelegate]
            }
        }
        return TouchDelegateInfo(targetMap)
    }
}
