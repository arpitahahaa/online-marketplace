package edu.marketplace.dao;

import edu.marketplace.config.Database;
import edu.marketplace.domain.Role;
import edu.marketplace.domain.UserAccount;
import edu.marketplace.domain.UserCredential;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class UserRepository {
    public Optional<UserCredential> findCredentialByEmail(String email) throws SQLException {
        String sql = "SELECT id, name, email, role, active, phone, password_hash FROM users WHERE email = ?";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, email);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) return Optional.empty();
                return Optional.of(new UserCredential(
                        rows.getLong("id"), rows.getString("name"), rows.getString("email"),
                        Role.valueOf(rows.getString("role")), rows.getBoolean("active"),
                        rows.getString("phone"), rows.getString("password_hash")));
            }
        }
    }

    public long create(String name, String email, String passwordHash, Role role) throws SQLException {
        String sql = "INSERT INTO users (name, email, password_hash, role) VALUES (?, ?, ?, ?)";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, name);
            statement.setString(2, email);
            statement.setString(3, passwordHash);
            statement.setString(4, role.name());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("The database did not return a user id.");
                return keys.getLong(1);
            }
        }
    }

    public List<UserAccount> findAll() throws SQLException {
        String sql = "SELECT id, name, email, role, active, phone FROM users ORDER BY created_at DESC";
        List<UserAccount> users = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                users.add(new UserAccount(rows.getLong("id"), rows.getString("name"),
                        rows.getString("email"), Role.valueOf(rows.getString("role")),
                        rows.getBoolean("active"), rows.getString("phone")));
            }
        }
        return users;
    }

    public void setActive(long userId, boolean active) throws SQLException {
        String sql = "UPDATE users SET active = ? WHERE id = ? AND role <> 'ADMIN'";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBoolean(1, active);
            statement.setLong(2, userId);
            statement.executeUpdate();
        }
    }

    public void updateManagedAccount(long userId, String name, String email) throws SQLException {
        String sql = "UPDATE users SET name = ?, email = ? WHERE id = ? AND role <> 'ADMIN'";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, name);
            statement.setString(2, email);
            statement.setLong(3, userId);
            if (statement.executeUpdate() != 1) throw new SQLException("User account was not found or cannot be edited.");
        }
    }

    public boolean isActiveSeller(long sellerId) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT 1 FROM users WHERE id = ? AND role = 'SELLER' AND active = TRUE")) {
            statement.setLong(1, sellerId);
            try (ResultSet rows = statement.executeQuery()) { return rows.next(); }
        }
    }

    public boolean isAccountActive(long userId) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT 1 FROM users WHERE id = ? AND active = TRUE")) {
            statement.setLong(1, userId);
            try (ResultSet rows = statement.executeQuery()) { return rows.next(); }
        }
    }

    public void updateBuyerProfile(long buyerId, String name, String phone) throws SQLException {
        String sql = "UPDATE users SET name = ?, phone = ? WHERE id = ? AND role = 'BUYER' AND active = TRUE";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, name);
            if (phone == null || phone.isBlank()) statement.setNull(2, java.sql.Types.VARCHAR);
            else statement.setString(2, phone);
            statement.setLong(3, buyerId);
            if (statement.executeUpdate() != 1) throw new SQLException("Buyer account was not found.");
        }
    }
}
