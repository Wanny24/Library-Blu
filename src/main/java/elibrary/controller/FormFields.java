package elibrary.controller;

import elibrary.model.Library;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

final class FormFields {
    private static final int MAX_FORM_BYTES = 16 * 1024;
    private static final Set<String> UNTRIMMED = Set.of("password", "current", "confirmation");

    private FormFields() {}

    static Map<String, String> read(HttpServletRequest request) throws IOException {
        String type = request.getContentType();
        if (type == null || !type.split(";", 2)[0].strip().equalsIgnoreCase("application/x-www-form-urlencoded")) {
            throw new IllegalArgumentException("Invalid form content type");
        }
        byte[] body = request.getInputStream().readNBytes(MAX_FORM_BYTES + 1);
        if (body.length > MAX_FORM_BYTES) {
            throw new IllegalArgumentException("Form exceeds the body size limit");
        }

        Map<String, String> fields = new HashMap<>();
        for (String pair : new String(body, StandardCharsets.UTF_8).split("&")) {
            String[] parts = pair.split("=", 2);
            if (parts.length == 2) {
                String field = URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
                String value = URLDecoder.decode(parts[1], StandardCharsets.UTF_8);
                fields.putIfAbsent(field, UNTRIMMED.contains(field) ? value : value.strip());
            }
        }
        return fields;
    }

    static String confirmedPassword(Map<String, String> form) {
        String password = form.getOrDefault("password", "");
        if (!password.equals(form.getOrDefault("confirmation", ""))) {
            throw new Library.Rule("Konfirmasi kata sandi belum cocok.");
        }
        return password;
    }
}
