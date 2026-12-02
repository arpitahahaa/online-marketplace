package edu.marketplace.config;

import edu.marketplace.dao.ActivityRepository;
import edu.marketplace.dao.ProductRepository;
import edu.marketplace.dao.UserRepository;
import edu.marketplace.domain.Product;
import edu.marketplace.domain.Role;
import edu.marketplace.security.PasswordHasher;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

public final class DatabaseInitializer {
    private static final SecureRandom RANDOM = new SecureRandom();

    private DatabaseInitializer() {}

    public static List<String> initialize() throws SQLException, IOException {
        if (Database.getUrl().startsWith("jdbc:h2:file:")) Files.createDirectories(Path.of("data"));
        if (Database.getUrl().startsWith("jdbc:h2:")) initializeH2Schema();
        return seedDemoData();
    }

    private static void initializeH2Schema() throws SQLException, IOException {
        try (InputStream stream = DatabaseInitializer.class.getClassLoader().getResourceAsStream("db/schema-h2.sql")) {
            if (stream == null) throw new IOException("Missing db/schema-h2.sql resource.");
            String schema = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            try (Connection connection = Database.getConnection(); Statement statement = connection.createStatement()) {
                for (String sql : schema.split(";")) {
                    if (!sql.isBlank()) statement.execute(sql.trim());
                }
            }
        }
    }

    private static List<String> seedDemoData() throws SQLException {
        UserRepository users = new UserRepository();
        Optional<edu.marketplace.domain.UserCredential> existingAdmin = users.findCredentialByEmail("admin@marketplace.local");
        if (existingAdmin.isPresent()) return List.of();

        String adminPassword = generatePassword();
        String sellerPassword = generatePassword();
        String buyerPassword = generatePassword();
        long adminId = createUser(users, "Avery Admin", "admin@marketplace.local", adminPassword, Role.ADMIN);
        long sellerId = createUser(users, "Sam Seller", "seller@marketplace.local", sellerPassword, Role.SELLER);
        createUser(users, "Bri Buyer", "buyer@marketplace.local", buyerPassword, Role.BUYER);

        ProductRepository products = new ProductRepository();
        List<Product> samples = List.of(
                new Product(0, sellerId, "Canvas Daypack", "A lightweight everyday bag with padded laptop storage.",
                        new java.math.BigDecimal("48.00"), 18, true),
                new Product(0, sellerId, "Ceramic Pour-over Set", "A handmade dripper and matching coffee cup.",
                        new java.math.BigDecimal("36.50"), 9, true),
                new Product(0, sellerId, "Desk Lamp", "Warm dimmable light with a compact aluminum stand.",
                        new java.math.BigDecimal("59.00"), 4, true),
                new Product(0, sellerId, "Linen Notebook", "Lay-flat notebook with recycled paper pages.",
                        new java.math.BigDecimal("14.00"), 32, true));
        for (Product product : samples) products.save(product);
        new ActivityRepository().log(adminId, "DEMO_DATA_CREATED", "Local demonstration accounts and products were created.");
        return List.of(
                "Admin: admin@marketplace.local / " + adminPassword,
                "Seller: seller@marketplace.local / " + sellerPassword,
                "Buyer: buyer@marketplace.local / " + buyerPassword);
    }

    private static String generatePassword() {
        byte[] randomBytes = new byte[18];
        RANDOM.nextBytes(randomBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }

    private static long createUser(UserRepository users, String name, String email, String password, Role role)
            throws SQLException {
        return users.create(name, email, PasswordHasher.hash(password.toCharArray()), role);
    }
}
