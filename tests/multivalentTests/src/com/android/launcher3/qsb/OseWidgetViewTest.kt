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
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.launcher3.Launcher
import com.android.launcher3.dagger.LauncherAppComponent
import com.android.launcher3.integration.util.LauncherActivityScenarioRule
import com.android.launcher3.util.Executors.MAIN_EXECUTOR
import com.android.launcher3.util.MutableListenableRef
import com.android.launcher3.util.SandboxApplication
import com.android.launcher3.util.TestActivityContext
import com.android.launcher3.util.TestUtil
import com.android.launcher3.util.WidgetUtils
import com.android.tools.dagger.mutation.annotations.BindValue
import com.android.tools.dagger.mutation.annotations.MutatedComponent
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.junit.MockitoJUnit
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
@MutatedComponent(target = LauncherAppComponent::class)
class OseWidgetViewTest {

    @get:Rule val sandboxContext = SandboxApplication()
    @get:Rule val mockitoRule = MockitoJUnit.rule()
    @get:Rule val context = TestActivityContext(sandboxContext)
    @get:Rule val launcherActivity = LauncherActivityScenarioRule<Launcher>()

    @BindValue @Mock lateinit var oseWidgetManager: OseWidgetManager
    @BindValue @Mock lateinit var oseWidgetOptionsProvider: OseWidgetOptionsProvider

    private val widgetView: OseWidgetView by lazy {
        TestUtil.getOnMainThread {
            sandboxContext.appComponent.qsbWidgetFactory.createView(FrameLayout(context))
                as OseWidgetView
        }
    }

    private val widgetInfo = WidgetUtils.findWidgetProvider(false)
    private val remoteView = RemoteViews(widgetInfo.provider.packageName, 0)
    private val mockProviderInfo = MutableListenableRef<AppWidgetProviderInfo?>(widgetInfo)
    private val mockRemoteViews = MutableListenableRef(remoteView)

    @Before
    fun setUp() {
        sandboxContext.initDaggerComponent(mutatedComponentBuilder())
        doReturn(mockProviderInfo).whenever(oseWidgetManager).providerInfo
        doReturn(mockRemoteViews).whenever(oseWidgetManager).views
    }

    @Test
    fun when_view_attachedToWindow() {
        widgetView.dispatchAttachedToWindowForTest()

        assertThat(widgetView.appWidgetId).isEqualTo(INVALID_APPWIDGET_ID)
        assertThat(widgetView.appWidgetInfo).isEqualTo(widgetInfo)
        assertThat(widgetView.lastRemoteViews).isEqualTo(remoteView)
    }

    @Test
    fun when_providerInfo_changes() {
        widgetView.dispatchAttachedToWindowForTest()

        val newWidgetInfo = WidgetUtils.findWidgetProvider(false)
        mockProviderInfo.dispatchValueSync(newWidgetInfo)

        assertThat(widgetView.appWidgetId).isEqualTo(INVALID_APPWIDGET_ID)
        assertThat(widgetView.appWidgetInfo).isEqualTo(newWidgetInfo)
        assertThat(widgetView.lastRemoteViews).isEqualTo(remoteView)
    }

    @Test
    fun when_providerInfo_changes_differentProvider() {
        widgetView.dispatchAttachedToWindowForTest()

        val newWidgetInfo =
            WidgetUtils.createAppWidgetProviderInfo(
                android.content.ComponentName("com.other.search", "SearchProvider")
            )
        mockProviderInfo.dispatchValueSync(newWidgetInfo)

        assertThat(widgetView.appWidgetId).isEqualTo(INVALID_APPWIDGET_ID)
        assertThat(widgetView.appWidgetInfo).isEqualTo(newWidgetInfo)
        // Verify that provider change switches to error view
        assertThat(widgetView.lastRemoteViews?.layoutId).isEqualTo(0)
    }

    @Test
    fun when_providerInfo_changesToNull() {
        widgetView.dispatchAttachedToWindowForTest()

        mockProviderInfo.dispatchValueSync(null)

        assertThat(widgetView.appWidgetInfo).isNull()
        // Verify that null provider switches to error view
        assertThat(widgetView.lastRemoteViews?.layoutId).isEqualTo(0)
    }

    @Test
    fun when_remoteView_changes() {
        widgetView.dispatchAttachedToWindowForTest()

        val newRemoteView = RemoteViews(widgetInfo.provider.packageName, 1)
        mockRemoteViews.dispatchValueSync(newRemoteView)

        assertThat(widgetView.lastRemoteViews).isEqualTo(newRemoteView)
    }

    @Test
    fun when_providerInfo_changes_after_view_detachedFromWindow() {
        widgetView.dispatchAttachedToWindowForTest()
        assertThat(widgetView.appWidgetInfo).isEqualTo(widgetInfo)

        widgetView.dispatchDetachedFromWindowForTest()

        val newWidgetInfo = WidgetUtils.findWidgetProvider(false)
        mockProviderInfo.dispatchValueSync(newWidgetInfo)
        // appWidgetInfo is not updated since view is detached even though providerInfo changes
        assertThat(widgetView.appWidgetInfo).isEqualTo(widgetInfo)

        val anotherWidgetInfo = WidgetUtils.findWidgetProvider(false)
        mockProviderInfo.dispatchValueSync(anotherWidgetInfo)
        // appWidgetInfo is not updated since view is detached even though providerInfo changes
        assertThat(widgetView.appWidgetInfo).isEqualTo(widgetInfo)
    }

    @Test
    fun when_remoteView_changes_after_view_detachedFromWindow() {
        widgetView.dispatchAttachedToWindowForTest()
        assertThat(widgetView.lastRemoteViews).isEqualTo(remoteView)

        widgetView.dispatchDetachedFromWindowForTest()

        val newRemoteView = RemoteViews(widgetInfo.provider.packageName, 1)
        mockRemoteViews.dispatchValueSync(newRemoteView)
        // lastRemoteViews is not updated since view is detached even though remoteView changes
        assertThat(widgetView.lastRemoteViews).isEqualTo(remoteView)

        val anotherRemoteView = RemoteViews(widgetInfo.provider.packageName, 2)
        mockRemoteViews.dispatchValueSync(anotherRemoteView)
        // lastRemoteViews is not updated since view is detached even though remoteView changes
        assertThat(widgetView.lastRemoteViews).isEqualTo(remoteView)
    }

    private fun View.dispatchAttachedToWindowForTest() = launcherActivity.getFromLauncher {
        it.dragLayer.addView(this)
    }

    private fun View.dispatchDetachedFromWindowForTest() = launcherActivity.getFromLauncher {
        it.dragLayer.removeView(this)
    }

    private fun <T> MutableListenableRef<T>.dispatchValueSync(value: T) {
        dispatchValue(value)
        TestUtil.runOnExecutorSync(MAIN_EXECUTOR) {}
    }
}
