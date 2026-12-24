package org.schabi.newpipe.player.gesture;

import android.content.Context;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.coordinatorlayout.widget.CoordinatorLayout;

import com.google.android.material.bottomsheet.BottomSheetBehavior;

import org.schabi.newpipe.R;

import java.util.List;
import java.util.function.BooleanSupplier;

public class CustomBottomSheetBehavior extends BottomSheetBehavior<FrameLayout> {

    public CustomBottomSheetBehavior(@NonNull final Context context,
                                     @Nullable final AttributeSet attrs) {
        super(context, attrs);
    }

    // KMS : la page réduite est une petite fenêtre flottante, qui a ses propres gestes
    private boolean kmsFloating = false;

    public void setKmsFloating(final boolean floating) {
        kmsFloating = floating;
    }

    // KMS : hors plein écran, on peut réduire la vidéo en partant de n'importe où sur l'image, donc
    // aussi du bouton lecture au milieu (un simple toucher reste un toucher)
    private BooleanSupplier kmsFullscreen = () -> false;
    private final List<Integer> kmsPlayButtons = List.of(
            R.id.playPauseButton, R.id.playPreviousButton, R.id.playNextButton);

    public void setKmsFullscreen(final BooleanSupplier isFullscreen) {
        kmsFullscreen = isFullscreen;
    }

    private boolean isKmsFloatingWindow() {
        return kmsFloating && getState() == BottomSheetBehavior.STATE_COLLAPSED;
    }

    @Override
    public boolean onTouchEvent(@NonNull final CoordinatorLayout parent,
                                @NonNull final FrameLayout child,
                                @NonNull final MotionEvent event) {
        return !isKmsFloatingWindow() && super.onTouchEvent(parent, child, event);
    }

    Rect globalRect = new Rect();
    private boolean skippingInterception = false;
    private final List<Integer> skipInterceptionOfElements = List.of(
            R.id.detail_content_root_layout, R.id.relatedItemsLayout,
            R.id.itemsListPanel, R.id.view_pager, R.id.tab_layout, R.id.bottomControls,
            R.id.playPauseButton, R.id.playPreviousButton, R.id.playNextButton);

    @Override
    public boolean onInterceptTouchEvent(@NonNull final CoordinatorLayout parent,
                                         @NonNull final FrameLayout child,
                                         @NonNull final MotionEvent event) {
        if (isKmsFloatingWindow()) {
            skippingInterception = false;
            return false;
        }

        // Drop following when action ends
        if (event.getAction() == MotionEvent.ACTION_CANCEL
                || event.getAction() == MotionEvent.ACTION_UP) {
            skippingInterception = false;
        }

        // Found that user still swiping, continue following
        if (skippingInterception || getState() == BottomSheetBehavior.STATE_SETTLING) {
            return false;
        }

        // The interception listens for the child view with the id "fragment_player_holder",
        // so the following two-finger gesture will be triggered only for the player view on
        // portrait and for the top controls (visible) on landscape.
        setSkipCollapsed(event.getPointerCount() == 2);
        if (event.getPointerCount() == 2) {
            return super.onInterceptTouchEvent(parent, child, event);
        }

        // Don't need to do anything if bottomSheet isn't expanded
        if (getState() == BottomSheetBehavior.STATE_EXPANDED
                && event.getAction() == MotionEvent.ACTION_DOWN) {
            // Without overriding scrolling will not work when user touches these elements
            for (final int element : skipInterceptionOfElements) {
                if (kmsPlayButtons.contains(element) && !kmsFullscreen.getAsBoolean()) {
                    continue;
                }
                final View view = child.findViewById(element);
                if (view != null) {
                    final boolean visible = view.getGlobalVisibleRect(globalRect);
                    if (visible
                            && globalRect.contains((int) event.getRawX(), (int) event.getRawY())) {
                        // Makes bottom part of the player draggable in portrait when
                        // playbackControlRoot is hidden
                        if (element == R.id.bottomControls
                                && child.findViewById(R.id.playbackControlRoot)
                                .getVisibility() != View.VISIBLE) {
                            return super.onInterceptTouchEvent(parent, child, event);
                        }
                        skippingInterception = true;
                        return false;
                    }
                }
            }
        }

        return super.onInterceptTouchEvent(parent, child, event);
    }

}
