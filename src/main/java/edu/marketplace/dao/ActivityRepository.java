package edu.marketplace.dao;

import edu.marketplace.config.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class ActivityRepository {
    public void log(Long actorId, String eventType, String details) throws SQLException {
        String sql = "INSERT INTO activity_log (actor_id, event_type, details) VALUES (?, ?, ?)";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            if (actorId == null) statement.setNull(1, java.sql.Types.BIGINT);
            else statement.setLong(1, actorId);
            statement.setString(2, eventType);
            statement.setString(3, details);
            statement.executeUpdate();
        }
    }

    public List<ActivityEvent> findRecent(int limit) throws SQLException {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        String sql = "SELECT a.id, a.event_type, a.details, a.created_at, u.name AS actor_name, u.email AS actor_email "
                + "FROM activity_log a LEFT JOIN users u ON u.id = a.actor_id "
                + "ORDER BY a.created_at DESC, a.id DESC LIMIT ?";
        List<ActivityEvent> events = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, safeLimit);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) events.add(map(rows));
            }
        }
        return events;
    }

    public List<ActivityEvent> findAfter(long afterId, int limit) throws SQLException {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        String sql = "SELECT a.id, a.event_type, a.details, a.created_at, u.name AS actor_name, u.email AS actor_email "
                + "FROM activity_log a LEFT JOIN users u ON u.id = a.actor_id WHERE a.id > ? ORDER BY a.id ASC LIMIT ?";
        List<ActivityEvent> events = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, Math.max(0, afterId));
            statement.setInt(2, safeLimit);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) events.add(map(rows));
            }
        }
        return events;
    }

    private static ActivityEvent map(ResultSet row) throws SQLException {
        return new ActivityEvent(row.getLong("id"), row.getString("event_type"), row.getString("details"),
                row.getTimestamp("created_at").toLocalDateTime(), row.getString("actor_name"), row.getString("actor_email"));
    }

    public record ActivityEvent(long id, String type, String details, LocalDateTime createdAt, String actorName, String actorEmail) {}
}
