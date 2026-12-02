package edu.marketplace.dao;

import edu.marketplace.config.Database;
import edu.marketplace.domain.Product;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public class ProductRepository implements ReadRepository<Product, Long> {
    public List<Product> findActive(String search, BigDecimal minimumPrice, BigDecimal maximumPrice,
                                    boolean availableOnly, String sort) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT id, seller_id, name, description, price, stock, active ")
                .append("FROM products WHERE active = TRUE");
        List<Object> parameters = new ArrayList<>();
        if (search != null && !search.isBlank()) {
            sql.append(" AND (LOWER(name) LIKE ? OR LOWER(description) LIKE ?)");
            String term = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
            parameters.add(term);
            parameters.add(term);
        }
        if (minimumPrice != null) {
            sql.append(" AND price >= ?");
            parameters.add(minimumPrice);
        }
        if (maximumPrice != null) {
            sql.append(" AND price <= ?");
            parameters.add(maximumPrice);
        }
        if (availableOnly) sql.append(" AND stock > 0");
        sql.append(" ORDER BY ").append(switch (sort == null ? "" : sort) {
            case "name" -> "name ASC, id DESC";
            case "price-low" -> "price ASC, name ASC";
            case "price-high" -> "price DESC, name ASC";
            default -> "created_at DESC";
        });
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql.toString())) {
            for (int i = 0; i < parameters.size(); i++) {
                Object parameter = parameters.get(i);
                if (parameter instanceof BigDecimal amount) statement.setBigDecimal(i + 1, amount);
                else statement.setString(i + 1, parameter.toString());
            }
            return readProducts(statement);
        }
    }

    public List<Product> findBySeller(long sellerId) throws SQLException {
        String sql = "SELECT id, seller_id, name, description, price, stock, active "
                + "FROM products WHERE seller_id = ? ORDER BY updated_at DESC";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, sellerId);
            return readProducts(statement);
        }
    }

    @Override
    public List<Product> findAll() throws SQLException {
        String sql = "SELECT id, seller_id, name, description, price, stock, active "
                + "FROM products ORDER BY updated_at DESC";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            return readProducts(statement);
        }
    }

    @Override
    public Optional<Product> findById(Long productId) throws SQLException {
        String sql = "SELECT id, seller_id, name, description, price, stock, active FROM products WHERE id = ?";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, productId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? Optional.of(map(rows)) : Optional.empty();
            }
        }
    }

    public long save(Product product) throws SQLException {
        if (product.id() == 0) {
            String sql = "INSERT INTO products (seller_id, name, description, price, stock) VALUES (?, ?, ?, ?, ?)";
            try (Connection connection = Database.getConnection();
                 PreparedStatement statement = connection.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
                bindProduct(statement, product, 1);
                statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) throw new SQLException("The database did not return a product id.");
                    return keys.getLong(1);
                }
            }
        }
        String sql = "UPDATE products SET name = ?, description = ?, price = ?, stock = ?, active = ?, updated_at = CURRENT_TIMESTAMP "
                + "WHERE id = ? AND seller_id = ?";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, product.name());
            statement.setString(2, product.description());
            statement.setBigDecimal(3, product.price());
            statement.setInt(4, product.stock());
            statement.setBoolean(5, product.active());
            statement.setLong(6, product.id());
            statement.setLong(7, product.sellerId());
            if (statement.executeUpdate() != 1) throw new SQLException("Product was not found for this seller.");
            return product.id();
        }
    }

    public long saveAsAdmin(Product product) throws SQLException {
        if (product.id() == 0) {
            return save(product);
        }
        String sql = "UPDATE products SET seller_id = ?, name = ?, description = ?, price = ?, stock = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, product.sellerId());
            statement.setString(2, product.name());
            statement.setString(3, product.description());
            statement.setBigDecimal(4, product.price());
            statement.setInt(5, product.stock());
            statement.setLong(6, product.id());
            if (statement.executeUpdate() != 1) throw new SQLException("Product was not found.");
            return product.id();
        }
    }

    public void setActive(long productId, boolean active) throws SQLException {
        String sql = "UPDATE products SET active = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBoolean(1, active);
            statement.setLong(2, productId);
            statement.executeUpdate();
        }
    }

    private static void bindProduct(PreparedStatement statement, Product p, int start) throws SQLException {
        statement.setLong(start, p.sellerId());
        statement.setString(start + 1, p.name());
        statement.setString(start + 2, p.description());
        statement.setBigDecimal(start + 3, p.price());
        statement.setInt(start + 4, p.stock());
    }

    private static List<Product> readProducts(PreparedStatement statement) throws SQLException {
        List<Product> products = new ArrayList<>();
        try (ResultSet rows = statement.executeQuery()) {
            while (rows.next()) products.add(map(rows));
        }
        return products;
    }

    private static Product map(ResultSet row) throws SQLException {
        BigDecimal price = row.getBigDecimal("price");
        return new Product(row.getLong("id"), row.getLong("seller_id"), row.getString("name"),
                row.getString("description"), price, row.getInt("stock"), row.getBoolean("active"));
    }
}
