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

package com.android.quickstep

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ComponentInfo
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.UserHandle
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.filters.SmallTest
import com.android.launcher3.Flags
import com.android.launcher3.concurrent.annotations.Ui
import com.android.launcher3.dagger.LauncherAppComponent
import com.android.launcher3.display.DisplayController
import com.android.launcher3.icons.BaseIconFactory
import com.android.launcher3.icons.BaseIconFactory.IconOptions
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.FastBitmapDrawable
import com.android.launcher3.icons.IconCache
import com.android.launcher3.icons.cache.IconLoadRequest
import com.android.launcher3.pm.UserCache
import com.android.launcher3.util.DaggerSingletonTracker
import com.android.launcher3.util.LauncherMultivalentJUnit
import com.android.launcher3.util.PostUnlockObject
import com.android.launcher3.util.SandboxApplication
import com.android.launcher3.util.StaticMockRule
import com.android.launcher3.util.StaticMockRule.Companion.staticMockHelper
import com.android.launcher3.util.TaskKeyUtil.createTaskKey
import com.android.launcher3.util.UserIconInfo
import com.android.launcher3.util.coroutines.DispatcherProvider
import com.android.systemui.shared.recents.model.Task
import com.android.systemui.shared.system.PackageManagerWrapper
import com.android.tools.dagger.mutation.annotations.BindValue
import com.android.tools.dagger.mutation.annotations.MutatedComponent
import com.google.common.truth.Truth.assertThat
import java.util.concurrent.Executor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.anyInt
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify

@OptIn(ExperimentalCoroutinesApi::class)
@SmallTest
@RunWith(LauncherMultivalentJUnit::class)
@MutatedComponent(target = LauncherAppComponent::class)
class TaskIconCacheTest {

    private val packageManagerWrapperStatic = staticMockHelper<PackageManagerWrapper>()
    private val taskDescriptionStatic = staticMockHelper<ActivityManager.TaskDescription>()

    @get:Rule(order = 0)
    val mockito = StaticMockRule(packageManagerWrapperStatic, taskDescriptionStatic)
    @get:Rule(order = 1) val setFlagsRule = SetFlagsRule()
    @get:Rule(order = 2) val app = SandboxApplication().withModelDependency()

    @BindValue @Mock lateinit var displayController: DisplayController
    @BindValue @Mock lateinit var dispatcherProvider: DispatcherProvider
    @BindValue
    @Mock
    lateinit var themeManagerWrapper: PostUnlockObject<com.android.launcher3.graphics.ThemeManager>
    @BindValue @Mock lateinit var launcherIconCache: PostUnlockObject<IconCache>
    @Ui @BindValue @Mock lateinit var uiExecutor: Executor
    @BindValue @Mock lateinit var daggerSingletonTracker: DaggerSingletonTracker

    @Mock private lateinit var mockIconCache: IconCache
    @BindValue @Mock lateinit var mockUserCache: UserCache
    @Mock private lateinit var mockIconFactory: BaseIconFactory
    private val mockBitmapInfo = BitmapInfo.LOW_RES_INFO
    @Mock private lateinit var mockIconLoadRequest: IconLoadRequest<ApplicationInfo>
    @Mock private lateinit var mockDrawable: Drawable

    private lateinit var sut: TaskIconCache

    @Before
    fun setUp() {
        val testDispatcher = UnconfinedTestDispatcher()
        dispatcherProvider.stub { on { ioBackground } doReturn testDispatcher }
        launcherIconCache.stub { on { getIfReady() } doReturn mockIconCache }
        mockIconCache.stub {
            on { iconFactory } doReturn mockIconFactory
            on { getIconLoadRequest<ApplicationInfo>(any(), any(), any()) } doReturn
                mockIconLoadRequest
        }
        mockIconLoadRequest.stub {
            on { getIcon(any<ApplicationInfo>()) } doReturn mockDrawable
            on { getIcon(any<ComponentInfo>()) } doReturn mockDrawable
        }

        val mockUserIconInfo = mock<UserIconInfo>()
        mockUserCache.stub { on { getUserInfo(any()) } doReturn mockUserIconInfo }

        val activityInfo =
            ActivityInfo().apply {
                applicationInfo =
                    ApplicationInfo().apply {
                        packageName = "pkg"
                        nonLocalizedLabel = "Mock Content Description"
                    }
                nonLocalizedLabel = "Mock Content Description"
            }

        val mockPackageManagerWrapper =
            mock<PackageManagerWrapper>().stub {
                on { getActivityInfo(any(), any()) } doReturn activityInfo
            }
        packageManagerWrapperStatic
            .whenever { PackageManagerWrapper.getInstance() }
            .thenReturn(mockPackageManagerWrapper)

        app.initDaggerComponent(mutatedComponentBuilder())
        sut = app.appComponent.taskIconCache
    }

