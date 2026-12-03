package com.dinnerplan.common.util;

import java.security.SecureRandom;



/**
 * 6 位邀请码：去除 0/O/1/I 等易混字符，使用 32 字符集与安全随机数。
 */
public final class InviteCodeGenerator {

    public static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    public static final int LENGTH = 6;

    private static final SecureRandom RANDOM = new SecureRandom();

    private InviteCodeGenerator() {
    }

    public static String generate() {
        StringBuilder sb = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    /**
     * 归一化：去空格并转大写。
     */
    public static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase();
    }

    public static boolean isValidFormat(String code) {
        if (code == null || code.length() != LENGTH) {
            return false;
        }
        for (int i = 0; i < code.length(); i++) {
            if (ALPHABET.indexOf(code.charAt(i)) < 0) {
                return false;
            }
        }
        return true;
    }
}
