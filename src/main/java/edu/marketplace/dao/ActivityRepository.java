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
        String sql = "SELECT a.event_type, a.details, a.created_at, u.name AS actor_name, u.email AS actor_email "
                + "FROM activity_log a LEFT JOIN users u ON u.id = a.actor_id "
                + "ORDER BY a.created_at DESC LIMIT ?";
        List<ActivityEvent> events = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, safeLimit);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    events.add(new ActivityEvent(rows.getString("event_type"), rows.getString("details"),
                            rows.getTimestamp("created_at").toLocalDateTime(),
                            rows.getString("actor_name"), rows.getString("actor_email")));
                }
            }
        }
        return events;
    }

    public record ActivityEvent(String type, String details, LocalDateTime createdAt, String actorName, String actorEmail) {}
}
