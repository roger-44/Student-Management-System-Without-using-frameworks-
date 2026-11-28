package com.student.servlet;

import com.student.dao.UserDAO;
import com.student.filter.AuthFilter;
import com.student.model.User;
import com.student.util.GoogleAuthVerifier;
import com.student.util.HttpUtil;
import com.student.util.JsonUtil;
import com.student.util.JwtUtil;
import com.student.util.PasswordUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

@WebServlet("/auth/*")
public class AuthServlet extends HttpServlet {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final int MAX_NAME_LENGTH = 100;

    private final UserDAO userDAO = new UserDAO();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String path = request.getPathInfo();
        if ("/config".equals(path)) {
            HttpUtil.writeJson(response, HttpServletResponse.SC_OK,
                    Map.of("googleClientId", GoogleAuthVerifier.getClientId()));
            return;
        }

        if ("/me".equals(path)) {
            Object userIdAttr = request.getAttribute(AuthFilter.ATTR_USER_ID);
            if (!(userIdAttr instanceof Integer userId)) {
                HttpUtil.writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "Authentication required.");
                return;
            }
            try {
                User user = userDAO.findById(userId);
                if (user == null) {
                    HttpUtil.writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "User no longer exists.");
                    return;
                }
                HttpUtil.writeJson(response, HttpServletResponse.SC_OK, Map.of("user", toUserMap(user)));
            } catch (SQLException e) {
                log("Database error in /auth/me", e);
                HttpUtil.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Unable to fetch user.");
            }
            return;
        }

        HttpUtil.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Unknown auth endpoint.");
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String path = request.getPathInfo();
        if (path == null) {
            HttpUtil.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Unknown auth endpoint.");
            return;
        }

        switch (path) {
            case "/register" -> handleRegister(request, response);
            case "/login" -> handleLogin(request, response);
            case "/google" -> handleGoogleLogin(request, response);
            default -> HttpUtil.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Unknown auth endpoint.");
        }
    }

    private void handleRegister(HttpServletRequest request, HttpServletResponse response) throws IOException {
        try {
            Map<String, Object> body = HttpUtil.readJsonBody(request);
            String name = trimOrNull(JsonUtil.getString(body, "name"));
            String email = trimOrNull(JsonUtil.getString(body, "email"));
            String password = JsonUtil.getString(body, "password");

            if (name == null || email == null || password == null) {
                HttpUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST,
                        "Name, email, and password are required.");
                return;
            }
            if (name.length() > MAX_NAME_LENGTH) {
                HttpUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST,
                        "Name must be 100 characters or fewer.");
                return;
            }
            if (!EMAIL_PATTERN.matcher(email).matches()) {
                HttpUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST, "Please enter a valid email.");
                return;
            }
            if (password.length() < MIN_PASSWORD_LENGTH) {
                HttpUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST,
                        "Password must be at least 6 characters.");
                return;
            }

            if (userDAO.findByEmail(email) != null) {
                HttpUtil.writeError(response, HttpServletResponse.SC_CONFLICT,
                        "An account with this email already exists.");
                return;
            }

            String hash = PasswordUtil.hash(password);
            User created = userDAO.createLocalUser(name, email, hash);
            writeAuthSuccess(response, HttpServletResponse.SC_CREATED, created);
        } catch (IllegalArgumentException e) {
            HttpUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (SQLException e) {
            log("Database error during registration", e);
            HttpUtil.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Unable to create account.");
        }
    }

    private void handleLogin(HttpServletRequest request, HttpServletResponse response) throws IOException {
        try {
            Map<String, Object> body = HttpUtil.readJsonBody(request);
            String email = trimOrNull(JsonUtil.getString(body, "email"));
            String password = JsonUtil.getString(body, "password");

            if (email == null || password == null || password.isEmpty()) {
                HttpUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST,
                        "Email and password are required.");
                return;
            }

            User user = userDAO.findByEmail(email);
            if (user == null) {
                HttpUtil.writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "Invalid email or password.");
                return;
            }
            if (user.getPasswordHash() == null || user.getPasswordHash().isBlank()) {
                HttpUtil.writeError(response, HttpServletResponse.SC_UNAUTHORIZED,
                        "This account uses Google Sign-In. Please continue with Google.");
                return;
            }
            if (!PasswordUtil.verify(password, user.getPasswordHash())) {
                HttpUtil.writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "Invalid email or password.");
                return;
            }

            writeAuthSuccess(response, HttpServletResponse.SC_OK, user);
        } catch (IllegalArgumentException e) {
            HttpUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (SQLException e) {
            log("Database error during login", e);
            HttpUtil.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Unable to sign in.");
        }
    }

    private void handleGoogleLogin(HttpServletRequest request, HttpServletResponse response) throws IOException {
        try {
            Map<String, Object> body = HttpUtil.readJsonBody(request);
            String credential = JsonUtil.getString(body, "credential");

            GoogleAuthVerifier.GoogleUser googleUser = GoogleAuthVerifier.verify(credential);
            String safeName = googleUser.name().length() > MAX_NAME_LENGTH
                    ? googleUser.name().substring(0, MAX_NAME_LENGTH)
                    : googleUser.name();

            User user = userDAO.upsertGoogleUser(googleUser.sub(), googleUser.email(), safeName);
            writeAuthSuccess(response, HttpServletResponse.SC_OK, user);
        } catch (IllegalStateException e) {
            log("Google OAuth configuration or verification error", e);
            HttpUtil.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        } catch (IllegalArgumentException e) {
            HttpUtil.writeError(response, HttpServletResponse.SC_UNAUTHORIZED, e.getMessage());
        } catch (SQLException e) {
            log("Database error during Google login", e);
            HttpUtil.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Unable to complete Google sign-in.");
        }
    }

    private static void writeAuthSuccess(HttpServletResponse response, int status, User user) throws IOException {
        String token = JwtUtil.generateToken(user);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("token", token);
        payload.put("user", toUserMap(user));
        HttpUtil.writeJson(response, status, payload);
    }

    private static Map<String, Object> toUserMap(User user) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", user.getId());
        map.put("name", user.getName());
        map.put("email", user.getEmail());
        map.put("authProvider", user.getAuthProvider());
        return map;
    }

    private static String trimOrNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
