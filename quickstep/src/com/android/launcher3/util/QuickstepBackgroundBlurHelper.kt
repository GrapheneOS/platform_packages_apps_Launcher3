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

package com.android.launcher3.util

import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Path
import android.graphics.Picture
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import android.view.View.LAYER_TYPE_HARDWARE
import android.view.View.LAYER_TYPE_NONE
import androidx.core.view.allViews
import com.android.internal.graphics.drawable.BackgroundBlurDrawable
import com.android.launcher3.R
import com.android.launcher3.Utilities.shouldReduceWorkspaceBlurUsage
import com.android.launcher3.dagger.ActivityContextSingleton
import com.android.launcher3.folder.Folder
import com.android.launcher3.graphics.PathWrapper
import com.android.launcher3.util.BlurBackgroundHelper.Companion.isHomescreenBlurFlagEnabled
import com.android.launcher3.views.ActivityContext
import javax.inject.Inject
import javax.inject.Named

/**
 * Quickstep implementation of the helper class that creates and updates the blur drawable used for
 * folders and the homescreen popup.
 */
@ActivityContextSingleton
class QuickstepBackgroundBlurHelper
@Inject
constructor(
    private val activityContext: ActivityContext,
    @Named(WindowBlurStateConstants.WINDOW_BLUR_STATE) private val blurState: ListenableRef<Boolean>,
) : BlurBackgroundHelper() {

    private val folderBlurRadius =
        activityContext.asContext().resources.getDimension(R.dimen.folder_blur_radius)

    private val cornerRadius = Themes.getDialogCornerRadius(activityContext.asContext())
    private val workspaceSnapshot = Picture()
    private val workspaceBlurRenderNode = RenderNode("workspaceBlur")
    private val workspaceBlurRenderNodeOutline = Outline()
    private val bounds = Rect()
    private val folderBlurDrawable: BackgroundBlurDrawable? by lazy {
        if (!isBlurEnabled()) null
        else
            activityContext.dragLayer.getViewRootImpl().createBackgroundBlurDrawable()?.apply {
                setBlurRadius(folderBlurRadius.toInt())
                setVisible(false, false)
            }
    }
    private var isTakingSnapshot = false

    override fun createBlurDrawable(
        view: View,
        blurRadius: Int,
        topCornerRadius: Float,
        bottomCornerRadius: Float,
    ): Drawable? {
        return view.viewRootImpl.createBackgroundBlurDrawable().apply {
            setBlurRadius(blurRadius)
            setCornerRadius(
                topCornerRadius,
                topCornerRadius,
                bottomCornerRadius,
                bottomCornerRadius,
            )
            setVisible(false, false)
        }
    }

    override fun prepareToOpenFolder(folder: Folder) {
        if (!isBlurEnabled()) {
            return
        }
        folderCloseComplete()

        val folderIcon = folder.folderIcon
        val folderNameVisibility: Int = folderIcon.folderName.visibility
        val isIconVisible = folderIcon.iconVisible

        folderIcon.setTextVisible(false)
        folderIcon.setIconVisible(false)

        val openedFolder = Folder.getOpen(activityContext)
        val folderVisibility = openedFolder?.visibility ?: View.VISIBLE
        openedFolder?.visibility = View.INVISIBLE

        var reassignedViews: List<View> = emptyList()
        try {
            val dragLayer = activityContext.dragLayer
            isTakingSnapshot = true
            // Workaround for using the Picture API to draw hardware layer content when
            // drawsWithRenderNode is false
            reassignedViews =
                activityContext.dragLayer.allViews
                    .filter { it.layerType == LAYER_TYPE_HARDWARE }
                    .onEach { it.setLayerType(LAYER_TYPE_NONE, null) }
                    .toList()
            dragLayer.draw(
                workspaceSnapshot.beginRecording(dragLayer.getWidth(), dragLayer.getHeight())
            )
            workspaceSnapshot.endRecording()
        } finally {
            reassignedViews.forEach { v -> v.setLayerType(LAYER_TYPE_HARDWARE, null) }
            isTakingSnapshot = false
        }

        folderIcon.folderName.visibility = folderNameVisibility
        folderIcon.setIconVisible(isIconVisible)

        openedFolder?.visibility = folderVisibility

        workspaceSnapshot.draw(workspaceBlurRenderNode.beginRecording())
        workspaceBlurRenderNode.setPosition(0, 0, workspaceSnapshot.width, workspaceSnapshot.height)
        workspaceBlurRenderNode.endRecording()
    }

    override fun drawFolderBlur(canvas: Canvas, pathWrapper: PathWrapper?, view: View) {
        if (!isBlurEnabled() || isTakingSnapshot) {
            return
        }

        drawCrossWindowBlur(canvas, pathWrapper, view)
        drawWorkspaceBlur(canvas, pathWrapper?.path, view)
    }

    private fun drawWorkspaceBlur(canvas: Canvas, path: Path?, view: View) {
        if (!workspaceBlurRenderNode.hasDisplayList()) {
            return
        }

        workspaceBlurRenderNode.translationX = -view.left.toFloat()
        // Cannot use Folder#getTranslationY() directly because we reset it to 0 before animating
        // in KeyboardInsetAnimationCallback. Each of the frame of the animation setTranslationY(),
        // but that doesn't trigger a BackgroundBlurDrawable update. The best solution here is to
        // to set the final translationY in onApplyWindowInsets and call it a day.
        workspaceBlurRenderNode.translationY = -view.top.toFloat() - folderTranslationYFromIme

        if (path != null && !path.isEmpty) {
            workspaceBlurRenderNodeOutline.setPath(path)
            workspaceBlurRenderNodeOutline.mPath.offset(view.left.toFloat(), view.top.toFloat())
        } else {
            workspaceBlurRenderNodeOutline.setRoundRect(
                view.left,
                view.top,
                view.right,
                view.bottom,
                cornerRadius,
            )
        }
        workspaceBlurRenderNodeOutline.offset(0, folderTranslationYFromIme.toInt())
        workspaceBlurRenderNode.setOutline(workspaceBlurRenderNodeOutline)
        workspaceBlurRenderNode.setClipToOutline(true)

        workspaceBlurRenderNode.setRenderEffect(
            RenderEffect.createBlurEffect(folderBlurRadius, folderBlurRadius, Shader.TileMode.CLAMP)
        )
        canvas.drawRenderNode(workspaceBlurRenderNode)
    }

    private fun drawCrossWindowBlur(canvas: Canvas, pathWrapper: PathWrapper?, view: View) {
        val d = folderBlurDrawable ?: return

        d.setVisible(true, false)
        if (pathWrapper != null) {
            pathWrapper.bounds.roundOut(bounds)
            d.bounds = bounds
            d.setCornerRadius(pathWrapper.cornerRadius)
        } else {
            d.setBounds(0, 0, view.width, view.height)
            d.setCornerRadius(cornerRadius)
        }
        d.draw(canvas)
    }

    override fun folderCloseComplete() {
        if (workspaceBlurRenderNode.hasDisplayList()) {
            workspaceBlurRenderNode.discardDisplayList()
        }
        folderBlurDrawable?.setVisible(false, false)
    }

    override fun isBlurEnabled(): Boolean {
        return !shouldReduceWorkspaceBlurUsage(activityContext.asContext()) &&
            isHomescreenBlurFlagEnabled() &&
            blurState.value
    }
}
