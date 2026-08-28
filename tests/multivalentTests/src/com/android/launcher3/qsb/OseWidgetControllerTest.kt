/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.launcher3.qsb

import android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID
import android.appwidget.AppWidgetProviderInfo
import android.view.View.OnAttachStateChangeListener
import android.widget.RemoteViews
import androidx.test.annotation.UiThreadTest
import com.android.launcher3.dagger.LauncherAppComponent
import com.android.launcher3.util.LauncherMultivalentJUnit
import com.android.launcher3.util.MutableListenableRef
import com.android.launcher3.util.SandboxApplication
import com.android.launcher3.util.TestActivityContext
import com.android.launcher3.util.WidgetUtils
import com.android.launcher3.widget.LauncherAppWidgetHostView
import com.android.tools.dagger.mutation.annotations.BindValue
import com.android.tools.dagger.mutation.annotations.MutatedComponent
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Captor
import org.mockito.Mock
import org.mockito.junit.MockitoJUnit
import org.mockito.kotlin.any
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.reset
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@UiThreadTest
@RunWith(LauncherMultivalentJUnit::class)
@MutatedComponent(target = LauncherAppComponent::class)
class OseWidgetControllerTest {

    @get:Rule val sandboxContext = SandboxApplication()
    @get:Rule val mockitoRule = MockitoJUnit.rule()
    @get:Rule val context = TestActivityContext(sandboxContext)

    @BindValue @Mock lateinit var oseWidgetManager: OseWidgetManager

    @BindValue @Mock lateinit var oseWidgetOptionsProvider: OseWidgetOptionsProvider

    @Mock lateinit var mockView: LauncherAppWidgetHostView
    @Captor lateinit var attachListeners: ArgumentCaptor<OnAttachStateChangeListener>

    private val widgetInfo = WidgetUtils.findWidgetProvider(false)
    private val remoteView = RemoteViews(widgetInfo.provider.packageName, 0)
    private val mockProviderInfo = MutableListenableRef<AppWidgetProviderInfo?>(widgetInfo)
    private val mockRemoteViews = MutableListenableRef(remoteView)

    @Before
    fun setUp() {
        sandboxContext.initDaggerComponent(mutatedComponentBuilder())
        doNothing().whenever(mockView).addOnAttachStateChangeListener(attachListeners.capture())
        doReturn(context).whenever(mockView).context

        doReturn(mockProviderInfo).whenever(oseWidgetManager).providerInfo
        doReturn(mockRemoteViews).whenever(oseWidgetManager).views
    }

    @Test
    fun when_view_attachedToWindow() {
        OseWidgetController.applyTo(mockView)
        reset(mockView)
        attachListeners.allValues.forEach { it.onViewAttachedToWindow(mockView) }

        verify(mockView).setAppWidget(INVALID_APPWIDGET_ID, widgetInfo)
        verify(mockView).updateAppWidget(remoteView)
    }

    @Test
    fun when_providerInfo_changes() {
        OseWidgetController.applyTo(mockView)
        reset(mockView)
        attachListeners.allValues.forEach { it.onViewAttachedToWindow(mockView) }
        verify(mockView).setAppWidget(INVALID_APPWIDGET_ID, widgetInfo)

        val newWidgetInfo = WidgetUtils.findWidgetProvider(false)
        mockProviderInfo.dispatchValue(newWidgetInfo)

        verify(mockView).setAppWidget(INVALID_APPWIDGET_ID, newWidgetInfo)
        verify(mockView, times(1)).updateAppWidget(remoteView)
    }

