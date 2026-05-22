/*
 * Copyright (C) 2022 The Android Open Source Project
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
package com.android.launcher3.tapl;

import static com.android.launcher3.testing.shared.TestProtocol.NORMAL_STATE_ORDINAL;

import androidx.annotation.NonNull;
import androidx.test.uiautomator.UiObject2;

public final class HomeAllApps extends AllApps {

    HomeAllApps(LauncherInstrumentation launcher) {
        super(launcher);
    }



    @Override
    protected LauncherInstrumentation.ContainerType getContainerType() {
        return LauncherInstrumentation.ContainerType.HOME_ALL_APPS;
    }

    @NonNull
    @Override
    public HomeAppIcon getAppIcon(String appName) {
        return (AllAppsAppIcon) super.getAppIcon(appName);
    }

    @NonNull
    @Override
    protected HomeAppIcon createAppIcon(UiObject2 icon) {
        return new AllAppsAppIcon(mLauncher, icon);
    }

    @Override
    protected boolean hasSearchBox() {
        return true;
    }

    @Override
    protected int getAppsListRecyclerTopPadding() {
        return mLauncher.getLauncherProcessInfo().getAppsListRecyclerTopPadding();
    }

    @NonNull
    @Override
    public Qsb getQsb() {
        return new AllAppsQsb(mLauncher, verifyActiveContainer());
    }

    @Override
    protected int getAllAppsScroll() {
        return mLauncher.getLauncherProcessInfo().getAllAppsScroll();
    }

    @Override
    protected void verifyVisibleContainerOnDismiss() {
        mLauncher.getWorkspace();
    }

    @Override
    public boolean isHomeState() {
        return true;
    }



    @Override
    protected void touchOutside(boolean tapRight, UiObject2 container) {
        mLauncher.runToState(
                () -> super.touchOutside(tapRight, container),
                NORMAL_STATE_ORDINAL,
                "touching outside");
    }

    @Override
    protected void pressMetaKey() {
        mLauncher.runToState(
                () -> super.pressMetaKey(),
                NORMAL_STATE_ORDINAL,
                "pressing meta key");
    }
}
