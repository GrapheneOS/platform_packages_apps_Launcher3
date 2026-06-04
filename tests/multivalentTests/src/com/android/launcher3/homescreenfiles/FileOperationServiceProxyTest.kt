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

import android.Manifest.permission.MANAGE_DOCUMENTS
import android.content.ClipDescription
import android.content.ContentResolver
import android.content.pm.PackageManager
import android.content.pm.ProviderInfo
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Message
import android.os.Messenger
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.os.bundleOf
import androidx.core.os.persistableBundleOf
import com.android.launcher3.Flags.FLAG_ENABLE_HOME_SCREEN_FILES_COPY_PASTE
import com.android.launcher3.homescreenfiles.FileOperationServiceProxy.Companion.ARG_CALLBACK
import com.android.launcher3.homescreenfiles.FileOperationServiceProxy.Companion.ARG_URIS
import com.android.launcher3.homescreenfiles.FileOperationServiceProxy.Companion.AUTH
import com.android.launcher3.homescreenfiles.FileOperationServiceProxy.Companion.CB_ARG_CREATED_URIS
import com.android.launcher3.homescreenfiles.FileOperationServiceProxy.Companion.CB_ARG_FAILED_URIS
import com.android.launcher3.homescreenfiles.FileOperationServiceProxy.Companion.DOCS_UI_EXTRA_PREFIX
import com.android.launcher3.homescreenfiles.FileOperationServiceProxy.Companion.RET_SUCCESS
import com.android.launcher3.homescreenfiles.FileOperationServiceProxy.Companion.TEMP_DIR_RELATIVE_PATH
import com.android.launcher3.homescreenfiles.FileOperationServiceProxy.Method
import com.android.launcher3.homescreenfiles.FileOperationServiceProxy.Method.COPY
import com.android.launcher3.homescreenfiles.FileOperationServiceProxy.Method.COPY_OR_MOVE
import com.android.launcher3.homescreenfiles.HomeScreenFilesProvider.Companion.HOME_SCREEN_FOLDER_RELATIVE_PATH
import com.android.launcher3.testutil.rule.LazyInitRule.Companion.lazyP
import com.android.launcher3.testutil.rule.LazyInitRule.Companion.lazyRule
import com.android.launcher3.util.LauncherMultivalentJUnit
import com.android.launcher3.util.LooperExecutor
import com.android.launcher3.util.SandboxApplication
import com.android.launcher3.util.StaticMockRule
import com.android.launcher3.util.StaticMockRule.Companion.staticMockHelper
import com.android.launcher3.util.rule.setFlags
import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.spy
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/** Tests for [FileOperationServiceProxy]. */
@RunWith(LauncherMultivalentJUnit::class)
class FileOperationServiceProxyTest {

    private val documentsContract = staticMockHelper<DocumentsContract>()
    private val mediaStore = staticMockHelper<MediaStore>()

    @get:Rule(order = 1) val flags = SetFlagsRule()
    @get:Rule(order = 2) val mockito = StaticMockRule(documentsContract, mediaStore)

    @get:Rule(order = 3)
    val lazyInitRule = lazyRule(lazyP(SandboxApplication::class.java) { spy(SandboxApplication()) })

    @Mock private lateinit var contentResolver: ContentResolver
    @Mock private lateinit var executor: LooperExecutor
    @Mock private lateinit var fileFactory: FileFactory
    @Mock private lateinit var messengerFactory: MessengerFactory
    @Mock private lateinit var packageManager: PackageManager
    @Mock private lateinit var tempDir: File

    private lateinit var app: SandboxApplication
    private lateinit var proxy: FileOperationServiceProxy

    @Before
    fun setUp() {
        app = lazyInitRule.get()
        initMocks()
        proxy = createProxy()
    }