    @Test
    fun when_providerInfo_changes_differentProvider() {
        OseWidgetController.applyTo(mockView)
        reset(mockView)
        attachListeners.allValues.forEach { it.onViewAttachedToWindow(mockView) }
        verify(mockView).setAppWidget(INVALID_APPWIDGET_ID, widgetInfo)

        val newWidgetInfo =
            WidgetUtils.createAppWidgetProviderInfo(
                android.content.ComponentName("com.other.search", "SearchProvider")
            )
        mockProviderInfo.dispatchValue(newWidgetInfo)

        verify(mockView).setAppWidget(INVALID_APPWIDGET_ID, newWidgetInfo)
        // Verify that setAppWidget is followed by broken remoteView call.
        verify(mockView, atLeastOnce()).updateAppWidget(any())
    }

    @Test
    fun when_providerInfo_changesToNull() {
        OseWidgetController.applyTo(mockView)
        reset(mockView)
        attachListeners.allValues.forEach { it.onViewAttachedToWindow(mockView) }
        verify(mockView).setAppWidget(INVALID_APPWIDGET_ID, widgetInfo)

        mockProviderInfo.dispatchValue(null)

        verify(mockView, times(1)).setAppWidget(INVALID_APPWIDGET_ID, widgetInfo)
        // Verify that setAppWidget calls is followed by broken remoteView call.
        verify(mockView, atLeastOnce()).updateAppWidget(any())
    }

    @Test
    fun when_remoteView_changes() {
        OseWidgetController.applyTo(mockView)
        reset(mockView)
        attachListeners.allValues.forEach { it.onViewAttachedToWindow(mockView) }
        verify(mockView).updateAppWidget(remoteView)

        val newWidgetInfo = WidgetUtils.findWidgetProvider(false)
        val newRemoteView = RemoteViews(newWidgetInfo.provider.packageName, 0)
        mockRemoteViews.dispatchValue(newRemoteView)

        verify(mockView, times(1)).setAppWidget(INVALID_APPWIDGET_ID, widgetInfo)
        verify(mockView).updateAppWidget(newRemoteView)
    }

    @Test
    fun when_providerInfo_changes_after_view_detachedFromWindow() {
        OseWidgetController.applyTo(mockView)
        reset(mockView)
        attachListeners.allValues.forEach { it.onViewAttachedToWindow(mockView) }

        verify(mockView, times(1)).setAppWidget(INVALID_APPWIDGET_ID, widgetInfo)
        attachListeners.allValues.forEach { it.onViewDetachedFromWindow(mockView) }

        val newWidgetInfo = WidgetUtils.findWidgetProvider(false)
        mockProviderInfo.dispatchValue(newWidgetInfo)
        // setAppWidget is not called since view is detached even though providerInfo changes
        verify(mockView, times(1)).setAppWidget(any(), any())

        val anotherWidgetInfo = WidgetUtils.findWidgetProvider(false)
        mockProviderInfo.dispatchValue(anotherWidgetInfo)
        // setAppWidget is not called since view is detached even though providerInfo changes
        verify(mockView, times(1)).setAppWidget(any(), any())
    }

    @Test
    fun when_remoteView_changes_after_view_detachedFromWindow() {
        OseWidgetController.applyTo(mockView)
        verify(mockView, times(1)).updateAppWidget(any())
        attachListeners.allValues.forEach { it.onViewAttachedToWindow(mockView) }

        verify(mockView, times(2)).updateAppWidget(any())
        attachListeners.allValues.forEach { it.onViewDetachedFromWindow(mockView) }

        val newWidgetInfo = WidgetUtils.findWidgetProvider(false)
        val newRemoteView = RemoteViews(newWidgetInfo.provider.packageName, 0)
        mockRemoteViews.dispatchValue(newRemoteView)
        // updateAppWidget is not called since view is detached even though remoteView changes
        verify(mockView, times(2)).updateAppWidget(any())

        val anotherWidgetInfo = WidgetUtils.findWidgetProvider(false)
        val anotherRemoteView = RemoteViews(anotherWidgetInfo.provider.packageName, 0)
        mockRemoteViews.dispatchValue(anotherRemoteView)
        // updateAppWidget is not called since view is detached even though remoteView changes
        verify(mockView, times(2)).updateAppWidget(any())
    }
}
