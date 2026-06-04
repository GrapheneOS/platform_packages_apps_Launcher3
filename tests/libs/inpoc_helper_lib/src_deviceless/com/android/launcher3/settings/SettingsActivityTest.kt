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

package com.android.launcher3.settings

import android.app.ActionBar
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.launcher3.Flags
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

private const val VALID_PREFERENCE_ROOT = "app_list_search_settings"

@RunWith(AndroidJUnit4::class)
class SettingsActivityTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    @EnableFlags(Flags.FLAG_HIDE_BACK_BUTTON_SETTINGS)
    fun testOnCreate_flagEnabled_asTaskRoot_doesNotShowBackButton() {
        verifyBackButton(isTaskRoot = true, expectShow = false)
    }

    @Test
    @EnableFlags(Flags.FLAG_HIDE_BACK_BUTTON_SETTINGS)
    fun testOnCreate_flagEnabled_notAsTaskRoot_showsBackButton() {
        verifyBackButton(isTaskRoot = false, expectShow = true)
    }

    @Test
    @DisableFlags(Flags.FLAG_HIDE_BACK_BUTTON_SETTINGS)
    fun testOnCreate_flagDisabled_asTaskRoot_showsBackButton() {
        verifyBackButton(isTaskRoot = true, expectShow = true)
    }

    @Test
    @DisableFlags(Flags.FLAG_HIDE_BACK_BUTTON_SETTINGS)
    fun testOnCreate_flagDisabled_notAsTaskRoot_showsBackButton() {
        verifyBackButton(isTaskRoot = false, expectShow = true)
    }

    @Test
    @EnableFlags(Flags.FLAG_HIDE_BACK_BUTTON_SETTINGS)
    fun testOnCreate_flagEnabled_asTaskRoot_withFragmentArgs_doesNotShowBackButton() {
        verifyBackButton(isTaskRoot = true, expectShow = false) {
            it.putExtra(SettingsActivity.EXTRA_FRAGMENT_ARGS, Bundle())
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_HIDE_BACK_BUTTON_SETTINGS)
    fun testOnCreate_flagEnabled_asTaskRoot_withHighlightKey_doesNotShowBackButton() {
        verifyBackButton(isTaskRoot = true, expectShow = false) {
            it.putExtra(SettingsActivity.EXTRA_FRAGMENT_HIGHLIGHT_KEY, "some_key")
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_HIDE_BACK_BUTTON_SETTINGS)
    fun testOnCreate_flagEnabled_notAsTaskRoot_withFragmentArgs_showsBackButton() {
        verifyBackButton(isTaskRoot = false, expectShow = true) {
            it.putExtra(SettingsActivity.EXTRA_FRAGMENT_ARGS, Bundle())
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_HIDE_BACK_BUTTON_SETTINGS)
    fun testOnCreate_flagEnabled_notAsTaskRoot_withHighlightKey_showsBackButton() {
        verifyBackButton(isTaskRoot = false, expectShow = true) {
            it.putExtra(SettingsActivity.EXTRA_FRAGMENT_HIGHLIGHT_KEY, "some_key")
        }
    }

    @Test
    @DisableFlags(Flags.FLAG_HIDE_BACK_BUTTON_SETTINGS)
    fun testOnCreate_flagDisabled_asTaskRoot_withFragmentArgs_showsBackButton() {
        verifyBackButton(isTaskRoot = true, expectShow = true) {
            it.putExtra(SettingsActivity.EXTRA_FRAGMENT_ARGS, Bundle())
        }
    }

    @Test
    @DisableFlags(Flags.FLAG_HIDE_BACK_BUTTON_SETTINGS)
    fun testOnCreate_flagDisabled_asTaskRoot_withHighlightKey_showsBackButton() {
        verifyBackButton(isTaskRoot = true, expectShow = true) {
            it.putExtra(SettingsActivity.EXTRA_FRAGMENT_HIGHLIGHT_KEY, "some_key")
        }
    }

    @Test
    fun testOnCreate_noExtras_doesNotShowBackButton() {
        verifyBackButton(isTaskRoot = false, expectShow = false) {
            // No extras
        }
    }

    private fun verifyBackButton(
        isTaskRoot: Boolean,
        expectShow: Boolean,
        intentConfigurator: (Intent) -> Unit = {
            it.putExtra(SettingsUtils.EXTRA_FRAGMENT_ROOT_KEY, VALID_PREFERENCE_ROOT)
        },
    ) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val intent = Intent(context, SettingsActivity::class.java).apply(intentConfigurator)
            val controller = Robolectric.buildActivity(SettingsActivity::class.java, intent)
            val activity = controller.get()
            shadowOf(activity).setIsTaskRoot(isTaskRoot)
            controller.create()

            val actionBar = activity.actionBar
            if (actionBar != null) {
                val displayOptions = actionBar.displayOptions
                val isShown = (displayOptions and ActionBar.DISPLAY_HOME_AS_UP) != 0
                assertThat(isShown).isEqualTo(expectShow)
            }
        }
    }
}
