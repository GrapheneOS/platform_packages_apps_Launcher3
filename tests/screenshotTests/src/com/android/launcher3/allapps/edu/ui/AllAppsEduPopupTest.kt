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

package com.android.launcher3.allapps.edu.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.launcher3.R
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@SmallTest
@RunWith(AndroidJUnit4::class)
class AllAppsEduPopupTest {

    @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun initialContent_displaysCorrectly() {
        composeTestRule.setContent {
            AllAppsEduPopup(
                isDismissing = false,
                isDraggingOrSettling = false,
                initialPositiveFeedback = false,
                initialNegativeFeedback = false,
                onThumbsUpClick = {},
                onThumbsDownClick = {},
                onBackgroundClick = {},
                onDismissEnd = {},
            )
        }

        val context = composeTestRule.activity
        val titleText = context.getString(R.string.triggering_launcher_all_apps_title_text)
        val descriptionText =
            context.getString(R.string.triggering_launcher_all_apps_description_text)

        composeTestRule.onNodeWithText(titleText).assertExists()
        composeTestRule.onNodeWithText(descriptionText).assertExists()
        composeTestRule
            .onNodeWithContentDescription(
                context.getString(R.string.all_apps_edu_popup_feedback_up)
            )
            .assertExists()
        composeTestRule
            .onNodeWithContentDescription(
                context.getString(R.string.all_apps_edu_popup_feedback_down)
            )
            .assertExists()
    }

    @Test
    fun dismissEnd_calledWhenDismissing() {
        var dismissEndCalled = false
        composeTestRule.setContent {
            AllAppsEduPopup(
                isDismissing = true,
                isDraggingOrSettling = false,
                initialPositiveFeedback = false,
                initialNegativeFeedback = false,
                onThumbsUpClick = {},
                onThumbsDownClick = {},
                onBackgroundClick = {},
                onDismissEnd = { dismissEndCalled = true },
            )
        }

        composeTestRule.waitForIdle()
        assertTrue(dismissEndCalled)
    }

    @Test
    fun dismissEnd_calledWhenDraggingOrSettling() {
        var dismissEndCalled = false
        composeTestRule.setContent {
            AllAppsEduPopup(
                isDismissing = false,
                isDraggingOrSettling = true,
                initialPositiveFeedback = false,
                initialNegativeFeedback = false,
                onThumbsUpClick = {},
                onThumbsDownClick = {},
                onBackgroundClick = {},
                onDismissEnd = { dismissEndCalled = true },
            )
        }

        composeTestRule.waitForIdle()
        assertTrue(dismissEndCalled)
    }

    @Test
    fun backgroundClick_outsidePopup_triggersCallback() {
        var backgroundClicked = false
        composeTestRule.setContent {
            AllAppsEduPopup(
                isDismissing = false,
                isDraggingOrSettling = false,
                initialPositiveFeedback = false,
                initialNegativeFeedback = false,
                onThumbsUpClick = {},
                onThumbsDownClick = {},
                onBackgroundClick = { backgroundClicked = true },
                onDismissEnd = {},
            )
        }

        val context = composeTestRule.activity

        composeTestRule
            .onNodeWithText(context.getString(R.string.triggering_launcher_all_apps_title_text))
            .assertExists() // sanity check

        // Click near the top-left edge of the screen to hit-test outside the center popup
        composeTestRule.onNodeWithTag("AllAppsEduPopupBackground").performTouchInput {
            click(Offset(10f, 10f))
        }

        composeTestRule.waitForIdle()
        assertTrue(backgroundClicked)
    }

    @Test
    fun backgroundClick_insidePopup_doesNotTriggerCallback() {
        var backgroundClicked = false
        composeTestRule.setContent {
            AllAppsEduPopup(
                isDismissing = false,
                isDraggingOrSettling = false,
                initialPositiveFeedback = false,
                initialNegativeFeedback = false,
                onThumbsUpClick = {},
                onThumbsDownClick = {},
                onBackgroundClick = { backgroundClicked = true },
                onDismissEnd = {},
            )
        }

        val context = composeTestRule.activity

        // Click inside the popup (such as on the title text) to verify it consumes the event
        composeTestRule
            .onNodeWithText(context.getString(R.string.triggering_launcher_all_apps_title_text))
            .performClick()

        composeTestRule.waitForIdle()
        assertFalse(backgroundClicked)
    }

    @Test
    fun thumbsUpClick_triggersCallbackAndUpdatesState() {
        var thumbsUpClicked = false
        var thumbsDownClicked = false

        composeTestRule.setContent {
            AllAppsEduPopup(
                isDismissing = false,
                isDraggingOrSettling = false,
                initialPositiveFeedback = false,
                initialNegativeFeedback = false,
                onThumbsUpClick = { thumbsUpClicked = true },
                onThumbsDownClick = { thumbsDownClicked = true },
                onBackgroundClick = {},
                onDismissEnd = {},
            )
        }

        val context = composeTestRule.activity
        val thumbsUpDesc = context.getString(R.string.all_apps_edu_popup_feedback_up)

        composeTestRule.onNodeWithContentDescription(thumbsUpDesc).performClick()
        composeTestRule.waitForIdle()

        assertTrue(thumbsUpClicked)
        assertFalse(thumbsDownClicked)
    }

