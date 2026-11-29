package com.kemall.common.security.util;

/**
 * 敏感信息脱敏。
 */
public final class DesensitizeUtils {

    public static String mobile(String mobile) {
        if (mobile == null || mobile.length() < 7) {
            return mobile == null ? "" : "****";
        }
        return mobile.substring(0, 3) + "****" + mobile.substring(mobile.length() - 4);
    }

    public static String email(String email) {
        if (email == null || !email.contains("@")) {
            return "***";
        }
        int at = email.indexOf('@');
        String prefix = email.substring(0, at);
        String visible = prefix.length() <= 2 ? prefix : prefix.substring(0, 2);
        return visible + "***" + email.substring(at);
    }

    public static String name(String name) {
        if (name == null || name.isEmpty()) {
            return "";
        }
        if (name.length() == 1) {
            return "*";
        }
        return name.charAt(0) + "*".repeat(name.length() - 1);
    }

    private DesensitizeUtils() {
    }
}
