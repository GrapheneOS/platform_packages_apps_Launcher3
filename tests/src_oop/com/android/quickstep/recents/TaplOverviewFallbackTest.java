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
package com.android.quickstep.recents;

import static com.android.launcher3.tapl.LauncherInstrumentation.WAIT_TIME_MS;
import static com.android.launcher3.util.rule.TestStabilityRule.LOCAL;
import static com.android.launcher3.util.ui.ActivityStartUtils.getAppPackageName;
import static com.android.launcher3.util.ui.ActivityStartUtils.resolveSystemApp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Intent;
import android.platform.test.rule.ChangeLauncherRule;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.LargeTest;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.Until;

import com.android.launcher3.tapl.BaseOverview;
import com.android.launcher3.tapl.LaunchedAppState;
import com.android.launcher3.tapl.OverviewTask;
import com.android.launcher3.util.TestConstants;
import com.android.launcher3.util.rule.TestStabilityRule.DesktopStability;
import com.android.quickstep.AbstractQuickStepTest;

import org.junit.Before;
import org.junit.Ignore;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TestRule;
import org.junit.runner.RunWith;

@LargeTest
@RunWith(AndroidJUnit4.class)
public class TaplOverviewFallbackTest extends AbstractQuickStepTest {

    private static final String FAKE_LAUNCHER_TITLE = "Fake3PLauncher";

    private static final String FAKE_3P_LAUNCHER_APK_PATH =
            "/data/local/tmp/launcher/test/apps/Fake3PLauncher.apk";
    private static final String FAKE_3P_LAUNCHER_PACKAGE_NAME =
            "com.android.launcher3.testcomponent.launcher_3p";

    private static final ComponentName FAKE_3P_LAUNCHER_COMPONENT_NAME = new ComponentName(
            FAKE_3P_LAUNCHER_PACKAGE_NAME,
            FAKE_3P_LAUNCHER_PACKAGE_NAME + ".Fake3PLauncher"
    );

    @Rule
    public final TestRule changeLauncherRule = new ChangeLauncherRule(
            FAKE_3P_LAUNCHER_COMPONENT_NAME, FAKE_3P_LAUNCHER_APK_PATH);

    @Before
    public void setUp() throws Exception {
        super.setUp();
        clearAllRecentTasks();
    }

    @Test
    @DesktopStability(flavors = LOCAL, bug = 486280556)
    @Ignore("b/505402461 - Re-enable once the test is fixed.")
    public void goToOverviewFromHome() {
        startAppFast(resolveSystemApp(Intent.CATEGORY_APP_CALCULATOR), /* forceFullScreen= */ true);
        LaunchedAppState home3p = mLauncher.goHomeFor3PLauncher();
        assertTrue("3P Launcher not visible", mDevice.wait(Until.hasObject(
                By.pkg(FAKE_3P_LAUNCHER_PACKAGE_NAME).text(FAKE_LAUNCHER_TITLE)),
                WAIT_TIME_MS));

        home3p.switchToOverview();
    }

    //@NavigationModeSwitch
    @Test
    @DesktopStability(flavors = LOCAL, bug = 486280556)
    public void goToOverviewFromApp() {
        startAppFast(resolveSystemApp(Intent.CATEGORY_APP_CALCULATOR), /* forceFullScreen= */ true);

        mLauncher.getLaunchedAppState().switchToOverview();
    }

    @Test
    @DesktopStability(flavors = LOCAL, bug = 486280556)
    public void testOverview() throws Exception {
        startAppFast(resolveSystemApp(Intent.CATEGORY_APP_CALCULATOR), /* forceFullScreen= */ true);
        startTestActivity(9, /* forceFullScreen= */ true);
        startTestActivity(2, /* forceFullScreen= */ true);
        assertEquals("Expected 3 apps in the task list", 3, getRecentTaskCount());

        BaseOverview overview = mLauncher.goHomeFor3PLauncher().switchToOverview();

        // Test flinging forward and backward.
        overview.flingForward();
        overview.getVisibleTaskByName("Calculator");

        overview.flingBackward();
        overview.getVisibleTaskByName("TestActivity2");

        // Test opening a task.
        overview.getCurrentTask().open();
        assertTrue("Test activity didn't open from Overview", mDevice.wait(Until.hasObject(
                By.pkg(getAppPackageName()).text("TestActivity2")),
                TestConstants.DEFAULT_UI_TIMEOUT));

        // Test dismissing a task.
        final int numTasks = getRecentTaskCount();
        assertEquals("Expected 3 apps in the task list", 3, numTasks);
        overview = mLauncher.goHomeFor3PLauncher().switchToOverview();
        OverviewTask task = overview.getCurrentTask();
        assertNotNull("overview.getCurrentTask() returned null", task);
        task.dismiss();

        assertEquals("Dismissing a task didn't remove 1 task from Overview",
                numTasks - 1, getRecentTaskCount());

        // Test dismissing all tasks.
        overview.dismissAllTasks();
        if (!mLauncher.getLauncherProcessInfo().isInDesktopFirstMode()) {
            assertTrue("3P Launcher not visible", mDevice.wait(Until.hasObject(
                            By.pkg(FAKE_3P_LAUNCHER_PACKAGE_NAME).text(FAKE_LAUNCHER_TITLE)),
                    WAIT_TIME_MS));
            overview = mLauncher.getLaunchedAppState().switchToOverview();
        }
        assertTrue("Overview was not empty after dismissing all", overview.isEmpty());
    }
}
