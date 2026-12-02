package edu.marketplace.dao;

import edu.marketplace.config.Database;
import edu.marketplace.domain.CartLine;
import edu.marketplace.domain.BuyerAddress;
import edu.marketplace.domain.OrderLine;
import edu.marketplace.domain.OrderStatus;
import edu.marketplace.domain.OrderSummary;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Creates and reads orders. Checkout locks product rows so inventory cannot go negative. */
public class OrderRepository {
    private static final Set<String> ALLOWED_PAYMENT_METHODS = Set.of("CASH_ON_DELIVERY", "DEMO_UPI", "DEMO_CARD");

    public List<Long> placeOrders(long buyerId, List<CartLine> requestedLines, String paymentMethod,
                                  BuyerAddress deliveryAddress) throws SQLException {
        if (buyerId <= 0 || requestedLines == null || requestedLines.isEmpty()) {
            throw new IllegalArgumentException("A buyer and at least one cart item are required.");
        }
        if (deliveryAddress == null) throw new IllegalArgumentException("Choose a delivery address before placing your order.");
        if (paymentMethod == null || !ALLOWED_PAYMENT_METHODS.contains(paymentMethod)) {
            throw new IllegalArgumentException("Choose a supported payment option.");
        }
        Map<Long, Integer> quantities = new TreeMap<>();
        for (CartLine line : requestedLines) {
            if (line.productId() <= 0 || line.quantity() <= 0) {
                throw new IllegalArgumentException("Cart items must have a product and a positive quantity.");
            }
            quantities.merge(line.productId(), line.quantity(), Math::addExact);
        }

        try (Connection connection = Database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                if (!"CASH_ON_DELIVERY".equals(paymentMethod)) {
                    try (PreparedStatement savedMethod = connection.prepareStatement(
                            "SELECT 1 FROM customer_payment_methods WHERE buyer_id = ? AND label = ?")) {
                        savedMethod.setLong(1, buyerId);
                        savedMethod.setString(2, paymentMethod);
                        try (ResultSet row = savedMethod.executeQuery()) {
                            if (!row.next()) throw new IllegalArgumentException("Choose a demo payment option saved to this buyer account.");
                        }
                    }
                }
                Map<Long, List<LockedProduct>> productsBySeller = new TreeMap<>();
                String lockSql = "SELECT seller_id, name, price, stock, active FROM products WHERE id = ? FOR UPDATE";
                try (PreparedStatement lock = connection.prepareStatement(lockSql)) {
                    for (Map.Entry<Long, Integer> entry : quantities.entrySet()) {
                        lock.setLong(1, entry.getKey());
                        try (ResultSet row = lock.executeQuery()) {
                            if (!row.next() || !row.getBoolean("active")) {
                                throw new IllegalArgumentException("A cart product is no longer available.");
                            }
                            long productSellerId = row.getLong("seller_id");
                            int quantity = entry.getValue();
                            if (row.getInt("stock") < quantity) {
                                throw new IllegalArgumentException("There is not enough stock for " + row.getString("name") + ".");
                            }
                            productsBySeller.computeIfAbsent(productSellerId, ignored -> new ArrayList<>())
                                    .add(new LockedProduct(entry.getKey(), row.getString("name"),
                                            row.getBigDecimal("price"), quantity));
                        }
                    }
                }

                List<Long> orderIds = new ArrayList<>();
                String stockSql = "UPDATE products SET stock = stock - ? WHERE id = ? AND stock >= ?";
                String itemSql = "INSERT INTO order_items (order_id, product_id, product_name, unit_price, quantity) "
                        + "VALUES (?, ?, ?, ?, ?)";
                try (PreparedStatement stock = connection.prepareStatement(stockSql);
                     PreparedStatement item = connection.prepareStatement(itemSql)) {
                    for (Map.Entry<Long, List<LockedProduct>> sellerEntry : productsBySeller.entrySet()) {
                        long sellerId = sellerEntry.getKey();
                        List<LockedProduct> sellerProducts = sellerEntry.getValue();
                        BigDecimal total = sellerProducts.stream()
                                .map(product -> product.unitPrice().multiply(BigDecimal.valueOf(product.quantity())))
                                .reduce(BigDecimal.ZERO, BigDecimal::add);
                        long orderId = insertOrder(connection, buyerId, sellerId, total, paymentMethod, deliveryAddress);
                        orderIds.add(orderId);
                        for (LockedProduct product : sellerProducts) {
                            stock.setInt(1, product.quantity());
                            stock.setLong(2, product.id());
                            stock.setInt(3, product.quantity());
                            if (stock.executeUpdate() != 1) throw new SQLException("Inventory changed during checkout.");
                            item.setLong(1, orderId);
                            item.setLong(2, product.id());
                            item.setString(3, product.name());
                            item.setBigDecimal(4, product.unitPrice());
                            item.setInt(5, product.quantity());
                            item.addBatch();
                        }
                        item.executeBatch();
                        log(connection, buyerId, "ORDER_PLACED", "Order #" + orderId + " was placed.");
                    }
                }
                connection.commit();
                return List.copyOf(orderIds);
            } catch (SQLException | RuntimeException ex) {
                connection.rollback();
                throw ex;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    public List<OrderSummary> findForBuyer(long buyerId) throws SQLException {
        return find("WHERE o.buyer_id = ? ORDER BY o.created_at DESC", buyerId);
    }

    public List<OrderSummary> findForSeller(long sellerId) throws SQLException {
        return find("WHERE o.seller_id = ? ORDER BY o.created_at DESC", sellerId);
    }

    public List<OrderSummary> findAll() throws SQLException {
        return find("ORDER BY o.created_at DESC", null);
    }

    public List<OrderLine> findItems(long orderId) throws SQLException {
        String sql = "SELECT product_id, product_name, unit_price, quantity FROM order_items "
                + "WHERE order_id = ? ORDER BY id";
        List<OrderLine> lines = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, orderId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    lines.add(new OrderLine(rows.getLong("product_id"), rows.getString("product_name"),
                            rows.getBigDecimal("unit_price"), rows.getInt("quantity")));
                }
            }
        }
        return lines;
    }

    public void updateStatus(long orderId, long sellerId, OrderStatus status) throws SQLException {
        try (Connection connection = Database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                OrderStatus current = lockStatus(connection, orderId, sellerId);
                if (!current.allowedNextStatuses().contains(status)) {
                    throw new IllegalArgumentException("Order cannot move from " + current + " to " + status + ".");
                }
                try (PreparedStatement update = connection.prepareStatement(
                        "UPDATE orders SET status = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ? AND seller_id = ?")) {
                    update.setString(1, status.name());
                    update.setLong(2, orderId);
                    update.setLong(3, sellerId);
                    update.executeUpdate();
                }
                if (status == OrderStatus.CANCELLED) restockOrder(connection, orderId);
                log(connection, sellerId, "ORDER_STATUS_CHANGED", "Order #" + orderId + " changed to " + status + ".");
                connection.commit();
            } catch (SQLException | RuntimeException ex) {
                connection.rollback();
                throw ex;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    public void updateStatusAsAdmin(long orderId, OrderStatus status, long adminId) throws SQLException {
        try (Connection connection = Database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                OrderStatus current = lockStatusAsAdmin(connection, orderId);
                if (!current.allowedNextStatuses().contains(status)) {
                    throw new IllegalArgumentException("Order cannot move from " + current + " to " + status + ".");
                }
                try (PreparedStatement update = connection.prepareStatement(
                        "UPDATE orders SET status = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?")) {
                    update.setString(1, status.name());
                    update.setLong(2, orderId);
                    if (update.executeUpdate() != 1) throw new SQLException("Order was not found.");
                }
                if (status == OrderStatus.CANCELLED) restockOrder(connection, orderId);
                log(connection, adminId, "ADMIN_ORDER_STATUS_CHANGED", "Order #" + orderId + " changed to " + status + ".");
                connection.commit();
            } catch (SQLException | RuntimeException ex) {
                connection.rollback();
                throw ex;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    private static OrderStatus lockStatus(Connection connection, long orderId, long sellerId) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT status FROM orders WHERE id = ? AND seller_id = ? FOR UPDATE")) {
            query.setLong(1, orderId);
            query.setLong(2, sellerId);
            try (ResultSet row = query.executeQuery()) {
                if (!row.next()) throw new SQLException("Order was not found for this seller.");
                return OrderStatus.valueOf(row.getString("status"));
            }
        }
    }

    private static OrderStatus lockStatusAsAdmin(Connection connection, long orderId) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT status FROM orders WHERE id = ? FOR UPDATE")) {
            query.setLong(1, orderId);
            try (ResultSet row = query.executeQuery()) {
                if (!row.next()) throw new SQLException("Order was not found.");
                return OrderStatus.valueOf(row.getString("status"));
            }
        }
    }

    private static void restockOrder(Connection connection, long orderId) throws SQLException {
        String itemsSql = "SELECT product_id, SUM(quantity) AS quantity FROM order_items "
                + "WHERE order_id = ? GROUP BY product_id ORDER BY product_id";
        try (PreparedStatement items = connection.prepareStatement(itemsSql);
             PreparedStatement update = connection.prepareStatement(
                     "UPDATE products SET stock = stock + ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?")) {
            items.setLong(1, orderId);
            try (ResultSet rows = items.executeQuery()) {
                while (rows.next()) {
                    update.setInt(1, rows.getInt("quantity"));
                    update.setLong(2, rows.getLong("product_id"));
                    if (update.executeUpdate() != 1) throw new SQLException("Could not restock a cancelled order item.");
                }
            }
        }
    }

    private static long insertOrder(Connection connection, long buyerId, long sellerId,
                                    BigDecimal total, String paymentMethod, BuyerAddress deliveryAddress) throws SQLException {
        String addressText = deliveryAddress.addressLine() + ", " + deliveryAddress.city() + " "
                + deliveryAddress.postalCode();
        String sql = "INSERT INTO orders (buyer_id, seller_id, total, payment_method, delivery_recipient, delivery_address) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, buyerId);
            statement.setLong(2, sellerId);
            statement.setBigDecimal(3, total);
            statement.setString(4, paymentMethod);
            statement.setString(5, deliveryAddress.recipientName());
            statement.setString(6, addressText);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("The database did not return an order id.");
                return keys.getLong(1);
            }
        }
    }

    private static List<OrderSummary> find(String filterAndOrder, Long parameter) throws SQLException {
        String sql = "SELECT o.id, o.buyer_id, o.seller_id, buyer.name AS buyer_name, seller.name AS seller_name, "
                + "o.total, o.status, o.created_at, o.delivery_recipient, o.delivery_address "
                + "FROM orders o JOIN users buyer ON buyer.id = o.buyer_id "
                + "JOIN users seller ON seller.id = o.seller_id " + filterAndOrder;
        List<OrderSummary> orders = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            if (parameter != null) statement.setLong(1, parameter);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    orders.add(new OrderSummary(rows.getLong("id"), rows.getLong("buyer_id"),
                            rows.getLong("seller_id"), rows.getString("buyer_name"), rows.getString("seller_name"),
                            rows.getBigDecimal("total"),
                            OrderStatus.valueOf(rows.getString("status")),
                            rows.getTimestamp("created_at").toLocalDateTime(),
                            rows.getString("delivery_recipient"), rows.getString("delivery_address")));
                }
            }
        }
        return orders;
    }

    private static void log(Connection connection, Long actorId, String type, String details) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO activity_log (actor_id, event_type, details) VALUES (?, ?, ?)")) {
            if (actorId == null) statement.setNull(1, java.sql.Types.BIGINT);
            else statement.setLong(1, actorId);
            statement.setString(2, type);
            statement.setString(3, details);
            statement.executeUpdate();
        }
    }

    private record LockedProduct(long id, String name, BigDecimal unitPrice, int quantity) {}
}
