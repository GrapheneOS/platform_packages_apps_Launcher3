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

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.launcher3.R
import kotlin.time.Duration.Companion.milliseconds
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ComposeSnackbarTest {

    @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun testSnackbar_displaysText() {
        val request =
            SnackbarRequest(
                dismissTimeout = 3000.milliseconds,
                labelString = "Undo item removal",
                actionStringResId = 0,
                onActionClicked = null,
                onDismissed = null,
            )

        composeTestRule.setContent { SnackbarView(request = request) }

        composeTestRule.onNodeWithText("Undo item removal").assertIsDisplayed()
    }

    @Test
    fun testSnackbar_actionClick_invokesCallback() {
        var actionClicked = false
        var dismissed = false
        val request =
            SnackbarRequest(
                dismissTimeout = 3000.milliseconds,
                labelString = "Item removed",
                actionStringResId = R.string.undo,
                onActionClicked = { actionClicked = true },
                onDismissed = { dismissed = true },
            )

        composeTestRule.setContent { SnackbarView(request = request) }

        composeTestRule.onNodeWithText(composeTestRule.activity.getString(R.string.undo)).performClick()

        assertTrue(actionClicked)
        org.junit.Assert.assertFalse(dismissed)
    }

    @Test
    fun testSnackbar_autoDismiss_invokesCallback() {
        var dismissed = false
        val request =
            SnackbarRequest(
                dismissTimeout = 100.milliseconds,
                labelString = "Item removed",
                actionStringResId = 0,
                onActionClicked = null,
                onDismissed = { dismissed = true },
            )

        composeTestRule.setContent { SnackbarView(request = request) }

        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(200)

        assertTrue(dismissed)
    }
}
