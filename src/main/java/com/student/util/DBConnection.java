package com.student.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class DBConnection {

    private static final String DEFAULT_LOCAL_HOST = "localhost";
    private static final String DEFAULT_LOCAL_PORT = "3306";
    private static final String DEFAULT_TIDB_PORT  = "4000";
    private static final String DEFAULT_DB_NAME    = "student_db";
    private static final String DEFAULT_USER       = "root";

    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("MySQL JDBC driver not found on classpath", e);
        }
    }

    private DBConnection() {}

    public static Connection getConnection() throws SQLException {
        String url      = buildJdbcUrl();
        String user     = envOrDefault("DB_USER", DEFAULT_USER);
        String password = envOrDefault("DB_PASSWORD", "");
        return DriverManager.getConnection(url, user, password);
    }

    static String buildJdbcUrl() {
        String explicitUrl = System.getenv("DB_URL");
        if (explicitUrl != null && !explicitUrl.isBlank()) {
            return explicitUrl.trim();
        }

        String host     = envOrDefault("DB_HOST", DEFAULT_LOCAL_HOST);
        boolean isLocal = isLocalHost(host);
        String port     = envOrDefault("DB_PORT", isLocal ? DEFAULT_LOCAL_PORT : DEFAULT_TIDB_PORT);
        String dbName   = envOrDefault("DB_NAME", DEFAULT_DB_NAME);
        String sslMode  = envOrDefault("DB_SSL_MODE", isLocal ? "PREFERRED" : "VERIFY_IDENTITY");

        return "jdbc:mysql://" + host + ":" + port + "/" + dbName
                + "?useUnicode=true"
                + "&characterEncoding=UTF-8"
                + "&sslMode=" + sslMode
                + "&enabledTLSProtocols=TLSv1.2,TLSv1.3"
                + "&connectTimeout=10000"
                + "&socketTimeout=30000"
                + "&cachePrepStmts=true"
                + "&prepStmtCacheSize=250"
                + "&prepStmtCacheSqlLimit=2048";
    }

    private static boolean isLocalHost(String host) {
        return "localhost".equalsIgnoreCase(host)
                || "127.0.0.1".equals(host)
                || "::1".equals(host);
    }

    private static String envOrDefault(String key, String fallback) {
        String value = System.getenv(key);
        return (value != null && !value.isBlank()) ? value.trim() : fallback;
    }
}
