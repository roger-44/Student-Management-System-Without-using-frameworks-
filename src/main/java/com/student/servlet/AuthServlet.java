package com.student.servlet;

import com.student.dao.UserDAO;
import com.student.model.User;
import com.student.util.JsonUtil;
import com.student.util.JwtUtil;
import com.student.util.PasswordUtil;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.Map;
import java.util.regex.Pattern;

@WebServlet("/auth/*")
public class AuthServlet extends HttpServlet {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-zA-Z0-9._-]{3,50}$");
    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final int MAX_PASSWORD_LENGTH = 100;
    private final UserDAO userDAO = new UserDAO();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        JsonUtil.prepareJsonResponse(response);
        String path = request.getPathInfo();

        if (!"/me".equals(path)) {
            JsonUtil.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found.");
            return;
        }

        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            JsonUtil.writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "Missing authorization token.");
            return;
        }

        try {
            JwtUtil.Claims claims = JwtUtil.verifyToken(header.substring(7).trim());
            JsonUtil.writeJson(response, HttpServletResponse.SC_OK,
                    "{\"user\":" + userJson(claims.getUserId(), claims.getUsername(), claims.getRole()) + "}");
        } catch (IllegalArgumentException e) {
            JsonUtil.writeError(response, HttpServletResponse.SC_UNAUTHORIZED, e.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding(StandardCharsets.UTF_8.name());
        JsonUtil.prepareJsonResponse(response);
        String path = request.getPathInfo();

        if ("/register".equals(path)) {
            handleRegister(request, response);
        } else if ("/login".equals(path)) {
            handleLogin(request, response);
        } else {
            JsonUtil.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found.");
        }
    }

    private void handleRegister(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        try {
            Map<String, String> params = JsonUtil.extractParams(request);
            String username = normalizeUsername(params.get("username"));
            String password = validatePassword(params.get("password"));

            if (userDAO.findByUsername(username) != null) {
                JsonUtil.writeError(response, HttpServletResponse.SC_CONFLICT, "Username already exists.");
                return;
            }

            User user = new User();
            user.setUsername(username);
            user.setPasswordHash(PasswordUtil.hash(password));
            user.setRole("USER");

            User created = userDAO.createUser(user);
            String token = JwtUtil.generateToken(created.getId(), created.getUsername(), created.getRole());

            JsonUtil.writeJson(response, HttpServletResponse.SC_CREATED,
                    authResponseJson(token, created.getId(), created.getUsername(), created.getRole()));
        } catch (IllegalArgumentException e) {
            JsonUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (SQLIntegrityConstraintViolationException e) {
            JsonUtil.writeError(response, HttpServletResponse.SC_CONFLICT, "Username already exists.");
        } catch (SQLException e) {
            log("Database error during registration", e);
            JsonUtil.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Unable to register user.");
        }
    }

    private void handleLogin(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        try {
            Map<String, String> params = JsonUtil.extractParams(request);
            String rawUser = params.get("username");
            String password = params.get("password");

            if (rawUser == null || rawUser.isBlank() || password == null || password.isEmpty()) {
                JsonUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST,
                        "Username and password are required.");
                return;
            }

            User user = userDAO.findByUsername(rawUser.trim());
            if (user == null || !PasswordUtil.verify(password, user.getPasswordHash())) {
                JsonUtil.writeError(response, HttpServletResponse.SC_UNAUTHORIZED,
                        "Invalid username or password.");
                return;
            }

            String token = JwtUtil.generateToken(user.getId(), user.getUsername(), user.getRole());
            JsonUtil.writeJson(response, HttpServletResponse.SC_OK,
                    authResponseJson(token, user.getId(), user.getUsername(), user.getRole()));
        } catch (IllegalArgumentException e) {
            JsonUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (SQLException e) {
            log("Database error during login", e);
            JsonUtil.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Unable to complete login.");
        }
    }

    private static String normalizeUsername(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Username is required.");
        }
        String trimmed = raw.trim();
        if (!USERNAME_PATTERN.matcher(trimmed).matches()) {
            throw new IllegalArgumentException(
                    "Username must be 3-50 characters (letters, digits, ., _, -).");
        }
        return trimmed;
    }

    private static String validatePassword(String raw) {
        if (raw == null || raw.length() < MIN_PASSWORD_LENGTH || raw.length() > MAX_PASSWORD_LENGTH) {
            throw new IllegalArgumentException(
                    "Password must be between " + MIN_PASSWORD_LENGTH + " and " + MAX_PASSWORD_LENGTH + " characters.");
        }
        return raw;
    }

    private static String authResponseJson(String token, int id, String username, String role) {
        return "{\"token\":\"" + JsonUtil.escapeJson(token) + "\","
                + "\"user\":" + userJson(id, username, role) + "}";
    }

    private static String userJson(int id, String username, String role) {
        return "{\"id\":" + id + ","
                + "\"username\":\"" + JsonUtil.escapeJson(username) + "\","
                + "\"role\":\"" + JsonUtil.escapeJson(role) + "\"}";
    }
}
