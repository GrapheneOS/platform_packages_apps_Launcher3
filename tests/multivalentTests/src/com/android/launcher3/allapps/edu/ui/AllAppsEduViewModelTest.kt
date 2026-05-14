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

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@SmallTest
@RunWith(AndroidJUnit4::class)
class AllAppsEduViewModelTest {

    private lateinit var eduPrefs: AllAppsEduPrefs
    private lateinit var viewModel: AllAppsEduViewModel

    @Before
    fun setUp() {
        eduPrefs = AllAppsEduPrefs(ApplicationProvider.getApplicationContext())
        viewModel = AllAppsEduViewModel(eduPrefs)
    }

    @After
    fun tearDown() {
        eduPrefs.hasPositiveFeedback = false
        eduPrefs.hasNegativeFeedback = false
    }

    @Test
    fun onThumbsUpClick_updatesPrefsAndCallsClose() {
        // Setup: Start with negative feedback selected
        eduPrefs.hasNegativeFeedback = true

        var isClosed = false
        viewModel.onThumbsUpClick(selected = true) { isClosed = true }

        assertTrue(eduPrefs.hasPositiveFeedback)
        // Verify opposing state is cleared
        assertFalse(eduPrefs.hasNegativeFeedback)
        assertTrue(isClosed)
    }

    @Test
    fun onThumbsUpClick_unselected_doesNotCallClose() {
        var isClosed = false
        viewModel.onThumbsUpClick(selected = false) { isClosed = true }

        assertFalse(eduPrefs.hasPositiveFeedback)
        assertFalse(isClosed)
    }

    @Test
    fun onThumbsDownClick_updatesPrefs() {
        // Setup: Start with positive feedback selected
        eduPrefs.hasPositiveFeedback = true

        viewModel.onThumbsDownClick(selected = true)

        assertTrue(eduPrefs.hasNegativeFeedback)
        // Verify opposing state is cleared
        assertFalse(eduPrefs.hasPositiveFeedback)
    }

    @Test
    fun onThumbsDownClick_unselected_updatesPrefs() {
        viewModel.onThumbsDownClick(selected = false)

        assertFalse(eduPrefs.hasNegativeFeedback)
    }
}
