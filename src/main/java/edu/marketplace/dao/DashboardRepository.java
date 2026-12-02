package edu.marketplace.dao;

import edu.marketplace.config.Database;
import edu.marketplace.domain.Product;
import edu.marketplace.domain.SalesByMonth;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

public class DashboardRepository {
    public List<Product> findLowStockProducts(long sellerId, int threshold) throws SQLException {
        String sql = "SELECT id, seller_id, name, description, price, stock, active FROM products "
                + "WHERE seller_id = ? AND active = TRUE AND stock <= ? ORDER BY stock, name";
        List<Product> products = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, sellerId);
            statement.setInt(2, Math.max(0, threshold));
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    products.add(new Product(rows.getLong("id"), rows.getLong("seller_id"),
                            rows.getString("name"), rows.getString("description"),
                            rows.getBigDecimal("price"), rows.getInt("stock"), rows.getBoolean("active")));
                }
            }
        }
        return products;
    }

    public List<SalesByMonth> findMonthlySales(long sellerId, int months) throws SQLException {
        int safeMonths = Math.max(1, Math.min(months, 24));
        String sql = "SELECT YEAR(created_at) AS sales_year, MONTH(created_at) AS sales_month, "
                + "SUM(total) AS amount, COUNT(*) AS order_count FROM orders "
                + "WHERE seller_id = ? AND status <> 'CANCELLED' "
                + "GROUP BY YEAR(created_at), MONTH(created_at) ORDER BY sales_year, sales_month";
        List<SalesByMonth> sales = new ArrayList<>();
        YearMonth firstMonth = YearMonth.now().minusMonths(safeMonths - 1L);
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, sellerId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    YearMonth month = YearMonth.of(rows.getInt("sales_year"), rows.getInt("sales_month"));
                    if (!month.isBefore(firstMonth)) {
                        sales.add(new SalesByMonth(month, rows.getBigDecimal("amount"), rows.getLong("order_count")));
                    }
                }
            }
        }
        return sales;
    }

    public AdminSummary findAdminSummary() throws SQLException {
        String sql = "SELECT (SELECT COUNT(*) FROM users WHERE role = 'BUYER' AND active = TRUE) AS buyers, "
                + "(SELECT COUNT(*) FROM users WHERE role = 'SELLER' AND active = TRUE) AS sellers, "
                + "(SELECT COUNT(*) FROM products WHERE active = TRUE) AS products, "
                + "(SELECT COUNT(*) FROM orders WHERE status <> 'CANCELLED') AS orders, "
                + "(SELECT COALESCE(SUM(total), 0) FROM orders WHERE status <> 'CANCELLED') AS sales";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet row = statement.executeQuery()) {
            if (!row.next()) throw new SQLException("Could not load admin summary.");
            return new AdminSummary(row.getLong("buyers"), row.getLong("sellers"), row.getLong("products"),
                    row.getLong("orders"), row.getBigDecimal("sales"));
        }
    }

    public record AdminSummary(long buyers, long sellers, long products, long orders, BigDecimal sales) {}
}
