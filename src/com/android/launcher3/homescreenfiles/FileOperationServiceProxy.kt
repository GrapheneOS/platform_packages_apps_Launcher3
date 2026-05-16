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

package com.android.launcher3.homescreenfiles

import android.content.ClipDescription
import android.content.Context
import androidx.annotation.VisibleForTesting
import com.android.launcher3.Flags.enableHomeScreenFilesCopyPaste
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.dagger.LauncherAppSingleton
import javax.inject.Inject

/**
 * Helper that proxies file operation requests needed to power CUJs for files on home screen to the
 * service provided by DocumentsUI - the default Files app on desktop devices. Intended to be a
 * temporary solution to be removed in favor of an analogous, yet to be implemented public API.
 */
@LauncherAppSingleton
class FileOperationServiceProxy
@Inject
constructor(@ApplicationContext private val context: Context) {

    /** Returns whether the file operation service proxy is enabled. */
    val isEnabled: Boolean by lazy {
        enableHomeScreenFilesCopyPaste() &&
            context.packageManager.resolveContentProvider(AUTHORITY, 0) != null
    }

    /**
     * Returns whether the file operation service is likely to support the URIs associated with the
     * given clip [description]. Note that this does NOT establish trust and any usages of this API
     * should degrade gracefully as false positives are possible.
     */
    fun isSupportedUntrusted(description: ClipDescription?): Boolean =
        description?.extras?.keySet()?.any { it.startsWith(DOCS_UI_EXTRA_PREFIX) } == true

    companion object {
        @VisibleForTesting
        const val AUTHORITY = "com.android.documentsui.home_screen_file_operations"

        // Used as part of an imperfect proxy to restrict operations from other apps to only those
        // originating from DocsUI. This does NOT establish trust and any usages should degrade
        // gracefully if extras matching this prefix are provided from another app.
        @VisibleForTesting const val DOCS_UI_EXTRA_PREFIX = "clipper:"
    }
}
