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

package com.android.quickstep.dragdrop

import android.content.ClipData
import android.content.ClipDescription
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Point
import android.graphics.PointF
import android.os.UserHandle
import android.util.Log
import android.view.DragEvent
import android.view.View
import androidx.annotation.VisibleForTesting
import com.android.launcher3.Alarm
import com.android.launcher3.OverviewFlags.enableTasksDragAndDropInOverview
import com.android.launcher3.Utilities.getTrimmedStackTrace
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.RecentsViewContainer
import com.android.systemui.shared.recents.model.Task
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject

/** Controller to handle dragging tasks within Overview. */
class TaskViewDragController
@AssistedInject
constructor(@Assisted private val recentsView: RecentsView<*, *>, private val hoverAlarm: Alarm) :
    View.OnDragListener {

    init {
        hoverAlarm.setOnAlarmListener { activeTarget?.onDragHovered() }
    }

    private var draggableView: View? = null
    private var draggedTaskId: Int? = null
    private var activeTarget: DropTarget? = null

    private val attachListener =
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}

            override fun onViewDetachedFromWindow(v: View) {
                reset()
            }
        }

    /** Initiates drag and drop for the specified [task] starting from [taskContentView]. */
    fun startDrag(task: Task, taskContentView: View) {
        if (!enableTasksDragAndDropInOverview()) {
            return
        }
        if (draggableView != null) {
            Log.d(TAG, "Can't start drag, drag operation in progress (task = ${task.key.id})")
            return
        }
        Log.d(TAG, "startDrag() called with: task = ${task.key.id}")
        draggableView = taskContentView
        draggedTaskId = task.key.id
        taskContentView.addOnAttachStateChangeListener(attachListener)

        val clipDescription = ClipDescription(task.titleDescription, arrayOf(MIME_TYPE))

        val intent =
            Intent().apply {
                putExtra(Intent.EXTRA_TASK_ID, task.key.id)
                putExtra(Intent.EXTRA_USER, UserHandle.of(task.key.userId))
            }

        val clipData = ClipData(clipDescription, ClipData.Item(intent))

        val touchPoint = calculateShadowTouchPoint(taskContentView)
        val shadowBuilder = DesktopTaskDragShadowBuilder(taskContentView, touchPoint)

        // Register for drag events to handle the return animation or completion cleanup
        recentsView.setOnDragListener(this)

        taskContentView.apply {
            startDragAndDrop(
                clipData,
                shadowBuilder,
                task,
                View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_OPAQUE,
            )
            visibility = View.INVISIBLE
        }
    }

    private fun calculateShadowTouchPoint(taskView: View): PointF {
        val downPos = recentsView.lastTouchDownPos
        val container: RecentsViewContainer =
            RecentsViewContainer.containerFromContext(recentsView.context)
        val coord = floatArrayOf(downPos.x, downPos.y)
        container.dragLayer.getDescendantCoordRelativeToSelf(recentsView, coord)
        container.dragLayer.mapCoordInSelfToDescendant(taskView, coord)
        val touchX = coord[0]
        val touchY = coord[1]

        return if (
            touchX in 0f..taskView.width.toFloat() && touchY in 0f..taskView.height.toFloat()
        ) {
            PointF(touchX, touchY)
        } else {
            PointF(taskView.width / 2f, taskView.height / 2f)
        }
    }

    override fun onDrag(v: View, event: DragEvent): Boolean {
        return when (event.action) {
            DragEvent.ACTION_DRAG_STARTED -> {
                event.clipDescription.hasMimeType(MIME_TYPE)
            }

            DragEvent.ACTION_DRAG_ENTERED -> {
                onDragEntered(v)
                true
            }

            DragEvent.ACTION_DRAG_EXITED -> {
                onDragExited(v)
                true
            }

            DragEvent.ACTION_DRAG_ENDED -> {
                onDragEnded(event)
                true
            }
            // TODO(b/434939081) handle the remaining events
            else -> false
        }
    }

    private fun onDragEntered(v: View) {
        if (v !is DropTarget) return
        activeTarget = v
        v.onDragEntered()
        hoverAlarm.setAlarm(ENTER_ALARM_DELAY_MS)
    }

    /**
     * Resets the active target state and clears any pending alarms.
     *
     * This is called when the drag leaves a target or when the drag session ends.
     */
    private fun onDragExited(v: View) {
        if (v !is DropTarget) return
        hoverAlarm.cancelAlarm()
        v.onDragExited()
        activeTarget = null
    }

    @VisibleForTesting
    fun getDraggedTaskId(event: DragEvent): Int? =
        draggedTaskId
            ?: (event.localState as? Task)?.key?.id
            ?: event.clipData?.getItemAt(0)?.intent?.getIntExtra(Intent.EXTRA_TASK_ID, -1)

    private fun onDragEnded(event: DragEvent) {
        val taskId = getDraggedTaskId(event)
        Log.d(TAG, "onDragEnded() called with: task = $taskId")
        reset()
    }

    /** Cancels any ongoing drag operation and returns the dragged view to its original desk. */
    fun cancelDrag() {
        if (draggableView != null) {
            Log.d(
                TAG,
                "cancelDrag() called, partial trace:\n${getTrimmedStackTrace("cancelDrag")}",
            )
            draggableView?.cancelDragAndDrop()
            reset()
        }
    }

    /**
     * Resets controller state and clears view references/listeners to prevent leaks upon
     * detachment.
     */
    fun reset() {
        Log.d(TAG, "reset()")
        hoverAlarm.cancelAlarm()
        activeTarget?.onDragEnded()
        activeTarget = null
        draggableView?.removeOnAttachStateChangeListener(attachListener)
        draggableView?.visibility = View.VISIBLE
        draggableView = null
        draggedTaskId = null
        recentsView.setOnDragListener(null)
    }

    /** Custom Shadow Builder that handles precise window-relative touch offsets. */
    private class DesktopTaskDragShadowBuilder(view: View, private val localTouchPoint: PointF) :
        View.DragShadowBuilder(view) {

        override fun onProvideShadowMetrics(size: Point, touch: Point) {
            val shadowView = view
            size.set(shadowView.width, shadowView.height)

            // Clamp touch point within view bounds for stability
            val touchX = localTouchPoint.x.toInt().coerceIn(0, shadowView.width)
            val touchY = localTouchPoint.y.toInt().coerceIn(0, shadowView.height)
            touch.set(touchX, touchY)
        }

        override fun onDrawShadow(canvas: Canvas) {
            view.draw(canvas)
        }
    }

    /** Interface for views that can receive dropped tasks. */
    interface DropTarget {
        /** Called immediately when a drag enters the target's bounds. */
        fun onDragEntered()

        /** Called when a drag has hovered over the target's bounds for a delay. */
        fun onDragHovered()

        /** Called when a drag exits the target's bounds. */
        fun onDragExited()

        /** Called when a drag ends. */
        fun onDragEnded()
    }

    /** Dagger assisted factory for creating [TaskViewDragController]. */
    @AssistedFactory
    interface Factory {
        fun create(recentsView: RecentsView<*, *>): TaskViewDragController
    }

    companion object {
        private const val TAG = "TaskViewDragController"
        const val MIME_TYPE = "application/x-launcher-overview-task"
        private const val ENTER_ALARM_DELAY_MS = 500L
    }
}
