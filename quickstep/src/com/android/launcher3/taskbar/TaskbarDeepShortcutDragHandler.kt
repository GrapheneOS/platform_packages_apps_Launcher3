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
package com.android.launcher3.taskbar

import android.view.LayoutInflater
import android.view.View
import com.android.launcher3.R
import com.android.launcher3.dragndrop.DragOptions
import com.android.launcher3.model.data.ItemInfoWithIcon
import com.android.launcher3.model.data.WorkspaceItemInfo
import com.android.launcher3.popup.DeepShortcutDragHandler
import com.android.launcher3.popup.PopupContainer
import com.android.launcher3.popup.ui.DeepShortcutPressEvent
import com.android.launcher3.shortcuts.DeepShortcutView
import com.android.launcher3.util.DefaultsValueProvider
import com.android.launcher3.views.BaseDragLayer

/** Handles dragging deep shortcuts from the taskbar. */
class TaskbarDeepShortcutDragHandler(private val context: BaseTaskbarContext) :
    DeepShortcutDragHandler {
    override fun onDeepShortcutLongPress(
        itemInfo: ItemInfoWithIcon,
        event: DeepShortcutPressEvent,
    ) {
        if (DefaultsValueProvider.get(context).isOnDesktop) {
            return
        }
        if (context.dragController.isDragging) {
            return
        }

        if ((itemInfo.runtimeStatusFlags and (ItemInfoWithIcon.FLAG_NOT_PINNABLE)) != 0) {
            return
        }

        val container = PopupContainer.getOpen(context) ?: return

        val iconSize = context.deviceProfile.taskbarProfile.iconSize

        // Create a dummy DeepShortcutView to use the existing drag logic in TaskbarDragController.
        val shortcutView =
            LayoutInflater.from(context).inflate(R.layout.deep_shortcut, container, false)
                as DeepShortcutView
        shortcutView.bubbleText.applyFromWorkspaceItem(itemInfo as WorkspaceItemInfo)
        shortcutView.iconView.background = shortcutView.bubbleText.icon

        shortcutView.visibility = View.INVISIBLE
        val lp =
            BaseDragLayer.LayoutParams(iconSize, iconSize).apply {
                x = (event.offset.x - iconSize / 2).toInt()
                y = (event.offset.y - iconSize).toInt()
                customPosition = true
            }
        context.dragLayer.addView(shortcutView, lp)

        (context.dragController as TaskbarDragController).startDragOnLongClickWithOptions(
            shortcutView,
            /*iconShift*/ null,
            DragOptions().apply { isMouseDrag = event.isMouseDrag },
        )
    }
}
