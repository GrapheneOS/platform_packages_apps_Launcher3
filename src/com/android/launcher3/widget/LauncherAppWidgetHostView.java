/*
 * Copyright (C) 2009 The Android Open Source Project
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

package com.android.launcher3.widget;

import static android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID;

import static com.android.launcher3.util.ViewEx.captureSnapshotAsDrawable;

import android.animation.Animator;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Parcelable;
import android.os.SystemClock;
import android.os.Trace;
import android.util.Log;
import android.util.SparseArray;
import android.util.SparseBooleanArray;
import android.util.SparseIntArray;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewDebug;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.AdapterView;
import android.widget.Advanceable;
import android.widget.RemoteViews;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;

import com.android.launcher3.CheckLongPressHelper;
import com.android.launcher3.Flags;
import com.android.launcher3.R;
import com.android.launcher3.Reorderable;
import com.android.launcher3.dragndrop.DraggableView;
import com.android.launcher3.popup.Poppable;
import com.android.launcher3.popup.PoppableType;
import com.android.launcher3.touch.CustomEventsTouchHandler;
import com.android.launcher3.touch.CustomTouchDelegate;
import com.android.launcher3.touch.WorkspaceWidgetCustomActionsListener;
import com.android.launcher3.util.Executors;
import com.android.launcher3.util.MultiTranslateDelegate;
import com.android.launcher3.util.Themes;
import com.android.launcher3.util.TouchUtil;
import com.android.launcher3.util.WeakDroppableExecutor;
import com.android.launcher3.views.ActivityContext;
import com.android.launcher3.views.BaseDragLayer;
import com.android.launcher3.views.BaseDragLayer.TouchCompleteListener;
import com.android.launcher3.views.UpdateDeferrableView;
import com.android.launcher3.widget.util.WidgetAnimations;

import java.util.ArrayList;
import java.util.function.Function;

import javax.inject.Inject;

/**
 * {@inheritDoc}
 */
