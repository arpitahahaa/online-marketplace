package edu.marketplace;

import edu.marketplace.config.Database;
import edu.marketplace.config.DatabaseInitializer;
import edu.marketplace.dao.ActivityRepository;
import edu.marketplace.dao.BuyerRepository;
import edu.marketplace.dao.OrderRepository;
import edu.marketplace.dao.ProductRepository;
import edu.marketplace.domain.BuyerAddress;
import edu.marketplace.domain.CartLine;
import edu.marketplace.domain.Product;
import edu.marketplace.domain.Role;
import edu.marketplace.domain.SavedPaymentMethod;
import edu.marketplace.domain.WishlistEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarketplaceDatabaseTest {
    private static final BuyerRepository BUYERS = new BuyerRepository();
    private static final ProductRepository PRODUCTS = new ProductRepository();
    private static final List<Long> CREATED_USERS = new ArrayList<>();
    private static final List<Long> CREATED_PRODUCTS = new ArrayList<>();
    private static final List<Long> CREATED_BUYERS = new ArrayList<>();

    @BeforeAll
    static void initializeSchema() throws Exception {
        DatabaseInitializer.initialize();
    }

    @AfterEach
    void cleanDatabase() throws SQLException {
        try (Connection connection = Database.getConnection()) {
            for (long buyerId : CREATED_BUYERS) {
                try (PreparedStatement statement = connection.prepareStatement(
                        "DELETE FROM order_items WHERE order_id IN (SELECT id FROM orders WHERE buyer_id = ?)")) {
                    statement.setLong(1, buyerId);
                    statement.executeUpdate();
                }
                for (String table : List.of("orders", "wishlist_items", "product_views", "customer_addresses",
                        "customer_payment_methods", "activity_log")) {
                    String column = table.equals("orders") ? "buyer_id" : table.equals("wishlist_items") || table.equals("product_views")
                            || table.equals("customer_addresses") || table.equals("customer_payment_methods") ? "buyer_id" : "actor_id";
                    try (PreparedStatement statement = connection.prepareStatement("DELETE FROM " + table + " WHERE " + column + " = ?")) {
                        statement.setLong(1, buyerId);
                        statement.executeUpdate();
                    }
                }
            }
            for (long productId : CREATED_PRODUCTS) {
                try (PreparedStatement statement = connection.prepareStatement("DELETE FROM products WHERE id = ?")) {
                    statement.setLong(1, productId);
                    statement.executeUpdate();
                }
            }
            for (long userId : CREATED_USERS) {
                try (PreparedStatement statement = connection.prepareStatement("DELETE FROM activity_log WHERE actor_id = ?")) {
                    statement.setLong(1, userId);
                    statement.executeUpdate();
                }
            }
            for (long userId : CREATED_USERS) {
                try (PreparedStatement statement = connection.prepareStatement("DELETE FROM users WHERE id = ?")) {
                    statement.setLong(1, userId);
                    statement.executeUpdate();
                }
            }
        }
        CREATED_USERS.clear();
        CREATED_PRODUCTS.clear();
        CREATED_BUYERS.clear();
    }

    @Test
    void wishlistShowsPriceChangesAndDemoPaymentChoicesCanBeManaged() throws Exception {
        long buyerId = createUser(Role.BUYER);
        long sellerId = createUser(Role.SELLER);
        long productId = createProduct(sellerId, "Notebook", "12.50", 6);

        BUYERS.addToWishlist(buyerId, productId);
        List<WishlistEntry> saved = BUYERS.findWishlist(buyerId);
        assertEquals(new BigDecimal("12.50"), saved.get(0).savedPrice());

        PRODUCTS.save(new Product(productId, sellerId, "Notebook", "Paper", new BigDecimal("9.99"), 6, true));
        WishlistEntry changed = BUYERS.findWishlist(buyerId).get(0);
        assertEquals(new BigDecimal("9.99"), changed.product().price());
        assertEquals(new BigDecimal("12.50"), changed.savedPrice());

        BUYERS.addDemoPaymentMethod(buyerId, "DEMO_UPI");
        assertTrue(BUYERS.hasDemoPaymentMethod(buyerId, "DEMO_UPI"));
        List<SavedPaymentMethod> methods = BUYERS.findDemoPaymentMethods(buyerId);
        assertEquals("UPI (demo only)", methods.get(0).displayName());
        BUYERS.removeDemoPaymentMethod(buyerId, methods.get(0).id());
        assertFalse(BUYERS.hasDemoPaymentMethod(buyerId, "DEMO_UPI"));
        assertThrows(IllegalArgumentException.class, () -> BUYERS.addDemoPaymentMethod(buyerId, "BANK_PASSWORD"));
    }

    @Test
    void checkoutSplitsSellerOrdersAndDoesNotPartiallyDecrementStockOnFailure() throws Exception {
        long buyerId = createUser(Role.BUYER);
        long firstSeller = createUser(Role.SELLER);
        long secondSeller = createUser(Role.SELLER);
        long firstProduct = createProduct(firstSeller, "First item", "5.00", 3);
        long secondProduct = createProduct(secondSeller, "Second item", "7.00", 0);
        BUYERS.addAddress(buyerId, new BuyerAddress(0, "Home", "Test Buyer", "1 Test Road", "Test City", "10000", false));
        BuyerAddress address = BUYERS.findAddresses(buyerId).get(0);
        OrderRepository orders = new OrderRepository();

        assertThrows(IllegalArgumentException.class, () -> orders.placeOrders(buyerId,
                List.of(new CartLine(firstProduct, 1), new CartLine(secondProduct, 1)), "CASH_ON_DELIVERY", address));
        assertEquals(3, stock(firstProduct));
        assertEquals(0, orderCount(buyerId));

        setStock(secondProduct, 3);
        List<Long> orderIds = orders.placeOrders(buyerId,
                List.of(new CartLine(firstProduct, 1), new CartLine(secondProduct, 1)), "CASH_ON_DELIVERY", address);
        assertEquals(2, orderIds.size());
        assertEquals(2, stock(firstProduct));
        assertEquals(2, stock(secondProduct));
        assertEquals(2, orderCount(buyerId));
        assertThrows(IllegalArgumentException.class, () -> orders.placeOrders(buyerId,
                List.of(new CartLine(firstProduct, 1)), "UNSAVED_CARD", address));
    }

    @Test
    void adminActivityCanFetchOnlyEventsAfterItsCursor() throws Exception {
        long adminId = createUser(Role.ADMIN);
        ActivityRepository activity = new ActivityRepository();
        activity.log(adminId, "TEST_BEFORE", "Previous event");
        long cursor = activity.findRecent(1).get(0).id();
        activity.log(adminId, "TEST_AFTER", "New event");

        List<ActivityRepository.ActivityEvent> newEvents = activity.findAfter(cursor, 20);
        assertEquals(1, newEvents.size());
        assertEquals("TEST_AFTER", newEvents.get(0).type());
        assertTrue(newEvents.get(0).id() > cursor);
    }

    private static long createUser(Role role) throws SQLException {
        String email = role.name().toLowerCase() + "-" + UUID.randomUUID() + "@test.local";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO users (name, email, password_hash, role) VALUES (?, ?, 'test-only-hash', ?)",
                     Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, "Test " + role.name());
            statement.setString(2, email);
            statement.setString(3, role.name());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                long id = keys.getLong(1);
                CREATED_USERS.add(id);
                if (role == Role.BUYER) CREATED_BUYERS.add(id);
                return id;
            }
        }
    }

    private static long createProduct(long sellerId, String name, String price, int stock) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO products (seller_id, name, description, price, stock) VALUES (?, ?, 'Test product', ?, ?)",
                     Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, sellerId);
            statement.setString(2, name);
            statement.setBigDecimal(3, new BigDecimal(price));
            statement.setInt(4, stock);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                long id = keys.getLong(1);
                CREATED_PRODUCTS.add(id);
                return id;
            }
        }
    }

    private static int stock(long productId) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT stock FROM products WHERE id = ?")) {
            statement.setLong(1, productId);
            try (ResultSet rows = statement.executeQuery()) { rows.next(); return rows.getInt(1); }
        }
    }

    private static void setStock(long productId, int stock) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement("UPDATE products SET stock = ? WHERE id = ?")) {
            statement.setInt(1, stock);
            statement.setLong(2, productId);
            statement.executeUpdate();
        }
    }

    private static long orderCount(long buyerId) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM orders WHERE buyer_id = ?")) {
            statement.setLong(1, buyerId);
            try (ResultSet rows = statement.executeQuery()) { rows.next(); return rows.getLong(1); }
        }
    }
}
