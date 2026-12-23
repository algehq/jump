package dev.alge.jump;

import android.app.Activity;
import android.app.Dialog;
import android.os.Build;
import android.window.BackEvent;
import android.window.OnBackAnimationCallback;
import android.window.OnBackInvokedDispatcher;

/** Bridges Android 14+ predictive-back gesture progress to the app's swipe-back animation. */
public final class BackSwipe {
    public interface Target {
        boolean canSwipeBack();

        void onSwipeStart();

        void onSwipeProgress(float progress);

        void onSwipeCancel();

        void onSwipeComplete();

        void onBack();
    }

    private BackSwipe() {
    }

    public static Object register(Activity activity, Target target) {
        if (Build.VERSION.SDK_INT >= 34) return Api34.register(activity.getOnBackInvokedDispatcher(), target);
        return null;
    }

    public static Object register(Dialog dialog, Target target) {
        if (Build.VERSION.SDK_INT >= 34) return Api34.register(dialog.getOnBackInvokedDispatcher(), target);
        return null;
    }

    public static void unregister(Activity activity, Object token) {
        if (Build.VERSION.SDK_INT >= 34 && token != null) {
            Api34.unregister(activity.getOnBackInvokedDispatcher(), token);
        }
    }

    public static void unregister(Dialog dialog, Object token) {
        if (Build.VERSION.SDK_INT >= 34 && token != null) {
            Api34.unregister(dialog.getOnBackInvokedDispatcher(), token);
        }
    }

    private static final class Api34 {
        private static final class Token {
            OnBackAnimationCallback callback;
        }

        static Token register(OnBackInvokedDispatcher dispatcher, Target target) {
            Token token = new Token();
            OnBackAnimationCallback callback = new OnBackAnimationCallback() {
                private boolean active;

                @Override
                public void onBackStarted(BackEvent event) {
                    active = target.canSwipeBack();
                    if (active) {
                        target.onSwipeStart();
                        target.onSwipeProgress(clamp(event.getProgress()));
                    }
                }

                @Override
                public void onBackProgressed(BackEvent event) {
                    if (active) target.onSwipeProgress(clamp(event.getProgress()));
                }

                @Override
                public void onBackInvoked() {
                    if (active) {
                        active = false;
                        target.onSwipeComplete();
                    } else {
                        target.onBack();
                    }
                }

                @Override
                public void onBackCancelled() {
                    if (active) {
                        active = false;
                        target.onSwipeCancel();
                    }
                }
            };
            token.callback = callback;
            dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
            return token;
        }

        static void unregister(OnBackInvokedDispatcher dispatcher, Object token) {
            if (token instanceof Token) {
                Token t = (Token) token;
                if (t.callback != null) {
                    dispatcher.unregisterOnBackInvokedCallback(t.callback);
                    t.callback = null;
                }
            }
        }

        private static float clamp(float p) {
            return Math.max(0f, Math.min(1f, p));
        }
    }
}
