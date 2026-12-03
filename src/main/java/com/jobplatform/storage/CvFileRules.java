package com.jobplatform.storage;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Pure rules for private CV files: allowed types, signature check, safe keys and names. No Spring dependencies. */
public final class CvFileRules {

    /** "cv/<uuid-or-legacy-name>[.ext]" - no separators, dots or traversal possible beyond the single extension. */
    public static final Pattern KEY = Pattern.compile("^cv/[A-Za-z0-9-]{1,64}(\\.[A-Za-z0-9]{1,8})?$");

    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "pdf", "application/pdf",
            "doc", "application/msword",
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document");

    private CvFileRules() {
    }

    public static String extensionOf(String filename) {
        if (filename == null) return "";
        int dot = filename.lastIndexOf('.');
        return dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public static boolean isAllowedExtension(String ext) {
        return CONTENT_TYPES.containsKey(ext);
    }

    /** True when the first bytes match the claimed type (PDF "%PDF", DOCX zip "PK", DOC OLE header). */
    public static boolean signatureMatches(String ext, byte[] head) {
        if (head == null || head.length < 4) return false;
        return switch (ext) {
            case "pdf" -> head[0] == '%' && head[1] == 'P' && head[2] == 'D' && head[3] == 'F';
            case "docx" -> head[0] == 'P' && head[1] == 'K';
            case "doc" -> (head[0] & 0xFF) == 0xD0 && (head[1] & 0xFF) == 0xCF
                    && (head[2] & 0xFF) == 0x11 && (head[3] & 0xFF) == 0xE0;
            default -> false;
        };
    }

    public static boolean isValidKey(String key) {
        return key != null && KEY.matcher(key).matches();
    }

    /** Content type from the stored extension only; never from client input. Unknown types download as octet-stream. */
    public static String contentTypeForKey(String key) {
        return CONTENT_TYPES.getOrDefault(extensionOf(key), "application/octet-stream");
    }

    /** Display name only (never used as a path): strips directories and unusual characters, caps the length. */
    public static String sanitizeDisplayName(String original) {
        String name = original == null ? "" : original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        name = name.replaceAll("[^A-Za-z0-9 ._()-]", "_").trim();
        if (name.isEmpty()) name = "cv";
        return name.length() > 100 ? name.substring(name.length() - 100) : name;
    }
}
