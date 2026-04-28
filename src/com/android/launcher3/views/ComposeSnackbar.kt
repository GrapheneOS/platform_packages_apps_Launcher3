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

package com.android.launcher3.views

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.annotation.MainThread
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.times
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.android.launcher3.R
import com.android.launcher3.util.Themes
import com.android.launcher3.util.compose.textStyleFromResource
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

data class SnackbarRequest(
    val dismissTimeout: kotlin.time.Duration,
    val labelString: CharSequence,
    val actionStringResId: Int,
    val onActionClicked: Runnable?,
    val onDismissed: Runnable?,
)

@Composable
fun SnackbarView(
    request: SnackbarRequest,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val context = LocalContext.current
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp

    // Dimensions from resources
    val absoluteMaxWidth = dimensionResource(R.dimen.snackbar_max_width)
    val snackbarHeight = dimensionResource(R.dimen.snackbar_height)
    val maxMargin = dimensionResource(R.dimen.snackbar_max_margin_left_right)
    val minMargin = dimensionResource(R.dimen.snackbar_min_margin_left_right)
    val padding = dimensionResource(R.dimen.snackbar_padding)
    val radius = snackbarHeight / 2

    val textStyle =
        textStyleFromResource(R.style.TextTitle)
            .copy(
                fontSize =
                    with(LocalDensity.current) {
                        dimensionResource(R.dimen.snackbar_max_text_size).toSp()
                    }
            )

    // Get colors from theme
    val accentColor =
        Color(Themes.getAttrColor(context, android.R.attr.colorAccent))
    val labelColor = colorResource(R.color.materialColorOnSurface)
    val backgroundColor =
        Color(
            Themes.getAttrColor(context, android.R.attr.colorPrimary)
        )

    val actionText =
        if (request.actionStringResId != View.NO_ID && request.actionStringResId != 0) {
            context.getString(request.actionStringResId)
        } else null

    val isHovered by interactionSource.collectIsHoveredAsState()

    LaunchedEffect(request, isHovered) {
        if (!isHovered) {
            delay(request.dismissTimeout)
            request.onDismissed?.run()
        }
    }

    Surface(
        shape = RoundedCornerShape(radius),
        color = backgroundColor,
        shadowElevation = dimensionResource(R.dimen.snackbar_elevation),
        modifier =
            Modifier.testTag("snackbar_surface")
                .padding(horizontal = padding)
                .height(snackbarHeight)
                .widthIn(
                    min = (screenWidth - 2 * maxMargin).coerceAtMost(absoluteMaxWidth),
                    max = (screenWidth - 2 * minMargin).coerceAtMost(absoluteMaxWidth),
                )
                .hoverable(interactionSource = interactionSource),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = padding).fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = request.labelString.toString(),
                style = textStyle,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = padding),
            )

            if (actionText != null) {
                TextButton(
                    onClick = { request.onActionClicked?.run() },
                    modifier = Modifier.fillMaxHeight(),
                    contentPadding = PaddingValues(horizontal = padding),
                ) {
                    Text(
                        text = actionText,
                        style = textStyle.copy(letterSpacing = 0.sp),
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                    )
                }
            }
        }
    }
}

object ComposeSnackbar {

    @MainThread
    @JvmStatic
    @JvmOverloads
    fun show(
        activity: ActivityContext,
        labelString: CharSequence,
        actionStringResId: Int = View.NO_ID,
        onDismissed: Runnable? = null,
        onActionClicked: Runnable? = null,
        duration: Int? = null,
    ) {
        val context = activity as Context
        val windowContext =
            context.createWindowContext(
                context.display ?: return,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                null,
            )
        windowContext.setTheme(Themes.getActivityThemeRes(context))
        val windowManager = windowContext.getSystemService(WindowManager::class.java) ?: return

        val params =
            WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT,
            )
        params.gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM

        val dp = activity.deviceProfile
        val res = windowContext.resources
        val marginBottom = res.getDimensionPixelSize(R.dimen.snackbar_margin_bottom)

        val isTaskbarPresent = dp.deviceProperties.taskbarConfiguration.isTaskbarPresent
        val additionalOffset = if (isTaskbarPresent) dp.taskbarOffsetY else 0

        params.y = marginBottom + additionalOffset

        val composeView = ComposeView(windowContext)
        composeView.setViewTreeLifecycleOwner(activity)
        composeView.setViewTreeSavedStateRegistryOwner(activity)

        var observer: DefaultLifecycleObserver? = null
        fun cleanup() {
            if (!composeView.isAttachedToWindow) return
            windowManager.removeView(composeView)
            observer?.let { activity.lifecycle.removeObserver(it) }
        }

        val dismissTimeout =
            (duration?.toLong() ?: Snackbar.getDismissTimeout(activity)).milliseconds

        val request =
            SnackbarRequest(
                dismissTimeout = dismissTimeout,
                labelString = labelString,
                actionStringResId = actionStringResId,
                onActionClicked = {
                    onActionClicked?.run()
                    cleanup()
                },
                onDismissed = {
                    onDismissed?.run()
                    cleanup()
                },
            )

        composeView.setContent { SnackbarView(request = request) }

        windowManager.addView(composeView, params)

        observer =
            object : DefaultLifecycleObserver {
                override fun onDestroy(owner: LifecycleOwner) {
                    cleanup()
                }
            }
        activity.lifecycle.addObserver(observer)
    }
}
