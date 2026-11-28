package com.student.dao;

import com.student.model.User;
import com.student.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public class UserDAO {

    private static volatile boolean tableInitialized = false;

    private static final String CREATE_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS users ("
            + "id INT AUTO_INCREMENT PRIMARY KEY, "
            + "name VARCHAR(100) NOT NULL, "
            + "email VARCHAR(191) NOT NULL UNIQUE, "
            + "password_hash VARCHAR(255) NULL, "
            + "auth_provider VARCHAR(20) NOT NULL DEFAULT 'local', "
            + "google_id VARCHAR(255) NULL UNIQUE, "
            + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP"
            + ")";

    public static void ensureTableExists() throws SQLException {
        if (tableInitialized) {
            return;
        }
        synchronized (UserDAO.class) {
            if (tableInitialized) {
                return;
            }
            try (Connection conn = DBConnection.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute(CREATE_TABLE_SQL);
                tableInitialized = true;
            }
        }
    }

    public User findByEmail(String email) throws SQLException {
        ensureTableExists();
        String sql = "SELECT id, name, email, password_hash, auth_provider, google_id FROM users WHERE email = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, email.toLowerCase());
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public User findById(int id) throws SQLException {
        ensureTableExists();
        String sql = "SELECT id, name, email, password_hash, auth_provider, google_id FROM users WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public User findByGoogleId(String googleId) throws SQLException {
        ensureTableExists();
        String sql = "SELECT id, name, email, password_hash, auth_provider, google_id FROM users WHERE google_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, googleId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public User createLocalUser(String name, String email, String passwordHash) throws SQLException {
        ensureTableExists();
        String sql = "INSERT INTO users (name, email, password_hash, auth_provider) VALUES (?, ?, ?, 'local')";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setString(1, name);
            stmt.setString(2, email.toLowerCase());
            stmt.setString(3, passwordHash);
            stmt.executeUpdate();

            User user = new User();
            user.setName(name);
            user.setEmail(email.toLowerCase());
            user.setPasswordHash(passwordHash);
            user.setAuthProvider("local");
            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (keys.next()) {
                    user.setId(keys.getInt(1));
                }
            }
            return user;
        }
    }

    public User upsertGoogleUser(String googleId, String email, String name) throws SQLException {
        ensureTableExists();
        String normalizedEmail = email.toLowerCase();

        User existing = findByGoogleId(googleId);
        if (existing != null) {
            return existing;
        }

        User byEmail = findByEmail(normalizedEmail);
        if (byEmail != null) {
            String updateSql = "UPDATE users SET google_id = ?, name = ? WHERE id = ?";
            try (Connection conn = DBConnection.getConnection();
                 PreparedStatement stmt = conn.prepareStatement(updateSql)) {
                stmt.setString(1, googleId);
                stmt.setString(2, name);
                stmt.setInt(3, byEmail.getId());
                stmt.executeUpdate();
            }
            byEmail.setGoogleId(googleId);
            byEmail.setName(name);
            return byEmail;
        }

        String insertSql = "INSERT INTO users (name, email, auth_provider, google_id) VALUES (?, ?, 'google', ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setString(1, name);
            stmt.setString(2, normalizedEmail);
            stmt.setString(3, googleId);
            stmt.executeUpdate();

            User user = new User();
            user.setName(name);
            user.setEmail(normalizedEmail);
            user.setAuthProvider("google");
            user.setGoogleId(googleId);
            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (keys.next()) {
                    user.setId(keys.getInt(1));
                }
            }
            return user;
        }
    }

    private static User mapRow(ResultSet rs) throws SQLException {
        User u = new User();
        u.setId(rs.getInt("id"));
        u.setName(rs.getString("name"));
        u.setEmail(rs.getString("email"));
        u.setPasswordHash(rs.getString("password_hash"));
        u.setAuthProvider(rs.getString("auth_provider"));
        u.setGoogleId(rs.getString("google_id"));
        return u;
    }
}
