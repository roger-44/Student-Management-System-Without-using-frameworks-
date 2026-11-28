package com.student.util;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public final class HttpUtil {

    private HttpUtil() {}

    public static String readBody(HttpServletRequest request) throws IOException {
        request.setCharacterEncoding(StandardCharsets.UTF_8.name());
        StringBuilder body = new StringBuilder();
        try (BufferedReader reader = request.getReader()) {
            String line;
            while ((line = reader.readLine()) != null) {
                body.append(line);
            }
        }
        return body.toString().trim();
    }

    public static Map<String, Object> readJsonBody(HttpServletRequest request) throws IOException {
        return JsonUtil.parseObject(readBody(request));
    }

    public static void writeJson(HttpServletResponse response, int status, Object payload)
            throws IOException {
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setStatus(status);
        PrintWriter out = response.getWriter();
        out.print(payload instanceof String s ? s : JsonUtil.toJson(payload));
        out.flush();
    }

    public static void writeError(HttpServletResponse response, int status, String message)
            throws IOException {
        writeJson(response, status, Map.of("error", message));
    }
}
