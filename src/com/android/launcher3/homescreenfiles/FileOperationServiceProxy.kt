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
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Message
import android.os.PersistableBundle
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.annotation.WorkerThread
import androidx.core.os.BundleCompat
import com.android.launcher3.Flags.enableHomeScreenFilesCopyPaste
import com.android.launcher3.concurrent.annotations.Background
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.dagger.LauncherAppComponent
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.util.DaggerSingletonObject
import com.android.launcher3.util.LooperExecutor
import java.util.concurrent.CompletableFuture
import javax.inject.Inject

/**
 * Helper that proxies file operation requests needed to power CUJs for files on home screen to the
 * service provided by DocumentsUI - the default Files app on desktop devices. Intended to be a
 * temporary solution to be removed in favor of an analogous, yet to be implemented public API.
 */
@LauncherAppSingleton
class FileOperationServiceProxy
@Inject
constructor(
    @ApplicationContext private val context: Context,
    @Background private val executor: LooperExecutor,
    private val fileFactory: FileFactory,
    private val messengerFactory: MessengerFactory,
) {

    /** Returns whether the file operation service proxy is enabled. */
    val isEnabled: Boolean by lazy {
        if (!enableHomeScreenFilesCopyPaste()) {
            return@lazy false
        }

        // NOTE: This is a load-bearing check to ensure that we are proxying calls to the file
        // operation service that we expect and not to an imposter.
        runCatching {
                with(context.packageManager) {
                    resolveContentProvider(AUTH, 0)?.packageName?.let { packageName ->
                        checkPermission(MANAGE_DOCUMENTS, packageName)
                    } == PERMISSION_GRANTED
                }
            }
            .getOrElse {
                Log.e(TAG, "Failed to verify file operation service", it)
                false
            }
    }

    /**
     * Returns whether the file operation service is likely to support the URIs associated with the
     * given clip [description]. Note that this does NOT establish trust and any usages of this API
     * should degrade gracefully as false positives are possible.
     */
    fun isSupportedUntrusted(description: ClipDescription?): Boolean =
        description?.extras?.keySet()?.any { it.startsWith(DOCS_UI_EXTRA_PREFIX) } == true

    /**
     * Marks the specified clip [description] as likely being supported by the file operation
     * service. Note that this does NOT establish trust.
     */
    fun markSupportedUntrusted(description: ClipDescription) {
        if (description.extras == null) description.extras = PersistableBundle()
        description.extras.putString(DOCS_UI_EXTRA_PREFIX, null)
    }

    /**
     * Copies the file backed by the specified [uri] to the home screen temp directory. The returned
     * future completes with the URI of the created file if successful, otherwise null.
     */
    fun copyToHomeScreenTempDir(uri: Uri): CompletableFuture<Uri?> =
        CompletableFuture<Uri?>().also { future ->
            Log.d(TAG, "Attempting to copy to home screen temp directory")

            val onFinished: (Uri?) -> Unit = { uri: Uri? -> future.complete(uri) }

            if (!isEnabled) {
                Log.e(TAG, "Failed to copy due to disabled proxy")
                onFinished(null)
                return@also
            }

            CompletableFuture.runAsync(
                {
                    if (!ensureHomeScreenTempDir()) {
                        Log.e(TAG, "Failed to copy due to non-existent temp dir")
                        onFinished(null)
                        return@runAsync
                    }

                    val enqueued =
                        runCatching {
                                // NOTE: The file operation service operates on Document URIs.
                                val docUri =
                                    if (DocumentsContract.isDocumentUri(context, uri)) uri
                                    else MediaStore.getDocumentUri(context, uri)

                                context.contentResolver.call(
                                    AUTH,
                                    METHOD_COPY,
                                    TEMP_DIR_RELATIVE_PATH,
                                    Bundle().apply {
                                        putParcelable(ARG_CALLBACK, createCallback(onFinished))
                                        putParcelableArrayList(ARG_URIS, arrayListOf(docUri))
                                    },
                                )
                            }
                            .mapCatching { it?.getBoolean(RET_SUCCESS) == true }
                            .onFailure { Log.e(TAG, "Failed to copy due to broken contract", it) }
                            .getOrDefault(false)

                    if (!enqueued) {
                        Log.e(TAG, "Failed to enqueue copy operation")
                        onFinished.invoke(null)
                    }
                },
                executor,
            )
        }

    /**
     * Creates a callback for handling messages from a file operation.
     *
     * @param onFinished Invoked when the file operation has finished with the URI of the created
     *   file if successful, otherwise null.
     */
    private fun createCallback(onFinished: (Uri?) -> Unit) =
        messengerFactory.create(
            Handler(executor.looper) { msg ->
                when (msg.what) {
                    CB_MSG_FINISH -> {
                        onFinished.invoke(getFirstCreatedUriOrNull(msg))
                        true
                    }
                    else -> false
                }
            }
        )

    /** Ensures the existence of the home screen temp directory. */
    @WorkerThread
    private fun ensureHomeScreenTempDir() =
        runCatching {
                Environment.getExternalStorageDirectory()
                    .resolve(HomeScreenFilesProvider.HOME_SCREEN_FOLDER_RELATIVE_PATH)
                    .resolve(TEMP_DIR_RELATIVE_PATH)
                    .absolutePath
                    .let(fileFactory::create)
                    .run { exists() || mkdirs() }
            }
            .getOrElse {
                Log.e(TAG, "Failed to ensure home screen temp dir", it)
                false
            }

    /** Returns the first created URI, if one exists, from the specified message. */
    private fun getFirstCreatedUriOrNull(msg: Message) =
        BundleCompat.getParcelableArrayList(msg.data, CB_ARG_CREATED_URIS, Uri::class.java)
            ?.firstOrNull()

    companion object {
        private const val TAG = "FileOperationServiceProxy"

        @JvmField
        val INSTANCE = DaggerSingletonObject(LauncherAppComponent::getFileOperationServiceProxy)

        @VisibleForTesting const val ARG_CALLBACK = "callback"
        @VisibleForTesting const val ARG_URIS = "uris"
        @VisibleForTesting const val AUTH = "com.android.documentsui.home_screen_file_operations"
        @VisibleForTesting const val CB_ARG_CREATED_URIS = "createdUris"
        @VisibleForTesting const val CB_MSG_FINISH = 2
        @VisibleForTesting const val METHOD_COPY = "copyToHomeScreen"
        @VisibleForTesting const val RET_SUCCESS = "success"
        @VisibleForTesting const val TEMP_DIR_RELATIVE_PATH = ".tmp"

        // Used as part of an imperfect proxy to restrict operations from other apps to only those
        // originating from DocsUI. This does NOT establish trust and any usages should degrade
        // gracefully if extras matching this prefix are provided from another app.
        @VisibleForTesting const val DOCS_UI_EXTRA_PREFIX = "clipper:"
    }
}