    @Test
    fun testIsEnabled() {
        // Case: Content provider is absent.
        testIsEnabled(
            contentProviderVerified = null,
            copyPasteEnabled = true,
            expectEnabled = false,
        )

        // Case: Content provider is unverified.
        testIsEnabled(
            contentProviderVerified = false,
            copyPasteEnabled = true,
            expectEnabled = false,
        )

        // Case: Content provider is verified but feature flag is disabled.
        testIsEnabled(
            contentProviderVerified = true,
            copyPasteEnabled = false,
            expectEnabled = false,
        )

        // Case: Content provider is verified and feature flag is enabled.
        testIsEnabled(contentProviderVerified = true, copyPasteEnabled = true, expectEnabled = true)
    }

    private fun testIsEnabled(
        contentProviderVerified: Boolean?,
        copyPasteEnabled: Boolean,
        expectEnabled: Boolean,
    ) {
        flags.setFlags(copyPasteEnabled, FLAG_ENABLE_HOME_SCREEN_FILES_COPY_PASTE)

        whenever(packageManager.resolveContentProvider(AUTH, 0))
            .thenReturn(
                if (contentProviderVerified == null) null
                else mock<ProviderInfo>().apply { packageName = FILE_OPERATION_SERVICE_PKG_NAME }
            )

        whenever(packageManager.checkPermission(MANAGE_DOCUMENTS, FILE_OPERATION_SERVICE_PKG_NAME))
            .thenReturn(
                if (contentProviderVerified == true) PackageManager.PERMISSION_GRANTED
                else PackageManager.PERMISSION_DENIED
            )

        assertThat(createProxy().isEnabled).isEqualTo(expectEnabled)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_HOME_SCREEN_FILES_COPY_PASTE)
    fun testCopyToHomeScreenTempDir() {
        testCopyOrMoveToHomeScreenTempDir(method = COPY)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_HOME_SCREEN_FILES_COPY_PASTE)
    fun testCopyOrMoveToHomeScreenTempDir() {
        testCopyOrMoveToHomeScreenTempDir(method = COPY_OR_MOVE)
    }

    private fun testCopyOrMoveToHomeScreenTempDir(method: Method) {
        // Case: Temp directory creation fails.
        testCopyOrMoveToHomeScreenTempDir(
            method = method,
            isTempDirAlreadyCreated = false,
            isTempDirCreationSuccessful = false,
            expectSuccess = false,
        )

        // Case: File operation fails to enqueue.
        testCopyOrMoveToHomeScreenTempDir(
            method = method,
            isEnqueueSuccessful = false,
            expectSuccess = false,
        )

        // Case: File operation fails during execution.
        testCopyOrMoveToHomeScreenTempDir(
            method = method,
            isOperationSuccessful = false,
            expectSuccess = false,
        )

        // Case: URI is unsupported.
        testCopyOrMoveToHomeScreenTempDir(
            method = method,
            isDocumentUri = false,
            isMediaStoreUri = false,
            expectSuccess = false,
        )

        // Case: URI is Document URI.
        testCopyOrMoveToHomeScreenTempDir(
            method = method,
            isDocumentUri = true,
            isMediaStoreUri = false,
            expectSuccess = true,
        )

        // Case: URI is Media Store URI.
        testCopyOrMoveToHomeScreenTempDir(
            method = method,
            isDocumentUri = false,
            isMediaStoreUri = true,
            expectSuccess = true,
        )
    }

