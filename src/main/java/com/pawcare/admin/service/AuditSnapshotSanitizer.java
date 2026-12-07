package com.pawcare.admin.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Sanitizes and serializes before/after audit snapshots so passwords, password hashes,
 * tokens, secrets, and auth credentials can NEVER be persisted in admin_audit_logs.
 */
public final class AuditSnapshotSanitizer {

    private static final int MAX_SNAPSHOT_LENGTH = 16_000;

    private static final Set<String> FORBIDDEN_KEY_SUBSTRINGS = Set.of(
            "password",
            "passwd",
            "pwd",
            "secret",
            "token",
            "jwt",
            "apikey",
            "api_key",
            "credential",
            "authorization",
            "cookie",
            "sessionid",
            "session_id",
            "privatekey",
            "private_key",
            "accesskey",
            "access_key",
            "hash"
    );

    private static final Pattern SENSITIVE_VALUE_PATTERN = Pattern.compile(
            "(?i)(password\\w*\\s*[:=]\\s*[^\\s,;]+|passwd\\s*[:=]\\s*[^\\s,;]+|secret\\w*\\s*[:=]\\s*[^\\s,;]+|token\\w*\\s*[:=]\\s*[^\\s,;]+|jwt\\s*[:=]\\s*[^\\s,;]+|bearer\\s+[\\w.-]+|jsessionid\\s*=\\s*[^\\s;]+|api[_-]?key\\s*[:=]\\s*[^\\s,;]+|jdbc:[^\\s]+|\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53})"
    );

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .enable(SerializationFeature.INDENT_OUTPUT);

    private AuditSnapshotSanitizer() {
    }

    public static String toSafeJson(Object snapshot) {
        if (snapshot == null) {
            return null;
        }
        Object sanitized = sanitizeObject(snapshot);
        if (sanitized == null) {
            return null;
        }
        if (sanitized instanceof Map<?, ?> map && map.isEmpty()) {
            return null;
        }
        try {
            String json = MAPPER.writeValueAsString(sanitized);
            if (json.length() > MAX_SNAPSHOT_LENGTH) {
                return json.substring(0, MAX_SNAPSHOT_LENGTH - 3) + "...";
            }
            return json;
        } catch (JsonProcessingException ex) {
            String fallback = sanitizeString(String.valueOf(sanitized));
            if (fallback != null && fallback.length() > MAX_SNAPSHOT_LENGTH) {
                return fallback.substring(0, MAX_SNAPSHOT_LENGTH - 3) + "...";
            }
            return fallback;
        }
    }

    public static String sanitizeString(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return SENSITIVE_VALUE_PATTERN.matcher(raw.trim()).replaceAll("[REDACTED]");
    }

    public static boolean isSensitiveKey(String key) {
        if (key == null || key.isBlank()) {
            return false;
        }
        String normalized = key.trim().toLowerCase(Locale.ROOT).replace("-", "_");
        for (String forbidden : FORBIDDEN_KEY_SUBSTRINGS) {
            if (normalized.contains(forbidden)) {
                return true;
            }
        }
        return false;
    }

    private static Object sanitizeObject(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> clean = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() == null) {
                    continue;
                }
                String key = String.valueOf(entry.getKey());
                if (isSensitiveKey(key)) {
                    // Never store sensitive fields or their values
                    continue;
                }
                clean.put(key, sanitizeObject(entry.getValue()));
            }
            return clean;
        }
        if (value instanceof Iterable<?> iterable) {
            List<Object> cleanList = new ArrayList<>();
            for (Object item : iterable) {
                cleanList.add(sanitizeObject(item));
            }
            return cleanList;
        }
        if (value instanceof CharSequence seq) {
            return sanitizeString(seq.toString());
        }
        if (value instanceof Number || value instanceof Boolean || value instanceof Enum<?>) {
            return value;
        }
        return sanitizeString(String.valueOf(value));
    }
}
