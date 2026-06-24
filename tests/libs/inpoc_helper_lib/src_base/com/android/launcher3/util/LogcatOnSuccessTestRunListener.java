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

package com.android.launcher3.util;

import android.os.FileUtils;
import android.os.ParcelFileDescriptor;
import android.util.Log;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.runner.Description;
import org.junit.runner.notification.Failure;
import org.junit.runner.notification.RunListener;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * A {@link RunListener} that saves logcat output when selected tests finish successfully.
 */
public class LogcatOnSuccessTestRunListener extends RunListener {
    private static final String TAG = "LogcatOnSuccess";

    private static final Set<String> TARGET_TESTS = new HashSet<>(Arrays.asList(
            // b/484032936
            "com.android.launcher3.util.LayoutImportExportHelperTest#exportWidgetFromWorkspace",

            // b/505883467
            "com.android.quickstep.TaplPrivateSpaceTest#testPrivateSpaceLockingBehaviour"
    ));

    private volatile boolean mCurrentTestFailed = false;

    @Override
    public void testStarted(Description description) throws Exception {
        super.testStarted(description);
        mCurrentTestFailed = false;
    }

    @Override
    public void testFailure(Failure failure) throws Exception {
        super.testFailure(failure);
        mCurrentTestFailed = true;
    }

    @Override
    public void testAssumptionFailure(Failure failure) {
        super.testAssumptionFailure(failure);
        mCurrentTestFailed = true;
    }

    @Override
    public void testIgnored(Description description) throws Exception {
        super.testIgnored(description);
        mCurrentTestFailed = true;
    }

    @Override
    public void testFinished(Description description) throws Exception {
        super.testFinished(description);

        if (mCurrentTestFailed || description.getMethodName() == null) {
            return;
        }
        String testName = description.getClassName() + "#" + description.getMethodName();
        if (TARGET_TESTS.contains(testName)) {
            saveLogcat(testName);
        }
    }

    private void saveLogcat(String testName) {
        File out = new File(InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getFilesDir(),
                "test_level-" + testName + "-logcat-on-success.txt");
        try {
            dumpCommand("logcat -d", out);
            Log.i(TAG, "Saved logcat on success for " + testName + " to " + out.getAbsolutePath());
        } catch (Exception e) {
            Log.e(TAG, "Failed to save logcat on success for " + testName, e);
        }
    }

    private static void dumpCommand(String cmd, File out) throws IOException {
        try (FileOutputStream fos = new FileOutputStream(out);
             ParcelFileDescriptor.AutoCloseInputStream in =
                     new ParcelFileDescriptor.AutoCloseInputStream(
                             InstrumentationRegistry.getInstrumentation()
                                     .getUiAutomation().executeShellCommand(cmd))) {
            FileUtils.copy(in, fos);
        }
    }
}