    private fun createTask(taskDescription: ActivityManager.TaskDescription? = null): Task {
        val component = ComponentName("pkg", "Activity")
        val taskKey =
            createTaskKey(
                userId = UserHandle.myUserId(),
                taskId = 1,
                intent = Intent().setComponent(component),
                sourceComponent = component,
                taskDescriptionIcon = taskDescription?.rawIcon,
                taskDescriptionLabel = taskDescription?.label,
            )
        return Task(taskKey).apply { this.taskDescription = taskDescription }
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_TASK_DESCRIPTION_ICON_IN_TASKBAR)
    fun getBitmapInfo_flagEnabled_usesRawIconIfAvailable() = runTest {
        val mockRawIcon = mock<android.graphics.drawable.Icon>()
        val expectedDrawable = mock<Drawable>()
        mockRawIcon.stub { on { loadDrawable(any()) } doReturn expectedDrawable }

        mockIconFactory.stub {
            on { createBadgedIconBitmap(eq(expectedDrawable), any()) } doReturn mockBitmapInfo
        }

        sut.getIcon(
            createTask(
                mock<ActivityManager.TaskDescription>().stub {
                    on { getRawIcon() } doReturn mockRawIcon
                    on { primaryColor } doReturn PRIMARY_COLOR
                }
            )
        )

        val optionsCaptor = argumentCaptor<IconOptions>()
        verify(mockIconFactory)
            .createBadgedIconBitmap(eq(expectedDrawable), optionsCaptor.capture())
        verify(mockIconLoadRequest, never()).getIcon(any<ActivityInfo>())
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_TASK_DESCRIPTION_ICON_IN_TASKBAR)
    fun getBitmapInfo_flagEnabled_loadsIconFromTaskDescriptionIfRawIconUnavailable() = runTest {
        val mockBitmap = mock<Bitmap>()
        val drawableCaptor = argumentCaptor<Drawable>()
        mockIconFactory.stub {
            on { createBadgedIconBitmap(drawableCaptor.capture(), any()) } doReturn mockBitmapInfo
        }

        taskDescriptionStatic
            .whenever {
                ActivityManager.TaskDescription.loadTaskDescriptionIcon(
                    eq("test_icon_filename"),
                    anyInt(),
                )
            }
            .thenReturn(mockBitmap)

        sut.getIcon(
            createTask(
                mock<ActivityManager.TaskDescription>().stub {
                    on { getRawIcon() } doReturn null
                    on { iconFilename } doReturn "test_icon_filename"
                    on { primaryColor } doReturn PRIMARY_COLOR
                }
            )
        )

        val capturedDrawable = drawableCaptor.firstValue as BitmapDrawable
        assertThat(capturedDrawable.bitmap).isEqualTo(mockBitmap)
        verify(mockIconLoadRequest, never()).getIcon(any<ActivityInfo>())
        val optionsCaptor = argumentCaptor<IconOptions>()
        verify(mockIconFactory).createBadgedIconBitmap(any(), optionsCaptor.capture())
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_TASK_DESCRIPTION_ICON_IN_TASKBAR)
    fun getBitmapInfo_usesPackageIconIfNoTaskDescription() = runTest {
        mockIconFactory.stub {
            on { createBadgedIconBitmap(eq(mockDrawable), any()) } doReturn mockBitmapInfo
        }

        sut.getIcon(createTask(null))

        verify(mockIconLoadRequest).getIcon(any<ComponentInfo>())
        verify(mockIconFactory).createBadgedIconBitmap(eq(mockDrawable), any())
    }

