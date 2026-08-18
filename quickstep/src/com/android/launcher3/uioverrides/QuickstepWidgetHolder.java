/**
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
package com.android.launcher3.uioverrides;

import static com.android.launcher3.uioverrides.QuickstepAppWidgetHostProvider.getStaticQuickstepHost;
import static com.android.launcher3.widget.ListenableAppWidgetHost.getWidgetHolderExecutor;

import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.util.SparseArray;
import android.widget.RemoteViews;

import androidx.annotation.NonNull;

import com.android.launcher3.util.IntSet;
import com.android.launcher3.util.SafeCloseable;
import com.android.launcher3.widget.LauncherAppWidgetHostView;
import com.android.launcher3.widget.LauncherAppWidgetHostView.Factory;
import com.android.launcher3.widget.LauncherAppWidgetProviderInfo;
import com.android.launcher3.widget.LauncherWidgetHolder;
import com.android.launcher3.widget.ListenableAppWidgetHost.HostListenerDelegate;
import com.android.launcher3.widget.ListenableAppWidgetHost.UpdateHandler;
import com.android.launcher3.widget.ListenableAppWidgetHost.UpdateKey;
import com.android.launcher3.widget.ListenableAppWidgetHost.UpdateKey.ProviderUpdate;
import com.android.launcher3.widget.ListenableAppWidgetHost.UpdateKey.ViewDataChanged;
import com.android.launcher3.widget.ListenableAppWidgetHost.UpdateKey.ViewsUpdate;

import dagger.assisted.Assisted;
import dagger.assisted.AssistedFactory;
import dagger.assisted.AssistedInject;

/**
 * {@link LauncherWidgetHolder} that puts the app widget host in the background
 */
public final class QuickstepWidgetHolder extends LauncherWidgetHolder {

    private final UpdateHandler mUpdateHandler = this::onWidgetUpdate;

    // Map to all pending updated keyed with appWidgetId;
    private final SparseArray<PendingUpdate> mPendingUpdateMap = new SparseArray<>();

    private final Factory mViewFactory;

    @AssistedInject
    public QuickstepWidgetHolder(
            @Assisted("UI_CONTEXT") @NonNull Context context,
            Factory viewFactory) {
        super(context, getStaticQuickstepHost());
        mViewFactory = viewFactory;
    }

    @Override
    protected void updateDeferredView() {
        int count = mPendingUpdateMap.size();
        for (int i = 0; i < count; i++) {
            int widgetId = mPendingUpdateMap.keyAt(i);
            AppWidgetHostView view = mViews.get(widgetId);
            PendingUpdate pendingUpdate = mPendingUpdateMap.valueAt(i);
            if (view == null || pendingUpdate == null) {
                continue;
            }
            if (pendingUpdate.providerInfo != null) {
                ProviderUpdate.INSTANCE.getAction().invoke(view, pendingUpdate.providerInfo);
            }
            if (pendingUpdate.remoteViews != null) {
                ViewsUpdate.INSTANCE.getAction().invoke(view, pendingUpdate.remoteViews);
            }
            pendingUpdate.changedViews.forEach(
                    viewId -> ViewDataChanged.INSTANCE.getAction().invoke(view, viewId));
        }
        mPendingUpdateMap.clear();
    }

    private <T> void onWidgetUpdate(int widgetId, UpdateKey<T> key, T data) {
        if (isListening()) {
            AppWidgetHostView view = mViews.get(widgetId);
            if (view == null) {
                return;
            }
            key.getAction().invoke(view, data);
            return;
        }

        PendingUpdate pendingUpdate = mPendingUpdateMap.get(widgetId);
        if (pendingUpdate == null) {
            pendingUpdate = new PendingUpdate();
            mPendingUpdateMap.put(widgetId, pendingUpdate);
        }

        switch (key) {
            case UpdateKey.ProviderUpdate ignored -> {
                // For provider change, remove all updates
                pendingUpdate.providerInfo = (AppWidgetProviderInfo) data;
                pendingUpdate.remoteViews = null;
                pendingUpdate.changedViews.clear();
            }
            case UpdateKey.ViewsUpdate ignored -> {
                // For views update, remove all previous updates, except the provider
                pendingUpdate.remoteViews = (RemoteViews) data;
            }
            case UpdateKey.ViewDataChanged ignored -> {
                pendingUpdate.changedViews.add((Integer) data);
            }
            case UpdateKey.CollectWidgetEvent ignored -> {
                // Nothing to do
            }
            default -> throw new IllegalStateException("Unexpected value: " + key);
        }
    }

    @Override
    protected boolean shouldListen(int flags) {
        return (flags & (FLAG_STATE_IS_NORMAL | FLAG_ACTIVITY_STARTED))
                == (FLAG_STATE_IS_NORMAL | FLAG_ACTIVITY_STARTED);
    }

    /**
     * Stop the host from updating the widget views
     */
    @Override
    public void stopListening() {
        getWidgetHolderExecutor().execute(() -> {
            mWidgetHost.setAppWidgetHidden();
            setListeningFlag(false);
        });
    }

    @Override
    public SafeCloseable addOnUpdateListener(int appWidgetId,
            LauncherAppWidgetProviderInfo appWidget, Runnable callback) {
        UpdateHandler handler = new UpdateHandler() {
            @Override
            public <T> void onWidgetUpdate(int widgetId, UpdateKey<T> key, T data) {
                if (ViewsUpdate.INSTANCE == key) {
                    callback.run();
                }
            }
        };
        HostListenerDelegate holderListener = mWidgetHost.getListenerDelegate(appWidgetId);
        holderListener.addUpdateHandler(handler);
        return () -> holderListener.removeUpdateHandler(handler);
    }

    /**
     * Recycling logic:
     * The holder doesn't maintain any states associated with the view, so if the view was
     * initially initialized by this holder, all its state are already set in the view. We just
     * update the RemoteViews for this view again, in case the widget sent an update during the
     * time between inflation and recycle.
     */
    @Override
    protected LauncherAppWidgetHostView recycleExistingView(LauncherAppWidgetHostView view) {
        RemoteViews views = mWidgetHost.getListenerDelegate(view.getAppWidgetId())
                .addUpdateHandler(mUpdateHandler);
        view.updateAppWidget(views);
        return view;
    }

    @NonNull
    @Override
    protected LauncherAppWidgetHostView createViewInternal(
            int appWidgetId, @NonNull LauncherAppWidgetProviderInfo appWidget) {
        LauncherAppWidgetHostView widgetView = mViewFactory.createView(mContext);
        widgetView.setAppWidget(appWidgetId, appWidget);
        widgetView.updateAppWidget(
                mWidgetHost.getListenerDelegate(appWidgetId).addUpdateHandler(mUpdateHandler));
        return widgetView;
    }

    /**
     * Clears all the views from the host
     */
    @Override
    public void clearViews() {
        mViews.clear();
        mWidgetHost.clearUpdateHandler(mUpdateHandler);
    }

    /**
     * Clears all the internal widget views excluding the update listeners
     */
    @Override
    public void clearWidgetViews() {
        mViews.clear();
    }


    /** A factory that generates new instances of {@code LauncherWidgetHolder} */
    @AssistedFactory
    public interface QuickstepWidgetHolderFactory extends WidgetHolderFactory {

        @Override
        QuickstepWidgetHolder newInstance(@Assisted("UI_CONTEXT") @NonNull Context context);
    }


    private static class PendingUpdate {
        public final IntSet changedViews = new IntSet();
        public AppWidgetProviderInfo providerInfo;
        public RemoteViews remoteViews;
    }
}
