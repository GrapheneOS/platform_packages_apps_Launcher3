/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.quickstep.util;

import static com.android.quickstep.util.QuickstepProtoLogGroup.RECENTS_WINDOW;
import static com.android.quickstep.util.QuickstepProtoLogGroup.isProtoLogInitialized;

import android.app.ActivityManager;
import android.util.Log;
import android.window.DesktopExperienceFlags;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.internal.protolog.ProtoLog;
import com.android.internal.protolog.common.IProtoLogGroup;
import com.android.launcher3.Flags;

/**
 * Proxy class used for Recents Window ProtoLog support.
 * <p>
 * This file will have all of its static strings in the
 * {@link ProtoLog#d(IProtoLogGroup, String, Object...)} calls replaced by dynamic code/strings.
 * <p>
 * When a new Recents Window log needs to be added to the codebase, add it here under a new unique
 * method. Or, if an existing entry needs to be modified, simply update it here.
 */
public class RecentsWindowProtoLogProxy {
    private static final boolean IS_RECENTS_WINDOW_PROTOLOG_ENABLED =
            new DesktopExperienceFlags.DesktopExperienceFlag(Flags::enableRecentsWindowProtoLog,
                    false, Flags.FLAG_ENABLE_RECENTS_WINDOW_PROTO_LOG).isTrue();

    private static boolean willProtoLog() {
        return IS_RECENTS_WINDOW_PROTOLOG_ENABLED && isProtoLogInitialized();
    }

    private static void logToLogcatIfNeeded(String message, Object... args) {
        if (!willProtoLog() || !RECENTS_WINDOW.isLogToLogcat()) {
            Log.d(RECENTS_WINDOW.getTag(), String.format(message, args));
        }
    }

    public static void logOnStateSetStart(int displayId, @NonNull String stateName) {
        if (willProtoLog()) {
            ProtoLog.d(RECENTS_WINDOW,
                    "onStateSetStart: displayId=%d, state=%s",
                    displayId,
                    stateName);
        }
        logToLogcatIfNeeded("onStateSetStart: displayId=%d, state=%s", displayId, stateName);
    }

    public static void logOnStateSetEnd(int displayId, @NonNull String stateName) {
        if (willProtoLog()) {
            ProtoLog.d(RECENTS_WINDOW,
                    "onStateSetEnd: displayId=%d, state=%s",
                    displayId,
                    stateName);
        }
        logToLogcatIfNeeded("onStateSetEnd: displayId=%d, state=%s", displayId, stateName);
    }

    public static void logOnRepeatStateSetAborted(int displayId, @NonNull String stateName) {
        if (willProtoLog()) {
            ProtoLog.d(RECENTS_WINDOW,
                    "onRepeatStateSetAborted: displayId=%d, state=%s",
                    displayId,
                    stateName);
        }
        logToLogcatIfNeeded("onRepeatStateSetAborted: displayId=%d, state=%s",
                displayId,
                stateName);
    }

    public static void logStartRecentsWindow(
            int displayId, boolean isShowing, boolean windowViewIsNull) {
        if (willProtoLog()) {
            ProtoLog.d(RECENTS_WINDOW,
                    "Starting recents window: displayId=%d, isShowing=%b, windowViewIsNull=%b",
                    displayId,
                    isShowing,
                    windowViewIsNull);
        }
        logToLogcatIfNeeded(
                "Starting recents window: displayId=%d, isShowing=%b, windowViewIsNull=%b",
                displayId,
                isShowing,
                windowViewIsNull);
    }

    public static void logCleanup(int displayId, boolean isShowing) {
        if (willProtoLog()) {
            ProtoLog.d(RECENTS_WINDOW,
                    "Cleaning up recents window: displayId=%d, isShowing=%b",
                    displayId,
                    isShowing);
        }
        logToLogcatIfNeeded("Cleaning up recents window: displayId=%d, isShowing=%b",
                displayId,
                isShowing);
    }

    public static void logOnOverviewOverlayLeashInvalidated(int displayId) {
        if (willProtoLog()) {
            ProtoLog.d(RECENTS_WINDOW,
                    "onOverviewOverlayLeashInvalidated: displayId=%d",
                    displayId);
        }
        logToLogcatIfNeeded("onOverviewOverlayLeashInvalidated: displayId=%d", displayId);
    }

    public static void logCleanUpSurfaceControlViewHostInternal(int displayId) {
        if (willProtoLog()) {
            ProtoLog.d(RECENTS_WINDOW,
                    "cleanUpSurfaceControlViewHostInternal: displayId=%d",
                    displayId);
        }
        logToLogcatIfNeeded("cleanUpSurfaceControlViewHostInternal: displayId=%d", displayId);
    }

    public static void logOnActivityRestartAttempt(
            int displayId, @NonNull ActivityManager.RunningTaskInfo taskInfo) {
        if (willProtoLog()) {
            ProtoLog.d(RECENTS_WINDOW,
                    "onActivityRestartAttempt: displayId=%d, taskInfo=%s",
                    displayId,
                    taskInfo.toString());
        }
        logToLogcatIfNeeded("onActivityRestartAttempt: displayId=%d, taskInfo=%s",
                displayId,
                taskInfo.toString());
    }

    public static void logOnTaskMovedToFront(
            int displayId, @NonNull ActivityManager.RunningTaskInfo taskInfo) {
        if (willProtoLog()) {
            ProtoLog.d(RECENTS_WINDOW,
                    "onTaskMovedToFront: displayId=%d, taskInfo=%s",
                    displayId,
                    taskInfo.toString());
        }
        logToLogcatIfNeeded("onTaskMovedToFront: displayId=%d, taskInfo=%s",
                displayId,
                taskInfo.toString());
    }

    public static void logCreateSurfaceControlViewHostInternal(
            int displayId,
            @Nullable Object surfaceControlViewHost,
            @Nullable Object currentHostToken,
            @Nullable Object newHostToken) {
        if (willProtoLog()) {
            ProtoLog.d(RECENTS_WINDOW,
                    "createSurfaceControlViewHostInternal: displayId=%d, "
                            + "surfaceControlViewHost=%s, currentHostToken=%s, newHostToken=%s",
                    displayId,
                    surfaceControlViewHost,
                    currentHostToken,
                    newHostToken);
        }
        logToLogcatIfNeeded("createSurfaceControlViewHostInternal: displayId=%d, "
                        + "surfaceControlViewHost=%s, currentHostToken=%s, newHostToken=%s",
                displayId,
                surfaceControlViewHost,
                currentHostToken,
                newHostToken);
    }
}
