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
import android.util.AttributeSet
import android.widget.FrameLayout
import com.android.launcher3.ExtendedEditText
import com.android.launcher3.R
import com.android.launcher3.allapps.ActivityAllAppsContainerView
import com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem
import com.android.launcher3.allapps.SearchUiManager
import com.android.launcher3.search.SearchCallback
import com.android.launcher3.util.DefaultsValueProvider
import com.android.launcher3.views.ActivityContext
import java.util.ArrayList

/** View container for the floating search bar in All Apps. */
open class FloatingSearchInputView
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) :
    FrameLayout(context, attrs, defStyleAttr), SearchUiManager, SearchCallback<AdapterItem> {

    protected open var inputView: ExtendedEditText? = null
    protected var appsView: ActivityAllAppsContainerView<*>? = null
    protected val searchBarController: AllAppsSearchBarController = AllAppsSearchBarController()
    private var isInitialized = false

    open override fun requestFocus(direction: Int, previouslyFocusedRect: Rect?): Boolean {
        return getEditText()?.requestFocus(direction, previouslyFocusedRect)
            ?: super.requestFocus(direction, previouslyFocusedRect)
    }

    open override fun isSearchQueryEmpty(): Boolean = getEditText()?.text.isNullOrEmpty()

    open override fun initializeSearch(containerView: ActivityAllAppsContainerView<*>) {
        appsView = containerView
        inputView = findViewById(R.id.input)
        val activityContext: ActivityContext = ActivityContext.lookupContext(context)
        searchBarController.initialize(
            containerView.searchUiDelegate.createSearchAlgorithm(),
            inputView,
            activityContext,
            this,
        )
        containerView.searchUiDelegate.onInitializeSearchBar()
        isInitialized = true
    }

    open override fun onSearchResult(query: String, items: ArrayList<AdapterItem>?) {
        if (items != null) {
            appsView?.setSearchResults(items, true)
        }
    }

    open override fun onSearchResult(
        query: String,
        items: ArrayList<AdapterItem>?,
        searchResultCode: Int,
    ) {
        if (items != null) {
            appsView?.setSearchResults(items, searchResultCode, true)
        }
    }

    open override fun clearSearchResult() {
        appsView?.onClearSearchResult()
    }

    open override fun getEditText(): ExtendedEditText? {
        if (inputView == null) {
            inputView = findViewById(R.id.input)
        }
        return inputView
    }

    open override fun resetSearch() {
        if (!isInitialized) return
        searchBarController.reset()
        if (DefaultsValueProvider.get(context).isOnDesktop) {
            getEditText()?.requestFocus()
        }
    }

    open override fun setFocusedResultTitle(
        title: CharSequence?,
        subtitle: CharSequence?,
        showArrow: Boolean,
    ) {}

    open override fun refreshResults() {
        searchBarController.refreshSearchResult()
    }

    open override fun showSuggestions() {}

    open override fun inZeroState(): Boolean = isSearchQueryEmpty()
}
