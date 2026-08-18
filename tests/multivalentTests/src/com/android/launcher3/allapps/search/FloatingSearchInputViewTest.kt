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

package com.android.launcher3.allapps.search

import android.content.Context
import android.graphics.Rect
import android.platform.test.flag.junit.SetFlagsRule
import android.view.LayoutInflater
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.launcher3.ExtendedEditText
import com.android.launcher3.R
import com.android.launcher3.allapps.ActivityAllAppsContainerView
import com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem
import com.android.launcher3.util.TestActivityContext
import com.google.common.truth.Truth.assertThat
import java.util.ArrayList
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@SmallTest
@RunWith(AndroidJUnit4::class)
class FloatingSearchInputViewTest {

    @get:Rule val setFlagsRule = SetFlagsRule()
    @get:Rule val context = TestActivityContext()

    private lateinit var vut: FloatingSearchInputView
    private lateinit var fakeAppsView: FakeAppsView

    private class FakeAppsView(context: TestActivityContext) :
        ActivityAllAppsContainerView<TestActivityContext>(context) {
        var lastReceivedItems: ArrayList<AdapterItem>? = null
        var lastSearchResultCode: Int? = null
        var cleared = false

        override fun onAppsUpdated() {}

        override fun rebindAdapters(force: Boolean) {}

        override fun setSearchResults(items: ArrayList<AdapterItem>?, notify: Boolean) {
            lastReceivedItems = items
        }

        override fun setSearchResults(
            items: ArrayList<AdapterItem>?,
            searchResultCode: Int,
            notify: Boolean,
        ) {
            lastReceivedItems = items
            lastSearchResultCode = searchResultCode
        }

        override fun onClearSearchResult() {
            cleared = true
        }
    }

    private class FakeEditText(context: Context) : ExtendedEditText(context) {
        var requestedDirection: Int? = null
        var requestedRect: Rect? = null

        override fun requestFocus(direction: Int, previouslyFocusedRect: Rect?): Boolean {
            requestedDirection = direction
            requestedRect = previouslyFocusedRect
            return true
        }
    }

    @Before
    fun setUp() {
        val inflater = LayoutInflater.from(context)
        vut = inflater.inflate(R.layout.floating_search_bar, null) as FloatingSearchInputView
        fakeAppsView = FakeAppsView(context)
    }

    @Test
    fun isSearchQueryEmpty_whenEmptyOrNull_returnsTrue() {
        assertThat(vut.isSearchQueryEmpty()).isTrue()

        val editText = vut.getEditText()
        editText?.setText("query")
        assertThat(vut.isSearchQueryEmpty()).isFalse()

        editText?.setText("")
        assertThat(vut.isSearchQueryEmpty()).isTrue()
    }

    @Test
    fun requestFocus_delegatesToEditText() {
        val fakeEditText = FakeEditText(context)

        class TestFloatingSearchInputView(context: Context) : FloatingSearchInputView(context) {
            override fun getEditText(): ExtendedEditText = fakeEditText
        }

        val testView = TestFloatingSearchInputView(context)
        val rect = Rect(0, 0, 10, 10)
        testView.requestFocus(1, rect)

        assertThat(fakeEditText.requestedDirection).isEqualTo(1)
        assertThat(fakeEditText.requestedRect).isEqualTo(rect)
    }

    @Test
    fun onSearchResult_forwardsResultsToAppsView() {
        vut.initializeSearch(fakeAppsView)
        val items = ArrayList<AdapterItem>()

        vut.onSearchResult("test", items)
        assertThat(fakeAppsView.lastReceivedItems).isSameInstanceAs(items)

        vut.onSearchResult("test", items, 42)
        assertThat(fakeAppsView.lastReceivedItems).isSameInstanceAs(items)
        assertThat(fakeAppsView.lastSearchResultCode).isEqualTo(42)
    }

    @Test
    fun clearSearchResult_forwardsToAppsView() {
        vut.initializeSearch(fakeAppsView)

        vut.clearSearchResult()
        assertThat(fakeAppsView.cleared).isTrue()
    }

    @Test
    fun resetSearch_clearsQuery() {
        vut.initializeSearch(fakeAppsView)
        val editText = vut.getEditText()!!
        editText.setText("test")

        vut.resetSearch()

        assertThat(vut.isSearchQueryEmpty()).isTrue()
    }

    @Test
    fun inZeroState_whenEmpty_returnsTrue() {
        assertThat(vut.inZeroState()).isTrue()

        val editText = vut.getEditText()!!
        editText.setText("query")
        assertThat(vut.inZeroState()).isFalse()
    }
}
