package com.studywork.ai;

import java.util.Locale;

/** Shared validation for provider API keys supplied through local configuration. */
public final class AiKeyValidator {

    private AiKeyValidator() {
    }

    public static boolean isConfigured(String key) {
        if (key == null || key.isBlank() || key.length() <= 8) {
            return false;
        }
        String normalized = key.toLowerCase(Locale.ROOT);
        return !normalized.contains("your_") && !normalized.equals("placeholder");
    }
}
