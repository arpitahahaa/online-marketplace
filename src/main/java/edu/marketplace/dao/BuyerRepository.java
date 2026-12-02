package edu.marketplace.dao;

import edu.marketplace.config.Database;
import edu.marketplace.domain.BuyerAddress;
import edu.marketplace.domain.Product;
import edu.marketplace.domain.SavedPaymentMethod;
import edu.marketplace.domain.WishlistEntry;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class BuyerRepository {
    public boolean isInWishlist(long buyerId, long productId) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT 1 FROM wishlist_items WHERE buyer_id = ? AND product_id = ?")) {
            statement.setLong(1, buyerId);
            statement.setLong(2, productId);
            try (ResultSet rows = statement.executeQuery()) { return rows.next(); }
        }
    }

    public void addToWishlist(long buyerId, long productId) throws SQLException {
        // Save the current product price as the buyer's comparison point.
        String sql = "INSERT INTO wishlist_items (buyer_id, product_id, saved_price) "
                + "SELECT ?, p.id, p.price FROM products p WHERE p.id = ? AND p.active = TRUE "
                + "AND NOT EXISTS (SELECT 1 FROM wishlist_items WHERE buyer_id = ? AND product_id = ?)";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, buyerId);
            statement.setLong(2, productId);
            statement.setLong(3, buyerId);
            statement.setLong(4, productId);
            statement.executeUpdate();
        }
    }

    public void removeFromWishlist(long buyerId, long productId) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "DELETE FROM wishlist_items WHERE buyer_id = ? AND product_id = ?")) {
            statement.setLong(1, buyerId);
            statement.setLong(2, productId);
            statement.executeUpdate();
        }
    }

    public List<WishlistEntry> findWishlist(long buyerId) throws SQLException {
        String sql = "SELECT p.id, p.seller_id, p.name, p.description, p.price, p.stock, p.active, w.saved_price "
                + "FROM wishlist_items w JOIN products p ON p.id = w.product_id "
                + "WHERE w.buyer_id = ? AND p.active = TRUE ORDER BY w.created_at DESC";
        List<WishlistEntry> products = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, buyerId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) products.add(new WishlistEntry(product(rows), rows.getBigDecimal("saved_price")));
            }
        }
        return products;
    }

    public List<SavedPaymentMethod> findDemoPaymentMethods(long buyerId) throws SQLException {
        String sql = "SELECT id, label FROM customer_payment_methods WHERE buyer_id = ? AND label IN ('DEMO_UPI', 'DEMO_CARD') ORDER BY id";
        List<SavedPaymentMethod> methods = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, buyerId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) methods.add(new SavedPaymentMethod(rows.getLong("id"), rows.getString("label")));
            }
        }
        return methods;
    }

    public boolean hasDemoPaymentMethod(long buyerId, String code) throws SQLException {
        if (!isDemoPaymentCode(code)) return false;
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT 1 FROM customer_payment_methods WHERE buyer_id = ? AND label = ?")) {
            statement.setLong(1, buyerId);
            statement.setString(2, code);
            try (ResultSet rows = statement.executeQuery()) { return rows.next(); }
        }
    }

    public void addDemoPaymentMethod(long buyerId, String code) throws SQLException {
        if (!isDemoPaymentCode(code)) throw new IllegalArgumentException("Choose one of the available demo payment options.");
        if (hasDemoPaymentMethod(buyerId, code)) return;
        String sql = "INSERT INTO customer_payment_methods (buyer_id, label, provider_token, last_four) VALUES (?, ?, ?, NULL)";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, buyerId);
            statement.setString(2, code);
            // An opaque local identifier satisfies the schema; it is not a payment-provider token.
            statement.setString(3, "local-demo-" + UUID.randomUUID());
            statement.executeUpdate();
        }
    }

    public void removeDemoPaymentMethod(long buyerId, long methodId) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "DELETE FROM customer_payment_methods WHERE buyer_id = ? AND id = ? AND label IN ('DEMO_UPI', 'DEMO_CARD')")) {
            statement.setLong(1, buyerId);
            statement.setLong(2, methodId);
            statement.executeUpdate();
        }
    }

    private static boolean isDemoPaymentCode(String code) {
        return "DEMO_UPI".equals(code) || "DEMO_CARD".equals(code);
    }

    public void recordProductView(long buyerId, long productId) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO product_views (buyer_id, product_id) VALUES (?, ?)")) {
            statement.setLong(1, buyerId);
            statement.setLong(2, productId);
            statement.executeUpdate();
        }
    }

    public List<Product> findRecentlyViewed(long buyerId, int limit) throws SQLException {
        int safeLimit = Math.max(1, Math.min(limit, 100));
        String sql = "SELECT p.id, p.seller_id, p.name, p.description, p.price, p.stock, p.active "
                + "FROM product_views v JOIN products p ON p.id = v.product_id "
                + "WHERE v.buyer_id = ? AND p.active = TRUE "
                + "GROUP BY p.id, p.seller_id, p.name, p.description, p.price, p.stock, p.active "
                + "ORDER BY MAX(v.viewed_at) DESC LIMIT ?";
        List<Product> products = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, buyerId);
            statement.setInt(2, safeLimit);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) products.add(product(rows));
            }
        }
        return products;
    }

    public List<BuyerAddress> findAddresses(long buyerId) throws SQLException {
        String sql = "SELECT id, label, recipient_name, address_line, city, postal_code, is_default "
                + "FROM customer_addresses WHERE buyer_id = ? ORDER BY is_default DESC, id DESC";
        List<BuyerAddress> addresses = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, buyerId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) addresses.add(new BuyerAddress(rows.getLong("id"), rows.getString("label"),
                        rows.getString("recipient_name"), rows.getString("address_line"),
                        rows.getString("city"), rows.getString("postal_code"), rows.getBoolean("is_default")));
            }
        }
        return addresses;
    }

    public Optional<BuyerAddress> findAddress(long buyerId, long addressId) throws SQLException {
        String sql = "SELECT id, label, recipient_name, address_line, city, postal_code, is_default "
                + "FROM customer_addresses WHERE buyer_id = ? AND id = ?";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, buyerId);
            statement.setLong(2, addressId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) return Optional.empty();
                return Optional.of(new BuyerAddress(rows.getLong("id"), rows.getString("label"),
                        rows.getString("recipient_name"), rows.getString("address_line"),
                        rows.getString("city"), rows.getString("postal_code"), rows.getBoolean("is_default")));
            }
        }
    }

    public void addAddress(long buyerId, BuyerAddress address) throws SQLException {
        String countSql = "SELECT COUNT(*) FROM customer_addresses WHERE buyer_id = ?";
        String insertSql = "INSERT INTO customer_addresses "
                + "(buyer_id, label, recipient_name, address_line, city, postal_code, is_default) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection connection = Database.getConnection();
             PreparedStatement count = connection.prepareStatement(countSql)) {
            count.setLong(1, buyerId);
            boolean firstAddress;
            try (ResultSet rows = count.executeQuery()) {
                rows.next();
                firstAddress = rows.getLong(1) == 0;
            }
            try (PreparedStatement statement = connection.prepareStatement(insertSql)) {
                statement.setLong(1, buyerId);
                statement.setString(2, address.label());
                statement.setString(3, address.recipientName());
                statement.setString(4, address.addressLine());
                statement.setString(5, address.city());
                statement.setString(6, address.postalCode());
                statement.setBoolean(7, firstAddress);
                statement.executeUpdate();
            }
        }
    }

    public void deleteAddress(long buyerId, long addressId) throws SQLException {
        try (Connection connection = Database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                boolean wasDefault = false;
                try (PreparedStatement query = connection.prepareStatement(
                        "SELECT is_default FROM customer_addresses WHERE buyer_id = ? AND id = ? FOR UPDATE")) {
                    query.setLong(1, buyerId);
                    query.setLong(2, addressId);
                    try (ResultSet row = query.executeQuery()) {
                        if (row.next()) wasDefault = row.getBoolean("is_default");
                    }
                }
                try (PreparedStatement delete = connection.prepareStatement(
                        "DELETE FROM customer_addresses WHERE buyer_id = ? AND id = ?")) {
                    delete.setLong(1, buyerId);
                    delete.setLong(2, addressId);
                    delete.executeUpdate();
                }
                if (wasDefault) {
                    try (PreparedStatement newest = connection.prepareStatement(
                            "SELECT id FROM customer_addresses WHERE buyer_id = ? ORDER BY id DESC LIMIT 1")) {
                        newest.setLong(1, buyerId);
                        try (ResultSet row = newest.executeQuery()) {
                            if (row.next()) {
                                try (PreparedStatement update = connection.prepareStatement(
                                        "UPDATE customer_addresses SET is_default = TRUE WHERE buyer_id = ? AND id = ?")) {
                                    update.setLong(1, buyerId);
                                    update.setLong(2, row.getLong("id"));
                                    update.executeUpdate();
                                }
                            }
                        }
                    }
                }
                connection.commit();
            } catch (SQLException | RuntimeException ex) {
                connection.rollback();
                throw ex;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    public void setDefaultAddress(long buyerId, long addressId) throws SQLException {
        try (Connection connection = Database.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement clear = connection.prepareStatement(
                    "UPDATE customer_addresses SET is_default = FALSE WHERE buyer_id = ?");
                 PreparedStatement select = connection.prepareStatement(
                         "UPDATE customer_addresses SET is_default = TRUE WHERE buyer_id = ? AND id = ?")) {
                clear.setLong(1, buyerId);
                clear.executeUpdate();
                select.setLong(1, buyerId);
                select.setLong(2, addressId);
                if (select.executeUpdate() != 1) throw new SQLException("Address not found.");
                connection.commit();
            } catch (SQLException ex) {
                connection.rollback();
                throw ex;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    private static Product product(ResultSet row) throws SQLException {
        BigDecimal price = row.getBigDecimal("price");
        return new Product(row.getLong("id"), row.getLong("seller_id"), row.getString("name"),
                row.getString("description"), price, row.getInt("stock"), row.getBoolean("active"));
    }
}
