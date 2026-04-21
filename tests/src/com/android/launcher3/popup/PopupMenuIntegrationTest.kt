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

package com.android.launcher3.popup

import android.view.KeyEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.android.launcher3.Launcher
import com.android.launcher3.display.DisplayController
import com.android.launcher3.util.BaseLauncherActivityTest
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
class PopupMenuIntegrationTest : BaseLauncherActivityTest<Launcher>() {

    val device: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @Test
    fun testDevicePressMenu() {
        launcherActivity.initializeActivity()
        launcherActivity.injectKeyEvent(KeyEvent.KEYCODE_MENU, false)
        waitForLauncherCondition("Launcher didn't show PopupMenu") { it.optionsPopup != null }
        device.pressHome()
        waitForLauncherCondition("Launcher didn't hide PopupMenu") { it.optionsPopup == null }
    }

    @Test
    fun testShowPopupMenu_onDesktop_noAnimation() {
        launcherActivity.initializeActivity()

        val info = launcherActivity.getFromLauncher { DisplayController.INSTANCE.get(it).info }!!
        val field = info.javaClass.getDeclaredField("mIsDesktopFormFactor")
        field.isAccessible = true
        field.set(info, true)

        try {
            launcherActivity.injectKeyEvent(KeyEvent.KEYCODE_MENU, false)
            waitForLauncherCondition("Launcher didn't show PopupMenu without animation") {
                val popup: ArrowPopup<*>? = getArrowPopup(it)
                popup != null &&
                    popup.mOpenCloseAnimator == null &&
                    popup.visibility == android.view.View.VISIBLE
            }
        } finally {
            field.set(info, false)
        }
    }

    @Test
    fun testHidePopupMenu_onDesktop_noAnimation() {
        launcherActivity.initializeActivity()

        val info = launcherActivity.getFromLauncher { DisplayController.INSTANCE.get(it).info }!!
        val field = info.javaClass.getDeclaredField("mIsDesktopFormFactor")
        field.isAccessible = true
        field.set(info, true)

        try {
            launcherActivity.injectKeyEvent(KeyEvent.KEYCODE_MENU, false)
            var popup: ArrowPopup<*>? = null
            waitForLauncherCondition("Launcher didn't show PopupMenu without animation") {
                popup = getArrowPopup(it)
                popup != null && popup!!.visibility == android.view.View.VISIBLE
            }

            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                popup?.close(true)
                org.junit.Assert.assertNull(
                    "Popup should not have an open/close animator",
                    popup?.mOpenCloseAnimator,
                )
                org.junit.Assert.assertNull(
                    "Popup should be removed from parent immediately",
                    popup?.parent,
                )
            }
        } finally {
            field.set(info, false)
        }
    }

    private fun getArrowPopup(launcher: Launcher): ArrowPopup<*>? {
        val popup = launcher.optionsPopup
        if (popup is ArrowPopup<*>) {
            return popup
        }
        // In NexusLauncher, optionsPopup is OptionsPopupDialogView which wraps the ArrowPopup.
        return try {
            val method = popup?.javaClass?.getMethod("getOptionsPopup")
            method?.invoke(popup) as? ArrowPopup<*>
        } catch (e: Exception) {
            null
        }
    }
}