    private fun testCopyOrMoveToHomeScreenTempDir(
        method: Method,
        isDocumentUri: Boolean = true,
        isEnqueueSuccessful: Boolean = true,
        isMediaStoreUri: Boolean = true,
        isOperationSuccessful: Boolean = true,
        isTempDirAlreadyCreated: Boolean = true,
        isTempDirCreationSuccessful: Boolean = true,
        expectSuccess: Boolean,
    ) {
        val uri = mock<Uri>()
        val createdUri = mock<Uri>()
        val documentUri = if (isDocumentUri) uri else mock()

        // Mock messenger factory.
        val handler = argumentCaptor<Handler>()
        val messenger = mock<Messenger>()
        whenever(messengerFactory.create(handler.capture())).thenReturn(messenger)

        // Mock content provider.
        whenever(
                contentResolver.call(
                    eq(AUTH),
                    eq(method.stringValue),
                    eq(TEMP_DIR_RELATIVE_PATH),
                    argThat {
                        getParcelable(ARG_CALLBACK, Messenger::class.java) == messenger &&
                            getParcelableArrayList(ARG_URIS, Uri::class.java) == listOf(documentUri)
                    },
                )
            )
            .thenAnswer { bundleOf(RET_SUCCESS to isEnqueueSuccessful) }

        // Mock documents contract.
        documentsContract
            .whenever { DocumentsContract.isDocumentUri(eq(app), eq(uri)) }
            .thenReturn(isDocumentUri)

        // Mock media store.
        mediaStore
            .whenever { MediaStore.getDocumentUri(eq(app), eq(uri)) }
            .let {
                if (isMediaStoreUri) it.thenReturn(documentUri)
                else it.thenThrow(RuntimeException())
            }

        // Mock temp directory.
        whenever(tempDir.exists()).thenReturn(isTempDirAlreadyCreated)
        whenever(tempDir.mkdirs()).thenReturn(isTempDirCreationSuccessful)

        // Attempt to copy or move to home screen temp directory.
        val future = proxy.copyOrMoveToHomeScreenTempDir(method, listOf(uri)).first()

        // Mock file operation result.
        if (isEnqueueSuccessful) {
            handler.allValues.firstOrNull()?.run {
                dispatchMessageImpl(
                    Message.obtain().apply {
                        val createdUriOrNull = createdUri.takeIf { isOperationSuccessful }
                        val failedUriOrNull = documentUri.takeIf { !isOperationSuccessful }
                        data =
                            bundleOf(
                                CB_ARG_CREATED_URIS to arrayListOf(createdUriOrNull),
                                CB_ARG_FAILED_URIS to arrayListOf(failedUriOrNull),
                            )
                    }
                )
            }
        }

        // Verify success/failure.
        assertThat(future.get()).isEqualTo(if (expectSuccess) createdUri else null)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_HOME_SCREEN_FILES_COPY_PASTE)
    fun testCopyBatchToHomeScreenTempDir() {
        testCopyOrMoveBatchToHomeScreenTempDir(method = COPY)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_HOME_SCREEN_FILES_COPY_PASTE)
    fun testCopyOrMoveBatchToHomeScreenTempDir() {
        testCopyOrMoveBatchToHomeScreenTempDir(method = COPY_OR_MOVE)
    }

    private fun testCopyOrMoveBatchToHomeScreenTempDir(method: Method) {
        data class TestCase(val documentUri: Uri, val expectSuccess: Boolean) {
            val expectedUri: Uri? = if (expectSuccess) mock() else null
        }

        // Define test cases.
        val testCases =
            with(mock<Uri>()) {
                listOf(
                    // Test success/failure of unique URIs.
                    TestCase(mock(), expectSuccess = true),
                    TestCase(mock(), expectSuccess = false),
                    TestCase(mock(), expectSuccess = true),
                    TestCase(mock(), expectSuccess = false),

                    // Test success/failure of duplicate URIs.
                    TestCase(this, expectSuccess = true),
                    TestCase(this, expectSuccess = false),
                    TestCase(this, expectSuccess = true),
                    TestCase(this, expectSuccess = false),
                )
            }

        // Cache document URIs.
        val documentUris = testCases.map(TestCase::documentUri)

        // Mock messenger factory.
        val handler = argumentCaptor<Handler>()
        val messenger = mock<Messenger>()
        whenever(messengerFactory.create(handler.capture())).thenReturn(messenger)

        // Mock content provider.
        whenever(
                contentResolver.call(
                    eq(AUTH),
                    eq(method.stringValue),
                    eq(TEMP_DIR_RELATIVE_PATH),
                    argThat {
                        getParcelable(ARG_CALLBACK, Messenger::class.java) == messenger &&
                            getParcelableArrayList(ARG_URIS, Uri::class.java) == documentUris
                    },
                )
            )
            .thenAnswer { bundleOf(RET_SUCCESS to true) }

        // Mock documents contract.
        documentsContract
            .whenever { DocumentsContract.isDocumentUri(eq(app), any()) }
            .thenAnswer { documentUris.contains(it.getArgument<Uri>(1)) }

        // Mock temp directory.
        whenever(tempDir.exists()).thenReturn(true)

        // Attempt to copy or move batch to home screen temp directory.
        val futures = proxy.copyOrMoveToHomeScreenTempDir(method, documentUris)

        // Mock file operation result.
        val createdUris = ArrayList<Uri>()
        val failedUris = ArrayList<Uri>()
        val notifyFileOperationResult = {
            handler.allValues.firstOrNull()?.run {
                dispatchMessageImpl(
                    Message.obtain().apply {
                        data =
                            bundleOf(
                                CB_ARG_CREATED_URIS to createdUris,
                                CB_ARG_FAILED_URIS to failedUris,
                            )
                    }
                )
            }
        }

        // Verify success/failure.
        // NOTE: Futures do not complete until file operation results are received.
        futures.forEachIndexed { index, future ->
            assertThat(future.isDone).isFalse()
            val testCase = testCases[index]
            when {
                testCase.expectSuccess -> createdUris.add(testCase.expectedUri!!)
                else -> failedUris.add(testCase.documentUri)
            }
            notifyFileOperationResult()
            assertThat(future.isDone).isTrue()
            assertThat(future.get()).isEqualTo(testCase.expectedUri)
        }
    }

