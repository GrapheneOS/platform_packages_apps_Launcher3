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

package com.android.launcher3.organizer.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.GraphicsLayerScope
import com.android.launcher3.organizer.creation.screen.ui.workspaceorganizer.LayoutMetrics
import com.android.launcher3.organizer.creation.screen.ui.workspaceorganizer.carouselToGridTransition
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import org.junit.runners.Parameterized.Parameters

@RunWith(Parameterized::class)
class WorkspaceOrganizerTransitionTest(
    private val deviceLabel: String,
    private val containerWidth: Float,
    private val containerHeight: Float,
    private val topPadding: Float,
    private val layoutMetrics: LayoutMetrics,
) {

    private val containerSize = Size(containerWidth, containerHeight)

    private fun getTransitionValues(
        index: Int,
        focusedPageIndex: Int,
        progress: Float,
    ): TransitionValues {
        val modifier =
            Modifier.carouselToGridTransition(
                index = index,
                focusedPageIndex = { focusedPageIndex },
                progress = { progress },
                containerSizePx = containerSize,
                topPaddingPx = topPadding,
                layoutMetrics = layoutMetrics,
            )

        var block: (GraphicsLayerScope.() -> Unit)? = null
        modifier.foldIn(Unit) { _, element ->
            val className = element.javaClass.name
            if (
                className.contains("GraphicsLayerElement") ||
                    className.contains("BlockGraphicsLayerElement")
            ) {
                val blockField = element.javaClass.getDeclaredField("block")
                blockField.isAccessible = true
                block = blockField.get(element) as (GraphicsLayerScope.() -> Unit)
            }
        }

        if (block == null) {
            throw IllegalStateException("GraphicsLayer block not found in modifier")
        }

        val handler = TestGraphicsLayerScopeHandler()
        val scope =
            Proxy.newProxyInstance(
                GraphicsLayerScope::class.java.classLoader,
                arrayOf(GraphicsLayerScope::class.java),
                handler,
            ) as GraphicsLayerScope
        scope.block()
        return TransitionValues(
            scaleX = handler.scaleX,
            scaleY = handler.scaleY,
            translationX = handler.translationX,
            translationY = handler.translationY,
            alpha = handler.alpha,
        )
    }

    private fun getExpectedTranslationX(index: Int, focusedPageIndex: Int, progress: Float): Float {
        val col = index % 2
        val gridWidth = containerSize.width - layoutMetrics.contentHorizontalPadding * 2
        val columnWidth = (gridWidth - layoutMetrics.spacing) / 2
        val slotLeftX =
            layoutMetrics.contentHorizontalPadding + col * (columnWidth + layoutMetrics.spacing)
        val slotCenterX = slotLeftX + layoutMetrics.pageWidth / 2

        val screenCenterX = containerSize.width / 2
        val carouselCenterX = screenCenterX + (index - focusedPageIndex) * containerSize.width

        val targetCenterX = lerp(carouselCenterX, slotCenterX, progress)
        return targetCenterX - slotCenterX
    }

    private fun getExpectedTranslationY(index: Int, progress: Float): Float {
        val row = index / 2
        val actualTopPadding = topPadding + layoutMetrics.contentVerticalPadding
        val slotTopY = actualTopPadding + row * (layoutMetrics.pageHeight + layoutMetrics.spacing)
        val slotCenterY = slotTopY + layoutMetrics.pageHeight / 2

        val screenCenterY = containerSize.height / 2
        val carouselCenterY = screenCenterY

        val targetCenterY = lerp(carouselCenterY, slotCenterY, progress)
        return targetCenterY - slotCenterY
    }

    private fun getExpectedScaleX(progress: Float): Float {
        return lerp(containerSize.width / layoutMetrics.pageWidth, 1f, progress)
    }

    private fun getExpectedScaleY(progress: Float): Float {
        return lerp(containerSize.height / layoutMetrics.pageHeight, 1f, progress)
    }

    private fun getExpectedAlpha(index: Int, focusedPageIndex: Int, progress: Float): Float {
        if (index == focusedPageIndex) return 1f
        return if (progress < 0.30f) {
            1f - (progress / 0.30f)
        } else if (progress < 0.70f) {
            0f
        } else {
            (progress - 0.70f) / 0.30f
        }
    }

    private fun lerp(start: Float, stop: Float, fraction: Float): Float {
        return start + fraction * (stop - start)
    }

    data class TransitionValues(
        val scaleX: Float,
        val scaleY: Float,
        val translationX: Float,
        val translationY: Float,
        val alpha: Float,
    )

    @Test
    fun transitionProgress_verifyIntermediates() {
        val testProgressPoints = floatArrayOf(0f, 0.15f, 0.3f, 0.5f, 0.75f, 1f)

        // Verify for focused page (index = 1, focusedPageIndex = 1)
        for (progress in testProgressPoints) {
            val values = getTransitionValues(index = 1, focusedPageIndex = 1, progress = progress)
            assertEquals(
                "TranslationX mismatch at progress $progress for $deviceLabel",
                getExpectedTranslationX(index = 1, focusedPageIndex = 1, progress = progress),
                values.translationX,
                0.001f,
            )
            assertEquals(
                "TranslationY mismatch at progress $progress for $deviceLabel",
                getExpectedTranslationY(index = 1, progress = progress),
                values.translationY,
                0.001f,
            )
            assertEquals(
                "ScaleX mismatch at progress $progress for $deviceLabel",
                getExpectedScaleX(progress = progress),
                values.scaleX,
                0.001f,
            )
            assertEquals(
                "ScaleY mismatch at progress $progress for $deviceLabel",
                getExpectedScaleY(progress = progress),
                values.scaleY,
                0.001f,
            )
            assertEquals(
                "Alpha mismatch at progress $progress for $deviceLabel",
                getExpectedAlpha(index = 1, focusedPageIndex = 1, progress = progress),
                values.alpha,
                0.001f,
            )
        }

        // Verify for non-focused page (index = 0, focusedPageIndex = 1)
        for (progress in testProgressPoints) {
            val values = getTransitionValues(index = 0, focusedPageIndex = 1, progress = progress)
            assertEquals(
                "TranslationX mismatch at progress $progress for $deviceLabel",
                getExpectedTranslationX(index = 0, focusedPageIndex = 1, progress = progress),
                values.translationX,
                0.001f,
            )
            assertEquals(
                "TranslationY mismatch at progress $progress for $deviceLabel",
                getExpectedTranslationY(index = 0, progress = progress),
                values.translationY,
                0.001f,
            )
            assertEquals(
                "ScaleX mismatch at progress $progress for $deviceLabel",
                getExpectedScaleX(progress = progress),
                values.scaleX,
                0.001f,
            )
            assertEquals(
                "ScaleY mismatch at progress $progress for $deviceLabel",
                getExpectedScaleY(progress = progress),
                values.scaleY,
                0.001f,
            )
            assertEquals(
                "Alpha mismatch at progress $progress for $deviceLabel",
                getExpectedAlpha(index = 0, focusedPageIndex = 1, progress = progress),
                values.alpha,
                0.001f,
            )
        }
    }

    private class TestGraphicsLayerScopeHandler : InvocationHandler {
        var scaleX: Float = 1f
        var scaleY: Float = 1f
        var alpha: Float = 1f
        var translationX: Float = 0f
        var translationY: Float = 0f

        override fun invoke(
            proxy: Any,
            method: java.lang.reflect.Method,
            args: Array<out Any>?,
        ): Any? {
            return when (method.name) {
                "getScaleX" -> scaleX
                "setScaleX" -> {
                    scaleX = args!![0] as Float
                    Unit
                }
                "getScaleY" -> scaleY
                "setScaleY" -> {
                    scaleY = args!![0] as Float
                    Unit
                }
                "getAlpha" -> alpha
                "setAlpha" -> {
                    alpha = args!![0] as Float
                    Unit
                }
                "getTranslationX" -> translationX
                "setTranslationX" -> {
                    translationX = args!![0] as Float
                    Unit
                }
                "getTranslationY" -> translationY
                "setTranslationY" -> {
                    translationY = args!![0] as Float
                    Unit
                }
                "getDensity" -> 1f
                "getFontScale" -> 1f
                "getSize" -> Size.Zero
                else -> {
                    val returnType = method.returnType
                    if (returnType == Float::class.javaPrimitiveType) 0f
                    else if (returnType == Boolean::class.javaPrimitiveType) false else null
                }
            }
        }
    }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun data(): Collection<Array<Any>> {
            return listOf(
                // 1. Phone Portrait
                arrayOf(
                    "Phone Portrait",
                    1080f,
                    2400f,
                    120f,
                    LayoutMetrics(
                        pageWidth = 460f,
                        pageHeight = 920f,
                        contentHorizontalPadding = 40f,
                        contentVerticalPadding = 60f,
                        spacing = 32f,
                    ),
                ),
                // 2. Phone Landscape
                arrayOf(
                    "Phone Landscape",
                    2400f,
                    1080f,
                    60f,
                    LayoutMetrics(
                        pageWidth = 920f,
                        pageHeight = 460f,
                        contentHorizontalPadding = 120f,
                        contentVerticalPadding = 40f,
                        spacing = 24f,
                    ),
                ),
                // 3. Tablet Portrait
                arrayOf(
                    "Tablet Portrait",
                    1600f,
                    2560f,
                    100f,
                    LayoutMetrics(
                        pageWidth = 680f,
                        pageHeight = 1360f,
                        contentHorizontalPadding = 60f,
                        contentVerticalPadding = 80f,
                        spacing = 40f,
                    ),
                ),
            )
        }
    }
}
