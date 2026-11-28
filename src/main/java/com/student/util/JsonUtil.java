package com.student.util;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public final class JsonUtil {

    private JsonUtil() {}

    public static void prepareJsonResponse(HttpServletResponse response) {
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    }

    public static void writeError(HttpServletResponse response, int status, String message)
            throws IOException {
        writeJson(response, status, "{\"error\":\"" + escapeJson(message) + "\"}");
    }

    public static void writeJson(HttpServletResponse response, int status, String body)
            throws IOException {
        response.setStatus(status);
        PrintWriter out = response.getWriter();
        out.print(body);
        out.flush();
    }

    public static Map<String, String> extractParams(HttpServletRequest request) throws IOException {
        Map<String, String> params = new HashMap<>();

        request.getParameterMap().forEach((k, v) -> {
            if (v != null && v.length > 0) {
                params.put(k, v[0]);
            }
        });
        if (!params.isEmpty()) {
            return params;
        }

        String body = readBody(request);
        if (body.isBlank()) {
            return params;
        }

        String contentType = request.getContentType();
        if (contentType != null && contentType.toLowerCase().contains("application/json")) {
            parseFlatJsonObject(body, params);
        } else {
            parseUrlEncoded(body, params);
        }
        return params;
    }

    public static void parseFlatJsonObject(String json, Map<String, String> out) {
        String trimmed = json.trim();
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
            throw new IllegalArgumentException("Invalid JSON request body.");
        }
        int i = 1;
        int len = trimmed.length() - 1;
        while (i < len) {
            while (i < len && (Character.isWhitespace(trimmed.charAt(i)) || trimmed.charAt(i) == ',')) {
                i++;
            }
            if (i >= len) break;
            if (trimmed.charAt(i) != '"') {
                throw new IllegalArgumentException("Invalid JSON key.");
            }
            int[] keyEnd = new int[1];
            String key = readJsonString(trimmed, i, keyEnd);
            i = keyEnd[0];

            while (i < len && Character.isWhitespace(trimmed.charAt(i))) i++;
            if (i >= len || trimmed.charAt(i) != ':') {
                throw new IllegalArgumentException("Invalid JSON syntax.");
            }
            i++;
            while (i < len && Character.isWhitespace(trimmed.charAt(i))) i++;
            if (i >= len) {
                throw new IllegalArgumentException("Missing JSON value.");
            }

            if (trimmed.charAt(i) == '"') {
                int[] valEnd = new int[1];
                String value = readJsonString(trimmed, i, valEnd);
                out.put(key, value);
                i = valEnd[0];
            } else {
                int start = i;
                while (i < len && trimmed.charAt(i) != ',' && !Character.isWhitespace(trimmed.charAt(i))) {
                    i++;
                }
                String literal = trimmed.substring(start, i);
                if (!"null".equals(literal)) {
                    out.put(key, literal);
                }
            }
        }
    }

    public static String escapeJson(String value) {
        if (value == null) return "";
        StringBuilder escaped = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"':  escaped.append("\\\""); break;
                case '\\': escaped.append("\\\\"); break;
                case '\b': escaped.append("\\b");  break;
                case '\f': escaped.append("\\f");  break;
                case '\n': escaped.append("\\n");  break;
                case '\r': escaped.append("\\r");  break;
                case '\t': escaped.append("\\t");  break;
                default:
                    if (c < 0x20) {
                        escaped.append(String.format("\\u%04x", (int) c));
                    } else {
                        escaped.append(c);
                    }
            }
        }
        return escaped.toString();
    }

    private static String readBody(HttpServletRequest request) throws IOException {
        StringBuilder body = new StringBuilder();
        try (BufferedReader reader = request.getReader()) {
            String line;
            while ((line = reader.readLine()) != null) {
                body.append(line);
            }
        }
        return body.toString().trim();
    }

    private static void parseUrlEncoded(String body, Map<String, String> out) {
        for (String pair : body.split("&")) {
            if (pair.isEmpty()) continue;
            String[] kv = pair.split("=", 2);
            String key = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
            String value = kv.length == 2 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "";
            out.put(key, value);
        }
    }

    private static String readJsonString(String src, int startQuote, int[] nextIndex) {
        StringBuilder sb = new StringBuilder();
        int i = startQuote + 1;
        while (i < src.length()) {
            char c = src.charAt(i++);
            if (c == '"') {
                nextIndex[0] = i;
                return sb.toString();
            }
            if (c == '\\' && i < src.length()) {
                char esc = src.charAt(i++);
                switch (esc) {
                    case '"':  sb.append('"');  break;
                    case '\\': sb.append('\\'); break;
                    case '/':  sb.append('/');  break;
                    case 'b':  sb.append('\b'); break;
                    case 'f':  sb.append('\f'); break;
                    case 'n':  sb.append('\n'); break;
                    case 'r':  sb.append('\r'); break;
                    case 't':  sb.append('\t'); break;
                    case 'u':
                        if (i + 4 <= src.length()) {
                            sb.append((char) Integer.parseInt(src.substring(i, i + 4), 16));
                            i += 4;
                        }
                        break;
                    default:
                        sb.append(esc);
                }
            } else {
                sb.append(c);
            }
        }
        throw new IllegalArgumentException("Unterminated JSON string.");
    }
}