    @Test
    fun testIsSupportedUnsafe() {
        // Case: [null] description.
        assertFalse(proxy.isSupportedUntrusted(null))

        // Case: description without extras.
        val description = ClipDescription("label", arrayOf("mimeType"))
        assertFalse(proxy.isSupportedUntrusted(description))

        // Case: description without DocsUI prefixed extras.
        description.extras = persistableBundleOf("key" to "value")
        assertFalse(proxy.isSupportedUntrusted(description))

        // Case: description with DocsUI prefixed extras.
        description.extras.putString(DOCS_UI_EXTRA_PREFIX, "value")
        assertTrue(proxy.isSupportedUntrusted(description))
    }

    @Test
    fun testMarkSupportedUnsafe() {
        // Verify state before marking description.
        val description = ClipDescription("label", arrayOf("mimeType"))
        assertFalse(proxy.isSupportedUntrusted(description))

        // Verify state after marking description.
        proxy.markSupportedUntrusted(description)
        assertTrue(proxy.isSupportedUntrusted(description))
    }

    private fun createProxy() =
        FileOperationServiceProxy(app, executor, fileFactory, messengerFactory)

    private fun initMocks() {
        initMockApp()
        initMockExecutor()
        initMockFileFactory()
        initMockPackageManager()
    }

    private fun initMockApp() {
        whenever(app.contentResolver).thenReturn(contentResolver)
        whenever(app.packageManager).thenReturn(packageManager)
    }

    private fun initMockExecutor() {
        whenever(executor.looper).thenReturn(mock())
        whenever(executor.execute(any())).thenAnswer { it.getArgument<Runnable>(0).run() }
    }

    private fun initMockFileFactory() {
        val tempDirAbsolutePath =
            Environment.getExternalStorageDirectory()
                .resolve(HOME_SCREEN_FOLDER_RELATIVE_PATH)
                .resolve(TEMP_DIR_RELATIVE_PATH)
                .absolutePath

        whenever(fileFactory.create(tempDirAbsolutePath)).thenReturn(tempDir)
    }

    private fun initMockPackageManager() {
        val providerInfo = mock<ProviderInfo>()
        providerInfo.packageName = FILE_OPERATION_SERVICE_PKG_NAME
        whenever(packageManager.resolveContentProvider(AUTH, 0)).thenReturn(providerInfo)
        whenever(packageManager.checkPermission(MANAGE_DOCUMENTS, FILE_OPERATION_SERVICE_PKG_NAME))
            .thenReturn(PackageManager.PERMISSION_GRANTED)
    }

    companion object {
        private const val FILE_OPERATION_SERVICE_PKG_NAME = "com.foo.bar"
    }
}
