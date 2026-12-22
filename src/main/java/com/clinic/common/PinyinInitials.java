package com.clinic.common;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 轻量中文拼音首字母匹配，不依赖额外词库。
 * 覆盖常用简体汉字的 GB2312 一级字库，并保留英文、数字原字符。
 */
public final class PinyinInitials {

    private static final Charset GB2312 = Charset.forName("GB2312");
    private static final String BOUNDARIES = "啊芭擦搭蛾发噶哈击喀垃妈拿哦啪期然撒塌挖昔压匝";
    private static final char[] INITIALS = "ABCDEFGHJKLMNOPQRSTWXYZ".toCharArray();
    private static final List<byte[]> BOUNDARY_BYTES = boundaryBytes();

    private PinyinInitials() {
    }

    public static String of(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        StringBuilder initials = new StringBuilder();
        value.codePoints().forEach(codePoint -> {
            char raw = Character.toLowerCase((char) codePoint);
            if ((raw >= 'a' && raw <= 'z') || (raw >= '0' && raw <= '9')) {
                initials.append(raw);
            } else if (Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HAN) {
                initials.append(initial((char) codePoint));
            }
        });
        return initials.toString();
    }

    public static boolean matches(String text, String keyword) {
        String query = normalize(keyword);
        if (query.isEmpty()) {
            return true;
        }
        String source = text == null ? "" : text.toLowerCase(Locale.ROOT);
        if (source.contains(query)) {
            return true;
        }
        return of(text).contains(query);
    }

    public static boolean matchesAny(String keyword, String... values) {
        String query = normalize(keyword);
        if (query.isEmpty()) {
            return true;
        }
        for (String value : values) {
            if (matches(value, query)) {
                return true;
            }
        }
        return false;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static char initial(char character) {
        byte[] bytes = String.valueOf(character).getBytes(GB2312);
        if (bytes.length < 2) {
            return Character.toLowerCase(character);
        }
        for (int index = 0; index < BOUNDARY_BYTES.size(); index++) {
            if (compare(bytes, BOUNDARY_BYTES.get(index)) < 0) {
                return index == 0 ? 'a' : Character.toLowerCase(INITIALS[index - 1]);
            }
        }
        return 'z';
    }

    private static List<byte[]> boundaryBytes() {
        List<byte[]> result = new ArrayList<>(BOUNDARIES.length());
        BOUNDARIES.chars().forEach(character ->
                result.add(String.valueOf((char) character).getBytes(GB2312)));
        return List.copyOf(result);
    }

    private static int compare(byte[] left, byte[] right) {
        int length = Math.min(left.length, right.length);
        for (int index = 0; index < length; index++) {
            int leftByte = Byte.toUnsignedInt(left[index]);
            int rightByte = Byte.toUnsignedInt(right[index]);
            if (leftByte != rightByte) {
                return Integer.compare(leftByte, rightByte);
            }
        }
        return Integer.compare(left.length, right.length);
    }
}
