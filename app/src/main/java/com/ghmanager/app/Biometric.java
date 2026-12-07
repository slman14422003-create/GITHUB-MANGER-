package com.ghmanager.app;

import android.content.Context;

import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

final class Biometric {
    private Biometric() {
    }

    static final int AUTH = BiometricManager.Authenticators.BIOMETRIC_WEAK | BiometricManager.Authenticators.DEVICE_CREDENTIAL;

    interface Result {
        void ok();

        void cancelled();

        void unavailable();
    }

    static boolean available(Context c) {
        try {
            return BiometricManager.from(c).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS;
        } catch (Exception e) {
            return false;
        }
    }

    static void prompt(FragmentActivity a, CharSequence title, CharSequence subtitle, final Result r) {
        BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(AUTH)
                .setConfirmationRequired(false)
                .build();
        BiometricPrompt p = new BiometricPrompt(a, ContextCompat.getMainExecutor(a), new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                r.ok();
            }

            @Override
            public void onAuthenticationError(int code, CharSequence msg) {
                if (code == BiometricPrompt.ERROR_HW_NOT_PRESENT || code == BiometricPrompt.ERROR_HW_UNAVAILABLE
                        || code == BiometricPrompt.ERROR_NO_BIOMETRICS || code == BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL
                        || code == BiometricPrompt.ERROR_SECURITY_UPDATE_REQUIRED || code == BiometricPrompt.ERROR_UNABLE_TO_PROCESS) {
                    r.unavailable();
                } else {
                    r.cancelled();
                }
            }
        });
        try {
            p.authenticate(info);
        } catch (Exception e) {
            r.unavailable();
        }
    }
}
