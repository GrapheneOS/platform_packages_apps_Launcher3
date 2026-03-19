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

package com.android.launcher3.organizer.creation.screen.ui.spacecreator.chooselayout

import android.appwidget.AppWidgetProviderInfo
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.android.launcher3.widget.DatabaseWidgetPreviewLoader
import com.android.launcher3.widgetpicker.shared.model.WidgetPreview
import com.android.launcher3.widgetpicker.shared.model.WidgetSizeInfo
import com.android.launcher3.widgetpicker.ui.components.ImageScaledDimensions
import com.android.launcher3.widgetpicker.ui.components.WidgetPreviewHostView
import kotlin.math.roundToInt

/** Renders a different types of preview for an appwidget. */
@Composable
fun WidgetPreview(
    sizeInfo: WidgetSizeInfo,
    widgetInfoPreview: DatabaseWidgetPreviewLoader.WidgetPreviewInfo?,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current

    val widgetRadius = dimensionResource(android.R.dimen.system_app_widget_background_radius)

    val density = LocalDensity.current
    val containerSize =
        with(density) {
            DpSize(sizeInfo.containerWidthPx.toDp(), sizeInfo.containerHeightPx.toDp())
        }

    val preview =
        when {
            widgetInfoPreview == null -> WidgetPreview.PlaceholderWidgetPreview
            widgetInfoPreview.remoteViews != null ->
                WidgetPreview.RemoteViewsWidgetPreview(widgetInfoPreview.remoteViews)

            widgetInfoPreview.providerInfo != null ->
                WidgetPreview.ProviderInfoWidgetPreview(widgetInfoPreview.providerInfo)

            widgetInfoPreview.previewBitmap != null ->
                WidgetPreview.BitmapWidgetPreview(widgetInfoPreview.previewBitmap)

            else -> WidgetPreview.PlaceholderWidgetPreview
        }

    Box(
        modifier =
            modifier
                .wrapContentSize()
                // Preview can be dragged and this container can be clicked. But we don't support
                // keyboard focus as the details is focusable.
                .focusProperties { canFocus = false }
                .clickable(
                    interactionSource = interactionSource,
                    // no ripples for preview taps that toggle the add button.
                    indication = null,
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                }
                .hoverable(interactionSource = interactionSource)
    ) {
        when (preview) {
            is WidgetPreview.PlaceholderWidgetPreview ->
                PlaceholderWidgetPreview(size = containerSize)

            is WidgetPreview.BitmapWidgetPreview ->
                BitmapWidgetPreview(
                    bitmap = preview.bitmap,
                    size = containerSize,
                    widgetRadius = widgetRadius,
                )

            is WidgetPreview.RemoteViewsWidgetPreview -> {
                RemoteViewsWidgetPreview(
                    remoteViews = preview.remoteViews,
                    widgetInfo = widgetInfoPreview!!.providerInfo,
                    sizeInfo = sizeInfo,
                    widgetRadius = widgetRadius,
                )
            }

            is WidgetPreview.ProviderInfoWidgetPreview -> {
                RemoteViewsWidgetPreview(
                    previewLayoutProviderInfo = preview.providerInfo,
                    widgetInfo = widgetInfoPreview!!.providerInfo,
                    sizeInfo = sizeInfo,
                    widgetRadius = widgetRadius,
                )
            }
        }
    }
}

@Composable
fun PlaceholderWidgetPreview(size: DpSize) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.width(size.width).height(size.height),
    ) {}
}

@Composable
private fun BitmapWidgetPreview(bitmap: Bitmap, size: DpSize, widgetRadius: Dp) {
    val density = LocalDensity.current

    val scaledBitmapDimensions by
        remember(bitmap, density, size) {
            derivedStateOf { bitmap.calculateScaledDimensions(density, size, widgetRadius) }
        }

    var imagePositionInParent by remember { mutableStateOf(Offset.Zero) }

    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = null, // only visual (widget details provides the readable info)
        contentScale = ContentScale.FillBounds,
        modifier =
            Modifier.onGloballyPositioned { coordinates ->
                    imagePositionInParent = coordinates.positionInParent()
                }
                // Preview can be dragged / clicked. But we don't support keyboard focus as
                // the details is focusable.
                .width(scaledBitmapDimensions.scaledSizeDp.width)
                .height(scaledBitmapDimensions.scaledSizeDp.height)
                .clip(shape = RoundedCornerShape(scaledBitmapDimensions.scaledRadiusDp)),
    )
}

private fun Bitmap.calculateScaledDimensions(density: Density, size: DpSize, widgetRadius: Dp) =
    with(density) {
        val bitmapSize = DpSize(width = width.toDp(), height = height.toDp())
        val bitmapAspectRatio = bitmapSize.width / bitmapSize.height
        val containerAspectRatio: Float = size.width / size.height

        // Scale by width if image has larger aspect ratio than the container else by
        // height; and avoid cropping the previews.
        val scale =
            if (bitmapAspectRatio > containerAspectRatio) {
                size.width / bitmapSize.width
            } else {
                size.height / bitmapSize.height
            }

        val scaledDpSize =
            DpSize(width = bitmapSize.width * scale, height = bitmapSize.height * scale)
        val scaledPxSize =
            IntSize(
                width = scaledDpSize.width.roundToPx(),
                height = scaledDpSize.height.roundToPx(),
            )
        val scaledRadius = (widgetRadius * scale).coerceAtMost(widgetRadius).value.roundToInt().dp

        ImageScaledDimensions(
            scale = scale,
            scaledSizePx = scaledPxSize,
            scaledSizeDp = scaledDpSize,
            scaledRadiusDp = scaledRadius,
            scaledRadiusPx = scaledRadius.toPx(),
        )
    }

@Composable
private fun RemoteViewsWidgetPreview(
    remoteViews: RemoteViews? = null,
    previewLayoutProviderInfo: AppWidgetProviderInfo? = null,
    widgetInfo: AppWidgetProviderInfo,
    sizeInfo: WidgetSizeInfo,
    widgetRadius: Dp,
) {
    val context = LocalContext.current
    val appWidgetHostView by
        remember(sizeInfo, widgetInfo) {
            derivedStateOf {
                WidgetPreviewHostView(context).apply {
                    setContainerSizePx(
                        IntSize(sizeInfo.containerWidthPx, sizeInfo.containerHeightPx)
                    )
                }
            }
        }

    key(appWidgetHostView) {
        AndroidView(
            modifier =
                Modifier
                    // Preview can be dragged / clicked. But we don't support keyboard focus as
                    // the details is focusable.
                    .focusProperties { canFocus = false }
                    .wrapContentSize()
                    .clip(RoundedCornerShape(widgetRadius)),
            factory = { appWidgetHostView },
            update = { view ->
                // if preview.remoteViews is null, initial layout will render.
                // the databasePreviewLoader overwrites the initial layout in "preview.providerInfo"
                // to be the previewLayout.
                view.setAppWidget(
                    /*appWidgetId=*/ NO_OP_APP_WIDGET_ID,
                    /*info=*/ previewLayoutProviderInfo ?: widgetInfo,
                )
                view.updateAppWidget(remoteViews)
            },
            onReset = {}, // enable reuse ("update" sets the and preview info)
        )
    }
}

// We don't care about appWidgetId since this is a preview.
private const val NO_OP_APP_WIDGET_ID = -1
