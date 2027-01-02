package com.metahumanz.pacilread.ui

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import android.window.BackEvent
import android.window.OnBackAnimationCallback
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher

object PredictiveDialogDismissController {
    private const val MIN_SCALE = PredictiveBackScaleController.READER_MIN_SCALE
    private const val MIN_ALPHA = 0.96f

    class Registration internal constructor(
        private val dispatcher: OnBackInvokedDispatcher?,
        private val callback: OnBackInvokedCallback?,
    ) {
        private var unregistered = false

        fun unregister() {
            if (unregistered || dispatcher == null || callback == null) return
            unregistered = true
            unregisterPredictiveDismiss(dispatcher, callback)
        }
    }

    @SuppressLint("NewApi")
    @JvmStatic
    fun install(
        dialog: AlertDialog?,
        window: Window?,
        enabled: Boolean,
        dismissSource: LaunchSourceTransition.Source?,
        cancelOnBack: Boolean = false,
        bottomSheet: Boolean = false,
        onGestureCancelled: (() -> Unit)? = null,
    ): Registration {
        if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || dialog == null || window == null) {
            return Registration(null, null)
        }
        val target = window.decorView
        val fullscreen = !bottomSheet &&
            window.attributes.width == ViewGroup.LayoutParams.MATCH_PARENT &&
            window.attributes.height == ViewGroup.LayoutParams.MATCH_PARENT
        ScreenCornerClipper.apply(target)
        // A fullscreen dialog only needs rounded corners while it pulls away.
        if (fullscreen) ScreenCornerClipper.setClipEnabled(target, false)
        target.post {
            target.pivotX = target.width / 2f
            target.pivotY = target.height / 2f
        }
        return register(
            dispatcher = dialog.onBackInvokedDispatcher,
            window = window,
            target = target,
            fullscreen = fullscreen,
            bottomSheet = bottomSheet,
            dismissSource = if (bottomSheet) null else dismissSource,
            onGestureCancelled = onGestureCancelled,
        ) {
            if (dialog.isShowing) {
                window.setWindowAnimations(0)
                if (cancelOnBack) dialog.cancel() else dialog.dismiss()
            }
        }
    }

    @androidx.annotation.RequiresApi(34)
    private fun register(
        dispatcher: OnBackInvokedDispatcher,
        window: Window,
        target: View,
        fullscreen: Boolean,
        bottomSheet: Boolean,
        dismissSource: LaunchSourceTransition.Source?,
        onGestureCancelled: (() -> Unit)?,
        dismiss: () -> Unit,
    ): Registration {
        val density = target.resources.displayMetrics.density
        val callback = object : OnBackAnimationCallback {
            private var dismissing = false

            override fun onBackStarted(backEvent: BackEvent) {
                if (dismissing) return
                target.animate().cancel()
                if (fullscreen) ScreenCornerClipper.setClipEnabled(target, true)
                applyBackProgress(target, backEvent.progress, bottomSheet, density)
            }

            override fun onBackProgressed(backEvent: BackEvent) {
                if (dismissing) return
                applyBackProgress(target, backEvent.progress, bottomSheet, density)
            }

            override fun onBackCancelled() {
                if (dismissing) return
                onGestureCancelled?.invoke()
                target.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .alpha(1f)
                    .setDuration(180L)
                    .setInterpolator(DecelerateInterpolator())
                    .withEndAction { if (fullscreen) ScreenCornerClipper.setClipEnabled(target, false) }
                    .start()
            }

            override fun onBackInvoked() {
                if (dismissing) return
                dismissing = true
                target.animate().cancel()
                if (bottomSheet) {
                    val drop = Math.max(target.height * 0.55f, 180f * density)
                    target.animate()
                        .translationY(drop)
                        .alpha(0f)
                        .setDuration(240L)
                        .setInterpolator(PathInterpolator(0.32f, 0.72f, 0f, 1f))
                        .withEndAction {
                            window.setWindowAnimations(0)
                            dismiss()
                        }
                        .start()
                    return
                }
                if (fullscreen) ScreenCornerClipper.setClipEnabled(target, true)
                if (LaunchSourceTransition.animateExitToSource(
                        target,
                        dismissSource,
                        230L,
                        Runnable {
                            window.setWindowAnimations(0)
                            dismiss()
                        },
                    )
                ) return
                target.animate()
                    .scaleX(MIN_SCALE)
                    .scaleY(MIN_SCALE)
                    .alpha(0f)
                    .setDuration(130L)
                    .setInterpolator(AccelerateInterpolator())
                    .withEndAction {
                        window.setWindowAnimations(0)
                        dismiss()
                    }
                    .start()
            }
        }
        dispatcher.registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_DEFAULT,
            callback,
        )
        return Registration(dispatcher, callback)
    }

    @SuppressLint("NewApi")
    private fun unregisterPredictiveDismiss(dispatcher: OnBackInvokedDispatcher, callback: OnBackInvokedCallback) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        try {
            dispatcher.unregisterOnBackInvokedCallback(callback)
        } catch (_: IllegalArgumentException) {
        }
    }

    private fun applyBackProgress(target: View, progress: Float, bottomSheet: Boolean, density: Float) {
        val safeProgress = Math.max(0f, Math.min(1f, progress))
        val eased = 1f - (1f - safeProgress) * (1f - safeProgress)
        if (bottomSheet) {
            val maxShift = Math.max(target.height * 0.28f, 96f * density)
            target.scaleX = 1f
            target.scaleY = 1f
            target.translationY = maxShift * eased
            target.alpha = 1f - 0.14f * eased
            return
        }
        val scale = 1f + (MIN_SCALE - 1f) * eased
        target.scaleX = scale
        target.scaleY = scale
        target.alpha = 1f + (MIN_ALPHA - 1f) * eased
    }
}
