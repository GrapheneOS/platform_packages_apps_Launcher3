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

package com.android.launcher3.qsb

import android.app.role.OnRoleHoldersChangedListener
import android.app.role.RoleManager
import android.app.role.RoleManager.ROLE_SEARCH_ENGINE
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.os.Process
import android.provider.Settings
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.util.LooperExecutor
import com.android.launcher3.util.SafeCloseable
import javax.inject.Inject

/** An interface around platform APIs for search role, for easier testing and flagging */
interface SearchRoleApi {

    /** Returns the current role holder or null if search role is not available on the device */
    fun getRoleHolder(): RoleHolder?

    /**
     * Registers [callback] to be called whenever the role assignment changes. Returns a
     * [SafeCloseable] to unregister
     */
    fun registerHolderChangeListener(executor: LooperExecutor, callback: () -> Unit): SafeCloseable

    /** Returns an [Intent] to launch the role configuration if the role is available */
    fun getRoleConfigIntent(): Intent?
}

data class RoleHolder(val packageName: String?)

open class SecureSettingsRoleApiImpl
@Inject
constructor(@ApplicationContext private val context: Context) : SearchRoleApi {

    /** If the settings is empty, assume role is not available */
    override fun getRoleHolder(): RoleHolder? =
        Settings.Secure.getString(context.contentResolver, SEARCH_ENGINE_SETTINGS_KEY)?.let {
            RoleHolder(it)
        }

    override fun registerHolderChangeListener(
        executor: LooperExecutor,
        callback: () -> Unit,
    ): SafeCloseable {
        val observer =
            object : ContentObserver(executor.handler) {
                override fun onChange(selfChange: Boolean) = callback.invoke()
            }
        executor.execute {
            context.contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(SEARCH_ENGINE_SETTINGS_KEY),
                true /* notifyForDescendants */,
                observer,
            )
        }
        return SafeCloseable {
            executor.execute { context.contentResolver.unregisterContentObserver(observer) }
        }
    }

    override fun getRoleConfigIntent(): Intent? = null

    companion object {
        private const val SEARCH_ENGINE_SETTINGS_KEY = "selected_search_engine"
    }
}

class SearchRoleApiImpl @Inject constructor(@ApplicationContext context: Context) : SearchRoleApi {

    private val roleManager = context.getSystemService(RoleManager::class.java)

    override fun getRoleHolder(): RoleHolder? =
        if (roleManager.isRoleAvailable(ROLE_SEARCH_ENGINE))
            RoleHolder(roleManager.getRoleHolders(ROLE_SEARCH_ENGINE).firstOrNull())
        else null

    override fun registerHolderChangeListener(
        executor: LooperExecutor,
        callback: () -> Unit,
    ): SafeCloseable {

        val listener = OnRoleHoldersChangedListener { roleName, _ ->
            if (roleName == ROLE_SEARCH_ENGINE) callback.invoke()
        }
        roleManager.addOnRoleHoldersChangedListenerAsUser(
            executor,
            listener,
            Process.myUserHandle(),
        )
        return SafeCloseable {
            roleManager.removeOnRoleHoldersChangedListenerAsUser(listener, Process.myUserHandle())
        }
    }

    override fun getRoleConfigIntent(): Intent? =
        if (roleManager.isRoleAvailable(ROLE_SEARCH_ENGINE))
            Intent(Settings.ACTION_DEFAULT_SEARCH_ENGINE_SETTINGS)
        else null
}
