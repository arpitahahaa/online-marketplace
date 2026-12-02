package edu.marketplace.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/** Small JDBC connection factory configured through environment variables. */
public final class Database {
    private static final String DEFAULT_URL =
            "jdbc:h2:file:./data/marketplace;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH";

    private Database() {}

    public static Connection getConnection() throws SQLException {
        String url = env("DB_URL", DEFAULT_URL);
        String user = env("DB_USER", url.startsWith("jdbc:h2:") ? "sa" : "root");
        String password = env("DB_PASSWORD", "");
        return DriverManager.getConnection(url, user, password);
    }

    public static String getUrl() {
        return env("DB_URL", DEFAULT_URL);
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
