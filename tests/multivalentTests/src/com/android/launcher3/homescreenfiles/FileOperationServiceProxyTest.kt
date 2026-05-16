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
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import com.android.launcher3.Flags.FLAG_ENABLE_HOME_SCREEN_FILES_COPY_PASTE
import com.android.launcher3.homescreenfiles.FileOperationServiceProxy.Companion.AUTHORITY
import com.android.launcher3.homescreenfiles.FileOperationServiceProxy.Companion.DOCS_UI_EXTRA_PREFIX
import com.android.launcher3.testutil.rule.LazyInitRule.Companion.lazyP
import com.android.launcher3.testutil.rule.LazyInitRule.Companion.lazyRule
import com.android.launcher3.util.LauncherMultivalentJUnit
import com.android.launcher3.util.SandboxApplication
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.spy
import org.mockito.junit.MockitoJUnit
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/** Tests for [FileOperationServiceProxy]. */
@RunWith(LauncherMultivalentJUnit::class)
class FileOperationServiceProxyTest {

    @get:Rule(order = 1) val flags = SetFlagsRule()
    @get:Rule(order = 2) val mockito = MockitoJUnit.rule()

    @get:Rule(order = 3)
    val lazyInitRule = lazyRule(lazyP(SandboxApplication::class.java) { spy(SandboxApplication()) })

    private lateinit var app: SandboxApplication
    private lateinit var proxy: FileOperationServiceProxy

    @Before
    fun setUp() {
        app = lazyInitRule.get()
        whenever(app.packageManager).thenReturn(mock())
        proxy = FileOperationServiceProxy(app)
    }

    @Test
    @DisableFlags(FLAG_ENABLE_HOME_SCREEN_FILES_COPY_PASTE)
    fun testIsEnabledWhenCopyPasteIsDisabledAndContentProviderExists() {
        testIsEnabled(contentProviderExists = true, expectEnabled = false)
    }

    @Test
    @DisableFlags(FLAG_ENABLE_HOME_SCREEN_FILES_COPY_PASTE)
    fun testIsEnabledWhenCopyPasteIsDisabledAndContentProviderDoesNotExist() {
        testIsEnabled(contentProviderExists = false, expectEnabled = false)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_HOME_SCREEN_FILES_COPY_PASTE)
    fun testIsEnabledWhenCopyPasteIsEnabledAndContentProviderExists() {
        testIsEnabled(contentProviderExists = true, expectEnabled = true)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_HOME_SCREEN_FILES_COPY_PASTE)
    fun testIsEnabledWhenCopyPasteIsEnabledAndContentProviderDoesNotExist() {
        testIsEnabled(contentProviderExists = false, expectEnabled = false)
    }

    private fun testIsEnabled(contentProviderExists: Boolean, expectEnabled: Boolean) {
        whenever(app.packageManager.resolveContentProvider(AUTHORITY, 0))
            .thenReturn(if (contentProviderExists) mock() else null)
        assertThat(proxy.isEnabled).isEqualTo(expectEnabled)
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
        description.extras.putString(DOCS_UI_EXTRA_PREFIX, "value")
        assertTrue(proxy.isSupportedUntrusted(description))
    }
}