public class LauncherAppWidgetHostView extends AppWidgetHostView
        implements TouchCompleteListener, View.OnLongClickListener, UpdateDeferrableView, Poppable,
        CustomTouchDelegate, DraggableView, Reorderable {

    private static final String TAG = "LauncherAppWidgetHostView";

    // Related to the auto-advancing of widgets
    private static final long ADVANCE_INTERVAL = 20000;
    private static final long ADVANCE_STAGGER = 250;

    // Maintains a list of widget ids which are supposed to be auto advanced.
    private static final SparseBooleanArray sAutoAdvanceWidgetIds = new SparseBooleanArray();
    // Maximum duration for which updates can be deferred.
    private static final long UPDATE_LOCK_TIMEOUT_MILLIS = 1000;

    private static final String TRACE_METHOD_NAME = "appwidget load-widget ";

    private static final Function<AppWidgetHostView, View> DEFAULT_ERROR_FACTORY = w ->
            LayoutInflater.from(w.getContext()).inflate(R.layout.appwidget_error, w, false);
    private static final ViewOutlineProvider VIEW_OUTLINE_PROVIDER = new ViewOutlineProvider() {
        @Override
        public void getOutline(View view, Outline outline) {
            // Since ShortcutAndWidgetContainer sets clipChildren to false, we should restrict the
            // outline to be the view bounds, otherwise widgets might draw themselves outside of
            // the launcher view. Setting alpha to 0 to match the previous behavior.
            outline.setRect(0, 0, view.getWidth(), view.getHeight());
            outline.setAlpha(.0f);
        }
    };

    protected final ActivityContext mActivityContext;
    protected final LayoutInflater mInflater;
    private final int mFocusRectOutsets;

    private final CheckLongPressHelper mLongPressHelper = new CheckLongPressHelper(this, this);;
    private final CustomEventsTouchHandler mCustomEventsTouchHandler =
            new CustomEventsTouchHandler(this, (event) -> true, (event) -> false);

    private final Rect mEnforcedRectangle = new Rect();
    private final float mEnforcedCornerRadius;
    private final ViewOutlineProvider mCornerRadiusEnforcementOutline = new ViewOutlineProvider() {
        @Override
        public void getOutline(View view, Outline outline) {
            if (mEnforcedRectangle.isEmpty() || mEnforcedCornerRadius <= 0) {
                outline.setEmpty();
            } else {
                outline.setRoundRect(mEnforcedRectangle, mEnforcedCornerRadius);
            }
        }
    };
    private final MultiTranslateDelegate mTranslateDelegate = new MultiTranslateDelegate(this);

    private boolean mIsScrollable;
    private boolean mIsAttachedToWindow;
    private boolean mIsAutoAdvanceRegistered;
    private Runnable mAutoAdvanceRunnable;

    private long mDeferUpdatesUntilMillis = 0;
    private RemoteViews mLastRemoteViews;
    private Animator mWidgetTransitionAnimation = null;
    private Drawable mLastTransitionSnapshot = null;
    private View mAnimatingView = null;
    private boolean mPlayedWidgetLoadedAnim = false;

    private boolean mReapplyOnResumeUpdates = false;

    private boolean mTrackingWidgetUpdate = false;

    private boolean mIsLastTouchFromMouse;
    private Function<AppWidgetHostView, View> mErrorViewFactory = DEFAULT_ERROR_FACTORY;
    private boolean mIsCornerRadiusEnforced;
    private boolean mShouldDelayChildPressedState = false;

    /**
     * The scaleX and scaleY value such that the widget fits within its cellspans, scaleX = scaleY.
     */
    private float mScaleToFit = 1f;
    private float mScaleForReorderBounce = 1f;
    @ViewDebug.ExportedProperty(category = "launcher")
    private boolean mChildrenFocused;
    private boolean mDisableSetPadding = false;

    protected LauncherAppWidgetHostView(Context context) {
        super(context);
        setClipToOutline(true);

        mInflater = LayoutInflater.from(context);
        mEnforcedCornerRadius = RoundedCornerEnforcement.computeEnforcedRadius(getContext());
        mActivityContext = ActivityContext.lookupContext(context);
        mFocusRectOutsets = context.getResources().getDimensionPixelSize(
                R.dimen.focus_rect_widget_outsets);

        var droppableExecutor = new WeakDroppableExecutor(Executors.THREAD_POOL_EXECUTOR);
        mActivityContext.closeOnDestroy(droppableExecutor::dropAll);
        setExecutor(droppableExecutor);

        if (Flags.enableCursorDrivenWorkflows()) {
            setCustomActionsListener(WorkspaceWidgetCustomActionsListener.INSTANCE);
        }
        setAccessibilityDelegate(mActivityContext.getAccessibilityDelegate());
        setBackgroundResource(R.drawable.widget_internal_focus_bg);
        setDefaultFocusHighlightEnabled(false);


        if (Themes.getAttrBoolean(context, R.attr.isWorkspaceDarkText)) {
            setOnLightBackground(true);
        }
    }

    @Override
    public void setColorResources(@Nullable SparseIntArray colors) {
        if (colors == null) {
            resetColorResources();
        } else {
            super.setColorResources(colors);
        }
    }

    @Override
    public boolean onLongClick(View view) {
        beforeDragStart();
        view.performLongClick();
        return true;
    }

    @Override
    public void setAppWidget(int appWidgetId, AppWidgetProviderInfo info) {
        // Prevent default padding being set on the view based on provider info. Launcher manages
        // its own widget spacing
        mDisableSetPadding = true;
        super.setAppWidget(appWidgetId, info);
        mDisableSetPadding = false;
        if (!mTrackingWidgetUpdate && appWidgetId != INVALID_APPWIDGET_ID) {
            mTrackingWidgetUpdate = true;
            Trace.beginAsyncSection(TRACE_METHOD_NAME + info.provider, appWidgetId);
            Log.i(TAG, "App widget created with id: " + appWidgetId);
        }
    }

    @Override
    public void updateAppWidget(RemoteViews remoteViews) {
        if (mTrackingWidgetUpdate && remoteViews != null) {
            Log.i(TAG, "App widget with id: " + getAppWidgetId() + " loaded");
            Trace.endAsyncSection(
                    TRACE_METHOD_NAME + getAppWidgetInfo().provider, getAppWidgetId());
            mTrackingWidgetUpdate = false;
        }
        mLastRemoteViews = remoteViews;
        mReapplyOnResumeUpdates = isDeferringUpdates();
        if (mReapplyOnResumeUpdates) {
            return;
        }

        super.updateAppWidget(remoteViews);

        // The provider info or the views might have changed.
        checkIfAutoAdvance();
    }

    public RemoteViews getLastRemoteViews() {
        return mLastRemoteViews;
    }

    @Override
    public void onViewAdded(View child) {
        super.onViewAdded(child);
        mReapplyOnResumeUpdates |= isDeferringUpdates();
    }

    @Override
    public void onViewRemoved(View child) {
        super.onViewRemoved(child);
        mReapplyOnResumeUpdates |= isDeferringUpdates();
    }

    @Override
    protected void prepareView(View newView) {
        super.prepareView(newView);
        if (Flags.enableSeamlessWidgetTransition()
                && getChildCount() > 0 && getWidth() > 0 && getHeight() > 0
                && mLastRemoteViews != null && !mPlayedWidgetLoadedAnim) {
            mPlayedWidgetLoadedAnim = true;
            Drawable snapshot = captureSnapshotAsDrawable(
                    this, "WidgetUpdateSnapshot", getWidth(), getHeight());
            startTransitionAnimation(newView, snapshot);
        }
    }

    private void startTransitionAnimation(View newView, Drawable snapshot) {
        newView.setAlpha(0f);
        newView.setScaleX(0.8f);
        newView.setScaleY(0.8f);
        animateWidgetTransition(newView, snapshot);
    }

    private void animateWidgetTransition(View newView, Drawable snapshot) {
        cancelTransitionAnimation();

        mAnimatingView = newView;
        mLastTransitionSnapshot = snapshot;

        WidgetAnimations widgetAnimator = new WidgetAnimations();
        mWidgetTransitionAnimation = widgetAnimator.animateCrossFadeToNewWidget(
                this,
                newView,
                snapshot,
                () -> {
                    mWidgetTransitionAnimation = null;
                    mLastTransitionSnapshot = null;
                    mAnimatingView = null;
                }
        );
    }

    private void cancelTransitionAnimation() {
        if (mWidgetTransitionAnimation != null) {
            mWidgetTransitionAnimation.cancel();
            mWidgetTransitionAnimation = null;
        }
        if (mAnimatingView != null) {
            mAnimatingView.setAlpha(1f);
            mAnimatingView.setScaleX(1f);
            mAnimatingView.setScaleY(1f);
            mAnimatingView = null;
        }
        if (mLastTransitionSnapshot != null) {
            getOverlay().remove(mLastTransitionSnapshot);
            mLastTransitionSnapshot = null;
        }
    }

    private boolean checkScrollableRecursively(ViewGroup viewGroup) {
        if (viewGroup instanceof AdapterView) {
            return true;
        } else {
            for (int i = 0; i < viewGroup.getChildCount(); i++) {
                View child = viewGroup.getChildAt(i);
                if (child instanceof ViewGroup) {
                    if (checkScrollableRecursively((ViewGroup) child)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean isTaggedAsScrollable() {
        return mLastRemoteViews != null && mLastRemoteViews.getDrawInstructions() != null;
    }

    /**
     * Returns true if the application of {@link RemoteViews} through {@link #updateAppWidget} are
     * currently being deferred.
     * @see #setUpdatesDeferred
     */
    private boolean isDeferringUpdates() {
        return SystemClock.uptimeMillis() < mDeferUpdatesUntilMillis;
    }

    /**
     * Begin deferring the application of any {@link RemoteViews} updates made through
     * {@link #updateAppWidget} until deferring has been stopped or the next
     * {@link #updateAppWidget} call after {@link #UPDATE_LOCK_TIMEOUT_MILLIS} have elapsed.
     */
    @Override
    public void setUpdatesDeferred(boolean isDeferred) {
        if (isDeferred) {
            mDeferUpdatesUntilMillis = SystemClock.uptimeMillis() + UPDATE_LOCK_TIMEOUT_MILLIS;
        } else {
            mDeferUpdatesUntilMillis = 0;
            if (mReapplyOnResumeUpdates) {
                updateAppWidget(mLastRemoteViews);
            }
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (Flags.enableCursorDrivenWorkflows()) {
            mIsLastTouchFromMouse = ev.isFromSource(InputDevice.SOURCE_MOUSE);
        }
        if (ev.getAction() == MotionEvent.ACTION_DOWN) {
            BaseDragLayer<?> dragLayer = mActivityContext.getDragLayer();
            if (mIsScrollable) {
                dragLayer.requestDisallowInterceptTouchEvent(true);
            }
            dragLayer.setTouchCompleteListener(this);
        }
        if (Flags.enableCursorDrivenWorkflows()) {
            onDelegateTouchEvent(ev);
            // Intercept right clicks to prevent them from reaching child views and triggering
            // click actions. Drag gestures are handled at the DragLayer level once drag starts.
            return TouchUtil.isMouseRightClickDownOrMove(ev);
        }
        mLongPressHelper.onTouchEvent(ev);
        return mLongPressHelper.hasPerformedLongPress();
    }

    @Override
    public void requestDisallowInterceptTouchEvent(boolean disallow) {
        // Prevent interactive child views from locking touch interception during mouse
        // interactions, allowing parent layers to monitor and intercept mouse gestures for drag.
        if (Flags.enableCursorDrivenWorkflows() && mIsLastTouchFromMouse && disallow) {
            return;
        }
        super.requestDisallowInterceptTouchEvent(disallow);
    }

    /**
     * Called before a drag operation begins.
     */
    public void beforeDragStart() {
        // If the widget is scrollable, this reverses the disallowInterceptTouchEvent request
        // made during ACTION_DOWN, allowing the DragLayer to properly take over the touch stream.
        if (mIsScrollable) {
            mActivityContext.getDragLayer().requestDisallowInterceptTouchEvent(false);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (Flags.enableCursorDrivenWorkflows()) {
            return onDelegateTouchEvent(ev);
        }
        mLongPressHelper.onTouchEvent(ev);
        // We want to keep receiving though events to be able to cancel long press on ACTION_UP
        return true;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        mIsAttachedToWindow = true;
        checkIfAutoAdvance();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();

        // We can't directly use isAttachedToWindow() here, as this is called before the internal
        // state is updated. So isAttachedToWindow() will return true until next frame.
        mIsAttachedToWindow = false;
        checkIfAutoAdvance();
        cancelTransitionAnimation();
    }

    @Override
    public void cancelLongPress() {
        super.cancelLongPress();
        if (!Flags.enableCursorDrivenWorkflows()) {
            mLongPressHelper.cancelLongPress();
        }
    }

    @Override
    public void getFocusedRect(Rect r) {
        super.getFocusedRect(r);
        // Outset to a larger rect for drawing a padding between focus outline and widget
        r.inset(mFocusRectOutsets, mFocusRectOutsets);
    }

    @Override
    public void onTouchComplete() {
        if (!Flags.enableCursorDrivenWorkflows() && !mLongPressHelper.hasPerformedLongPress()) {
            // If a long press has been performed, we don't want to clear the record of that since
            // we still may be receiving a touch up which we want to intercept
            mLongPressHelper.cancelLongPress();
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        try {
            super.onLayout(changed, left, top, right, bottom);
        } catch (final RuntimeException e) {
            post(this::switchToErrorView);
        }

        enforceRoundedCorners();
        mIsScrollable = isTaggedAsScrollable() || checkScrollableRecursively(this);
        mCustomEventsTouchHandler.setScrollable(mIsScrollable);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(getClass().getName());
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        maybeRegisterAutoAdvance();
    }

    private void checkIfAutoAdvance() {
        boolean isAutoAdvance = false;
        Advanceable target = getAdvanceable();
        if (target != null) {
            isAutoAdvance = true;
            target.fyiWillBeAdvancedByHostKThx();
        }

        boolean wasAutoAdvance = sAutoAdvanceWidgetIds.indexOfKey(getAppWidgetId()) >= 0;
        if (isAutoAdvance != wasAutoAdvance) {
            if (isAutoAdvance) {
                sAutoAdvanceWidgetIds.put(getAppWidgetId(), true);
            } else {
                sAutoAdvanceWidgetIds.delete(getAppWidgetId());
            }
            maybeRegisterAutoAdvance();
        }
    }

    private Advanceable getAdvanceable() {
        AppWidgetProviderInfo info = getAppWidgetInfo();
        if (info == null || info.autoAdvanceViewId == NO_ID || !mIsAttachedToWindow) {
            return null;
        }
        View v = findViewById(info.autoAdvanceViewId);
        return (v instanceof Advanceable) ? (Advanceable) v : null;
    }

    private void maybeRegisterAutoAdvance() {
        Handler handler = getHandler();
        boolean shouldRegisterAutoAdvance = getWindowVisibility() == VISIBLE && handler != null
                && (sAutoAdvanceWidgetIds.indexOfKey(getAppWidgetId()) >= 0);
        if (shouldRegisterAutoAdvance != mIsAutoAdvanceRegistered) {
            mIsAutoAdvanceRegistered = shouldRegisterAutoAdvance;
            if (mAutoAdvanceRunnable == null) {
                mAutoAdvanceRunnable = this::runAutoAdvance;
            }

            handler.removeCallbacks(mAutoAdvanceRunnable);
            scheduleNextAdvance();
        }
    }

    private void scheduleNextAdvance() {
        if (!mIsAutoAdvanceRegistered) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        long advanceTime = now + (ADVANCE_INTERVAL - (now % ADVANCE_INTERVAL)) +
                ADVANCE_STAGGER * sAutoAdvanceWidgetIds.indexOfKey(getAppWidgetId());
        Handler handler = getHandler();
        if (handler != null) {
            handler.postAtTime(mAutoAdvanceRunnable, advanceTime);
        }
    }

    private void runAutoAdvance() {
        Advanceable target = getAdvanceable();
        if (target != null) {
            target.advance();
        }
        scheduleNextAdvance();
    }

    @NonNull
    @Override
    public PoppableType getPoppableType() {
        return PoppableType.WIDGET;
    }

    @Override
    public CustomEventsTouchHandler getCustomTouchHandler() {
        return mCustomEventsTouchHandler;
    }

    @Override
    protected void dispatchRestoreInstanceState(SparseArray<Parcelable> container) {
        try {
            super.dispatchRestoreInstanceState(container);
        } catch (Exception e) {
            Log.i(TAG, "Exception: " + e);
        }
    }

    /** Sets the factory for creating error views */
    public void setErrorViewFactory(Function<AppWidgetHostView, View> factory) {
        mErrorViewFactory = factory;
    }

    @Override
    protected View getErrorView() {
        return mErrorViewFactory.apply(this);
    }

    public void setShouldDelayChildPressedState(boolean v) {
        mShouldDelayChildPressedState = v;
    }

    @Override
    public boolean shouldDelayChildPressedState() {
        return mShouldDelayChildPressedState;
    }

    /**
     * Fall back to error layout instead of showing widget.
     */
    public void switchToErrorView() {
        // Update the widget with 0 Layout id, to reset the view to error view.
        updateAppWidget(new RemoteViews(getAppWidgetInfo().provider.getPackageName(), 0));
    }

    @UiThread
    private void resetRoundedCorners() {
        setOutlineProvider(VIEW_OUTLINE_PROVIDER);
        mIsCornerRadiusEnforced = false;
    }

    @UiThread
    private void enforceRoundedCorners() {
        if (mEnforcedCornerRadius <= 0) {
            resetRoundedCorners();
            return;
        }
        View background = RoundedCornerEnforcement.findBackground(this);
        if (background == null
                || RoundedCornerEnforcement.hasAppWidgetOptedOut(background)) {
            resetRoundedCorners();
            return;
        }
        RoundedCornerEnforcement.computeRoundedRectangle(this,
                background,
                mEnforcedRectangle);
        setOutlineProvider(mCornerRadiusEnforcementOutline);
        mIsCornerRadiusEnforced = true;
        invalidateOutline();
    }

    /** Returns the corner radius currently enforced, in pixels. */
    public float getEnforcedCornerRadius() {
        return mEnforcedCornerRadius;
    }

    /** Returns true if the corner radius are enforced for this App Widget. */
    public boolean hasEnforcedCornerRadius() {
        return mIsCornerRadiusEnforced;
    }

    @Override
    public int getDescendantFocusability() {
        return mChildrenFocused ? ViewGroup.FOCUS_BEFORE_DESCENDANTS
                : ViewGroup.FOCUS_BLOCK_DESCENDANTS;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (mChildrenFocused && event.getKeyCode() == KeyEvent.KEYCODE_ESCAPE
                && event.getAction() == KeyEvent.ACTION_UP) {
            mChildrenFocused = false;
            requestFocus();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (!mChildrenFocused && keyCode == KeyEvent.KEYCODE_ENTER) {
            event.startTracking();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (event.isTracking()) {
            if (!mChildrenFocused && keyCode == KeyEvent.KEYCODE_ENTER) {
                mChildrenFocused = true;
                ArrayList<View> focusableChildren = getFocusables(FOCUS_FORWARD);
                focusableChildren.remove(this);
                int childrenCount = focusableChildren.size();
                switch (childrenCount) {
                    case 0:
                        mChildrenFocused = false;
                        break;
                    case 1:
                        focusableChildren.get(0).performClick();
                        mChildrenFocused = false;
                        return true;
                    default:
                        focusableChildren.get(0).requestFocus();
                        return true;
                }
            }
        }
        return super.onKeyUp(keyCode, event);
    }

    @Override
    protected void onFocusChanged(boolean gainFocus, int direction, Rect previouslyFocusedRect) {
        if (gainFocus) {
            mChildrenFocused = false;
            dispatchChildFocus(false);
        }
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect);
    }

    @Override
    public void requestChildFocus(View child, View focused) {
        super.requestChildFocus(child, focused);
        dispatchChildFocus(mChildrenFocused && focused != null);
        if (focused != null) {
            focused.setFocusableInTouchMode(false);
        }
    }

    @Override
    public void clearChildFocus(View child) {
        super.clearChildFocus(child);
        dispatchChildFocus(false);
    }

    @Override
    public void setPadding(int left, int top, int right, int bottom) {
        if (!mDisableSetPadding) {
            super.setPadding(left, top, right, bottom);
        }
    }

    @Override
    public boolean dispatchUnhandledMove(View focused, int direction) {
        return mChildrenFocused;
    }

    private void dispatchChildFocus(boolean childIsFocused) {
        // The host view's background changes when selected, to indicate the focus is inside.
        setSelected(childIsFocused);
    }

    private void updateScale() {
        Log.d(TAG, "updateScale - [fitScale,bounceScale]: ["
                + mScaleToFit + "," + mScaleForReorderBounce + "]");
        super.setScaleX(mScaleToFit * mScaleForReorderBounce);
        super.setScaleY(mScaleToFit * mScaleForReorderBounce);
    }

    @Override
    public MultiTranslateDelegate getTranslateDelegate() {
        return mTranslateDelegate;
    }

    @Override
    public void setReorderBounceScale(float scale) {
        mScaleForReorderBounce = scale;
        updateScale();
    }

    @Override
    public float getReorderBounceScale() {
        return mScaleForReorderBounce;
    }

    public void setScaleToFit(float scale) {
        mScaleToFit = scale;
        updateScale();
    }

    public float getScaleToFit() {
        return mScaleToFit;
    }

    @Override
    public int getViewType() {
        return DRAGGABLE_WIDGET;
    }

    @Override
    public void getWorkspaceVisualDragBounds(Rect bounds) {
        int width = (int) (getMeasuredWidth() * mScaleToFit);
        int height = (int) (getMeasuredHeight() * mScaleToFit);
        bounds.set(0, 0, width, height);
    }

    /** Factory to create a new instance of LauncherAppWidgetHostView */
    public static class Factory {

        @Inject
        public Factory() { }

        /** Create a new widget view */
        public LauncherAppWidgetHostView createView(Context context) {
            return new LauncherAppWidgetHostView(context);
        }
    }
}
