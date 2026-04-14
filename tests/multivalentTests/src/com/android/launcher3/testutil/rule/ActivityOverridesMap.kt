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

package com.android.launcher3.testutil.rule

import android.app.Activity
import android.app.Application
import android.content.Context
import com.android.launcher3.Launcher
import com.android.launcher3.dragndrop.AddItemActivity
import com.android.launcher3.secondarydisplay.SecondaryDisplayLauncher
import com.android.launcher3.settings.SettingsActivity

open class ActivityOverridesMap {

    open fun getOverriddenActivity(className: String, app: Application): Activity? {
        return when (className) {
            Launcher::class.java.name ->
                object : Launcher() {
                    override fun getApplicationContext(): Context = app
                }
            SecondaryDisplayLauncher::class.java.name ->
                object : SecondaryDisplayLauncher() {
                    override fun getApplicationContext(): Context = app
                }
            SettingsActivity::class.java.name ->
                object : SettingsActivity() {
                    override fun getApplicationContext(): Context = app
                }
            AddItemActivity::class.java.name ->
                object : AddItemActivity() {
                    override fun getApplicationContext(): Context = app
                }

            else -> null
        }
    }
}
