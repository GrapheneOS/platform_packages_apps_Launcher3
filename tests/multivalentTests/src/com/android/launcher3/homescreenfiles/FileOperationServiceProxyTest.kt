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
import android.os.PersistableBundle
import com.android.launcher3.util.LauncherMultivalentJUnit
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Tests for [FileOperationServiceProxy]. */
@RunWith(LauncherMultivalentJUnit::class)
class FileOperationServiceProxyTest {

    private lateinit var proxy: FileOperationServiceProxy

    @Before
    fun setUp() {
        proxy = FileOperationServiceProxy()
    }

    @Test
    fun testIsSupportedUnsafe() {
        // Case: [null] description.
        assertFalse(proxy.isSupportedUntrusted(null))

        // Case: description without extras.
        val description = ClipDescription("label", arrayOf("mimeType"))
        assertFalse(proxy.isSupportedUntrusted(description))

        // Case: description without DocsUI prefixed extras.
        description.extras = PersistableBundle().apply { putString("key", "value") }
        assertFalse(proxy.isSupportedUntrusted(description))

        // Case: description with DocsUI prefixed extras.
        description.extras.putString(FileOperationServiceProxy.DOCS_UI_EXTRA_PREFIX, "value")
        assertTrue(proxy.isSupportedUntrusted(description))
    }
}