    @Test
    @DisableFlags(Flags.FLAG_SHOW_TASK_DESCRIPTION_ICON_IN_TASKBAR)
    fun getBitmapInfo_flagDisabled_usesInMemoryIconIfAvailable() = runTest {
        val mockInMemoryBitmap = mock<Bitmap>()
        val drawableCaptor = argumentCaptor<Drawable>()
        mockIconFactory.stub {
            on { createBadgedIconBitmap(drawableCaptor.capture(), any()) } doReturn mockBitmapInfo
        }

        sut.getIcon(
            createTask(
                mock<ActivityManager.TaskDescription>().stub {
                    on { inMemoryIcon } doReturn mockInMemoryBitmap
                    on { primaryColor } doReturn PRIMARY_COLOR
                }
            )
        )

        val capturedDrawable = drawableCaptor.firstValue as BitmapDrawable
        assertThat(capturedDrawable.bitmap).isEqualTo(mockInMemoryBitmap)
        verify(mockIconLoadRequest, never()).getIcon(any<ActivityInfo>())
        val optionsCaptor = argumentCaptor<IconOptions>()
        verify(mockIconFactory).createBadgedIconBitmap(any(), optionsCaptor.capture())
    }

    @Test
    @DisableFlags(Flags.FLAG_SHOW_TASK_DESCRIPTION_ICON_IN_TASKBAR)
    fun getBitmapInfo_flagDisabled_loadsIconFromTaskDescriptionIfRawIconUnavailable() = runTest {
        val mockBitmap = mock<Bitmap>()
        val drawableCaptor = argumentCaptor<Drawable>()
        mockIconFactory.stub {
            on { createBadgedIconBitmap(drawableCaptor.capture(), any()) } doReturn mockBitmapInfo
        }

        taskDescriptionStatic
            .whenever {
                ActivityManager.TaskDescription.loadTaskDescriptionIcon(
                    eq("test_icon_filename"),
                    anyInt(),
                )
            }
            .thenReturn(mockBitmap)

        sut.getIcon(
            createTask(
                mock<ActivityManager.TaskDescription>().stub {
                    on { inMemoryIcon } doReturn null
                    on { iconFilename } doReturn "test_icon_filename"
                    on { primaryColor } doReturn PRIMARY_COLOR
                }
            )
        )

        val capturedDrawable = drawableCaptor.firstValue as BitmapDrawable
        assertThat(capturedDrawable.bitmap).isEqualTo(mockBitmap)
        verify(mockIconLoadRequest, never()).getIcon(any<ActivityInfo>())
        val optionsCaptor = argumentCaptor<IconOptions>()
        verify(mockIconFactory).createBadgedIconBitmap(any(), optionsCaptor.capture())
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_TASK_DESCRIPTION_ICON_IN_TASKBAR)
    fun getIcon_flagEnabled_taskDescriptionIconChangeInvalidatesCache() = runTest {
        val mockRawIcon1 = mock<Icon>()
        val mockRawIcon2 = mock<Icon>()
        val drawable1 = mock<FastBitmapDrawable>()
        val drawable2 = mock<FastBitmapDrawable>()
        mockRawIcon1.stub { on { loadDrawable(any()) } doReturn drawable1 }
        mockRawIcon2.stub { on { loadDrawable(any()) } doReturn drawable2 }

        val bitmapInfo1 =
            mock<BitmapInfo>().stub { on { newIcon(any(), any(), anyOrNull()) } doReturn drawable1 }
        val bitmapInfo2 =
            mock<BitmapInfo>().stub { on { newIcon(any(), any(), anyOrNull()) } doReturn drawable2 }
        mockIconFactory.stub {
            on { createBadgedIconBitmap(eq(drawable1), any()) } doReturn bitmapInfo1
            on { createBadgedIconBitmap(eq(drawable2), any()) } doReturn bitmapInfo2
        }

        val taskDesc1 =
            mock<ActivityManager.TaskDescription>().stub {
                on { rawIcon } doReturn mockRawIcon1
                on { primaryColor } doReturn PRIMARY_COLOR
            }
        val taskDesc2 =
            mock<ActivityManager.TaskDescription>().stub {
                on { rawIcon } doReturn mockRawIcon2
                on { primaryColor } doReturn PRIMARY_COLOR
            }

        val task1 = createTask(taskDesc1)
        val entry1 = sut.getIcon(task1)
        assertThat(entry1.icon).isEqualTo(drawable1)

        val task1Again = createTask(taskDesc1)
        val entry1Cached = sut.getIcon(task1Again)
        assertThat(entry1Cached.icon).isEqualTo(drawable1)
        verify(mockIconFactory, times(1)).createBadgedIconBitmap(eq(drawable1), any())

        val task2 = createTask(taskDesc2)
        val entry2 = sut.getIcon(task2)
        assertThat(entry2.icon).isEqualTo(drawable2)
        verify(mockIconFactory, times(1)).createBadgedIconBitmap(eq(drawable2), any())
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_TASK_DESCRIPTION_ICON_IN_TASKBAR)
    fun getIcon_flagEnabled_taskDescriptionLabelChangeInvalidatesCache() = runTest {
        val mockRawIcon = mock<Icon>()
        val drawable = mock<FastBitmapDrawable>()
        mockRawIcon.stub { on { loadDrawable(any()) } doReturn drawable }

        val bitmapInfo =
            mock<BitmapInfo>().stub { on { newIcon(any(), any(), anyOrNull()) } doReturn drawable }
        mockIconFactory.stub {
            on { createBadgedIconBitmap(eq(drawable), any()) } doReturn bitmapInfo
        }

        val taskDesc1 =
            mock<ActivityManager.TaskDescription>().stub {
                on { rawIcon } doReturn mockRawIcon
                on { label } doReturn "Label 1"
                on { primaryColor } doReturn PRIMARY_COLOR
            }
        val taskDesc2 =
            mock<ActivityManager.TaskDescription>().stub {
                on { rawIcon } doReturn mockRawIcon
                on { label } doReturn "Label 2"
                on { primaryColor } doReturn PRIMARY_COLOR
            }

        val task1 = createTask(taskDesc1)
        sut.getIcon(task1)
        verify(mockIconFactory, times(1)).createBadgedIconBitmap(eq(drawable), any())

        val task1Again = createTask(taskDesc1)
        sut.getIcon(task1Again)
        verify(mockIconFactory, times(1)).createBadgedIconBitmap(eq(drawable), any())

        val task2 = createTask(taskDesc2)
        sut.getIcon(task2)
        verify(mockIconFactory, times(2)).createBadgedIconBitmap(eq(drawable), any())
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_TASK_DESCRIPTION_ICON_IN_TASKBAR)
    fun getIcon_flagEnabled_usesTaskDescriptionLabelIfAvailable() = runTest {
        mockIconFactory.stub { on { createBadgedIconBitmap(any(), any()) } doReturn mockBitmapInfo }

        val customLabel = "Custom Task Description Label"
        val taskDesc =
            mock<ActivityManager.TaskDescription>().stub {
                on { label } doReturn customLabel
                on { primaryColor } doReturn PRIMARY_COLOR
            }

        val entry = sut.getIcon(createTask(taskDesc))
        assertThat(entry.title).isEqualTo(customLabel)
    }

    @Test
    @DisableFlags(Flags.FLAG_SHOW_TASK_DESCRIPTION_ICON_IN_TASKBAR)
    fun getIcon_flagDisabled_usesActivityInfoLabel() = runTest {
        mockIconFactory.stub { on { createBadgedIconBitmap(any(), any()) } doReturn mockBitmapInfo }

        val customLabel = "Custom Task Description Label"
        val taskDesc =
            mock<ActivityManager.TaskDescription>().stub {
                on { label } doReturn customLabel
                on { primaryColor } doReturn PRIMARY_COLOR
            }

        val entry = sut.getIcon(createTask(taskDesc))
        assertThat(entry.title).isEqualTo("Mock Content Description")
    }

    companion object {
        private const val PRIMARY_COLOR = 0xFFFF0000.toInt()
    }
}
