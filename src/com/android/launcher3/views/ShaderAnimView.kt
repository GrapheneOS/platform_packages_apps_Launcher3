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
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewPropertyAnimator
import android.widget.FrameLayout
import androidx.annotation.ColorInt
import androidx.core.animation.AccelerateInterpolator
import androidx.core.animation.ValueAnimator
import androidx.core.graphics.ColorUtils
import com.android.launcher3.R
import com.android.launcher3.Utilities
import com.android.launcher3.util.Themes
import com.android.systemui.surfaceeffects.core.turbulencenoise.TurbulenceNoiseAnimationConfig
import com.android.systemui.surfaceeffects.core.turbulencenoise.TurbulenceNoiseShader
import com.android.systemui.surfaceeffects.view.PaintDrawCallback
import com.android.systemui.surfaceeffects.view.loadingeffect.LoadingEffect
import com.google.android.material.loadingindicator.LoadingIndicator
import java.util.Random

class ShaderAnimView
@JvmOverloads
constructor(
    ctx: Context,
    @ColorInt val shaderBgColor: Int,
    private val waitUntilFocus: Boolean = true,
) : FrameLayout(ContextThemeWrapper(ctx, R.style.Theme_AppCompat)), PaintDrawCallback {

    @ColorInt
    private val shaderColor: Int =
        Themes.getAttrColor(ctx, com.android.internal.R.attr.colorAccentPrimary)

    init {
        setWillNotDraw(false)
        setBackgroundColor(Color.TRANSPARENT)
    }

    var hasFocusTimeStampMs: Long? = null
        private set

    var paint: Paint? = null
    val indicator: LoadingIndicator = LoadingIndicator(context)

    private var paintAlpha = 0
    private var zoomInScale = 1f

    private val paintAlphaAnimator =
        ValueAnimator.ofInt(0, 255).apply {
            duration = FADE_IN_OUT_ANIM_DURATION_MS
            addUpdateListener { paintAlpha = animatedValue as Int }
        }

    private val indicatorAlphaAnimator =
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = FADE_IN_OUT_ANIM_DURATION_MS
            interpolator = AccelerateInterpolator()
            addUpdateListener { indicator?.alpha = animatedValue as Float }
        }

    var started = false

    private var loadingEffect: LoadingEffect? = null

    override fun onDraw(paint: Paint) {
        this.paint = paint
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (loadingEffect == null) {
            loadingEffect =
                LoadingEffect(
                    TurbulenceNoiseShader.Companion.Type.SIMPLEX_NOISE_SIMPLE,
                    createTurbulenceNoiseConfig(w, h),
                    this,
                    null,
                )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (shaderBgColor != Color.TRANSPARENT) {
            canvas.drawColor(ColorUtils.setAlphaComponent(shaderBgColor, 255 - paintAlpha))
        }
        if (waitUntilFocus && !hasWindowFocus()) {
            invalidate()
            return
        }
        if (hasFocusTimeStampMs == null) {
            hasFocusTimeStampMs = SystemClock.elapsedRealtime()
        }

        if (!started) {
            // Start playing shader animation and fade out opaque bg color
            play()
            started = true
        }

        if (!canvas.isHardwareAccelerated) return
        paint?.let {
            it.alpha = paintAlpha
            canvas.drawPaint(it)
        }
    }

    fun finish(durationMs: Long, onDestroyInternal: Runnable) {
        loadingEffect?.finish()
        zoomInAndFadeOutView(indicator, INDICATOR_DISMISS_DURATION).withEndAction {
            removeView(indicator)
        }
        zoomInAndFadeOutView(this, durationMs).withEndAction { onDestroyInternal.run() }
    }

    private fun play() {
        loadingEffect?.play()
        paintAlphaAnimator.start()
        indicator.apply {
            indicatorSize = Utilities.dpToPx(LOADING_INDICATOR_SIZE_DP)
            layoutParams =
                LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    gravity = Gravity.CENTER
                }
            setIndicatorColor(shaderColor)
            alpha = 0f
        }
        // prevent scaling ShaderAnimView affect indicator size
        addView(indicator)
        zoomInScale = 1f
        zoomInSelf(INITIAL_ZOOM_IN_SCALE_DELTA)
        postDelayed({ indicatorAlphaAnimator.start() }, FADE_IN_OUT_ANIM_DURATION_MS)
    }

    private fun zoomInSelf(zoomInScaleDelta: Float) {
        zoomInScale += zoomInScaleDelta
        val zoomOutScale = 1f / zoomInScale

        // Zoom out indicator to offset the zoom in effect set on ShaderAnimView, so that size of
        // indicator stays the same.
        indicator
            .animate()
            .scaleX(zoomOutScale)
            .scaleY(zoomOutScale)
            .setDuration(ZOOM_IN_LOOP_INTERVAL_MS)

        this.animate()
            .scaleX(zoomInScale)
            .scaleY(zoomInScale)
            .setDuration(ZOOM_IN_LOOP_INTERVAL_MS)
            .withEndAction { zoomInSelf(zoomInScaleDelta * ZOOM_IN_SLOW_DOWN_FACTOR) }
    }

    private fun createTurbulenceNoiseConfig(
        width: Int,
        height: Int,
    ): TurbulenceNoiseAnimationConfig {
        val random = Random()

        return TurbulenceNoiseAnimationConfig(
            /* gridCount= */ 4.5f,
            TurbulenceNoiseAnimationConfig.DEFAULT_LUMINOSITY_MULTIPLIER,
            /* noiseOffsetX= */ random.nextFloat(),
            /* noiseOffsetY= */ random.nextFloat(),
            /* noiseOffsetZ= */ random.nextFloat(),
            /* noiseMoveSpeedX= */ 0f,
            /* noiseMoveSpeedY= */ 0f,
            /* noiseMoveSpeedZ= */ 0.07f,
            /** Color of the effect = */
            ColorUtils.setAlphaComponent(
                shaderColor,
                (NOISE_COLOR_ALPHA * 255).toInt(),
            ), // Apply 20% alpha
            /** Background color of the effect. */
            Color.TRANSPARENT,
            width.toFloat(),
            height.toFloat(),
            TurbulenceNoiseAnimationConfig.DEFAULT_MAX_DURATION_IN_MILLIS,
            /* easeInDuration= */ FADE_IN_OUT_ANIM_DURATION_MS.toFloat(),
            /* easeOutDuration= */ FADE_IN_OUT_ANIM_DURATION_MS.toFloat(),
            context.resources.displayMetrics.density,
            /* lumaMatteBlendFactor= */ 1f,
            /* lumaMatteOverallBrightness= */ 1f,
            /* shouldInverseNoiseLuminosity= */ false,
        )
    }

    companion object {
        private const val FADE_IN_OUT_ANIM_DURATION_MS = 500L
        private const val ZOOM_IN_LOOP_INTERVAL_MS = 4000L

        private const val NOISE_COLOR_ALPHA = 0.2f
        private const val LOADING_INDICATOR_SIZE_DP = 54f
        private const val ZOOM_IN_SCALE_DELTA = 0.2f
        private const val INITIAL_ZOOM_IN_SCALE_DELTA = 0.5f
        private const val ZOOM_IN_SLOW_DOWN_FACTOR = 0.75f
        private const val INDICATOR_DISMISS_DURATION = 166L

        fun zoomInAndFadeOutView(view: View, durationMs: Long): ViewPropertyAnimator =
            view
                .animate()
                .alpha(0f)
                .scaleX(view.scaleX + ZOOM_IN_SCALE_DELTA)
                .scaleY(view.scaleY + ZOOM_IN_SCALE_DELTA)
                .setDuration(durationMs)
    }
}