    @Test
    fun thumbsDownClick_triggersCallbackAndUpdatesState() {
        var thumbsUpClicked = false
        var thumbsDownClicked = false

        composeTestRule.setContent {
            AllAppsEduPopup(
                isDismissing = false,
                isDraggingOrSettling = false,
                initialPositiveFeedback = false,
                initialNegativeFeedback = false,
                onThumbsUpClick = { thumbsUpClicked = true },
                onThumbsDownClick = { thumbsDownClicked = true },
                onBackgroundClick = {},
                onDismissEnd = {},
            )
        }

        val context = composeTestRule.activity
        val thumbsDownDesc = context.getString(R.string.all_apps_edu_popup_feedback_down)

        composeTestRule.onNodeWithContentDescription(thumbsDownDesc).performClick()
        composeTestRule.waitForIdle()

        assertTrue(thumbsDownClicked)
        assertFalse(thumbsUpClicked)
    }

    @Test
    fun thumbsUpClick_twice_togglesSelection() {
        var thumbsUpState = false
        composeTestRule.setContent {
            AllAppsEduPopup(
                isDismissing = false,
                isDraggingOrSettling = false,
                initialPositiveFeedback = false,
                initialNegativeFeedback = false,
                onThumbsUpClick = { thumbsUpState = it },
                onThumbsDownClick = {},
                onBackgroundClick = {},
                onDismissEnd = {},
            )
        }

        val context = composeTestRule.activity
        val thumbsUpDesc = context.getString(R.string.all_apps_edu_popup_feedback_up)
        val thumbsUpNode = composeTestRule.onNodeWithContentDescription(thumbsUpDesc)

        // First click
        thumbsUpNode.performClick()
        composeTestRule.waitForIdle()
        assertTrue(thumbsUpState)

        // Second click
        thumbsUpNode.performClick()
        composeTestRule.waitForIdle()
        assertFalse(thumbsUpState)
    }

    @Test
    fun thumbsUpThenThumbsDown_deselectsThumbsUp() {
        var thumbsUpState = false
        var thumbsDownState = false
        composeTestRule.setContent {
            AllAppsEduPopup(
                isDismissing = false,
                isDraggingOrSettling = false,
                initialPositiveFeedback = false,
                initialNegativeFeedback = false,
                onThumbsUpClick = { thumbsUpState = it },
                onThumbsDownClick = { thumbsDownState = it },
                onBackgroundClick = {},
                onDismissEnd = {},
            )
        }

        val context = composeTestRule.activity
        val thumbsUpDesc = context.getString(R.string.all_apps_edu_popup_feedback_up)
        val thumbsDownDesc = context.getString(R.string.all_apps_edu_popup_feedback_down)

        val thumbsUpNode = composeTestRule.onNodeWithContentDescription(thumbsUpDesc)
        val thumbsDownNode = composeTestRule.onNodeWithContentDescription(thumbsDownDesc)

        // Click thumbs up
        thumbsUpNode.performClick()
        composeTestRule.waitForIdle()
        assertTrue(thumbsUpState)

        // Click thumbs down
        thumbsDownNode.performClick()
        composeTestRule.waitForIdle()

        assertTrue(thumbsDownState)
        // Note: The UI callback doesn't explicitly send "false" to thumbsUp callback
        // when thumbs down is clicked. The ViewModel handles the preference deselection.
        // We can check that the UI semantics has updated the selection state.
        thumbsUpNode.assertIsNotSelected()
    }

    @Test
    fun thumbsDownThenThumbsUp_deselectsThumbsDown() {
        var thumbsUpState = false
        var thumbsDownState = false
        composeTestRule.setContent {
            AllAppsEduPopup(
                isDismissing = false,
                isDraggingOrSettling = false,
                initialPositiveFeedback = false,
                initialNegativeFeedback = false,
                onThumbsUpClick = { thumbsUpState = it },
                onThumbsDownClick = { thumbsDownState = it },
                onBackgroundClick = {},
                onDismissEnd = {},
            )
        }

        val context = composeTestRule.activity
        val thumbsUpDesc = context.getString(R.string.all_apps_edu_popup_feedback_up)
        val thumbsDownDesc = context.getString(R.string.all_apps_edu_popup_feedback_down)

        val thumbsUpNode = composeTestRule.onNodeWithContentDescription(thumbsUpDesc)
        val thumbsDownNode = composeTestRule.onNodeWithContentDescription(thumbsDownDesc)

        // Click thumbs down
        thumbsDownNode.performClick()
        composeTestRule.waitForIdle()
        assertTrue(thumbsDownState)

        // Click thumbs up
        thumbsUpNode.performClick()
        composeTestRule.waitForIdle()

        assertTrue(thumbsUpState)
        thumbsDownNode.assertIsNotSelected()
    }

    @Test
    fun thumbsDownClick_twice_togglesSelection() {
        var thumbsDownState = false
        composeTestRule.setContent {
            AllAppsEduPopup(
                isDismissing = false,
                isDraggingOrSettling = false,
                initialPositiveFeedback = false,
                initialNegativeFeedback = false,
                onThumbsUpClick = {},
                onThumbsDownClick = { thumbsDownState = it },
                onBackgroundClick = {},
                onDismissEnd = {},
            )
        }

        val context = composeTestRule.activity
        val thumbsDownDesc = context.getString(R.string.all_apps_edu_popup_feedback_down)
        val thumbsDownNode = composeTestRule.onNodeWithContentDescription(thumbsDownDesc)

        // First click
        thumbsDownNode.performClick()
        composeTestRule.waitForIdle()
        assertTrue(thumbsDownState)

        // Second click
        thumbsDownNode.performClick()
        composeTestRule.waitForIdle()
        assertFalse(thumbsDownState)
    }
}
