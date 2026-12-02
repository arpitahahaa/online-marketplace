package edu.marketplace.service;

import edu.marketplace.dao.ProductRepository;
import edu.marketplace.domain.Product;

import java.math.BigDecimal;
import java.sql.SQLException;

public class ProductService {
    private final ProductRepository products;

    public ProductService(ProductRepository products) {
        this.products = products;
    }

    public long saveSellerProduct(long sellerId, long productId, String name, String description,
                                  BigDecimal price, int stock) throws SQLException {
        boolean active = true;
        if (productId > 0) {
            Product existing = products.findById(productId)
                    .filter(product -> product.sellerId() == sellerId)
                    .orElseThrow(() -> new IllegalArgumentException("Product was not found for this seller."));
            active = existing.active();
        }
        Product validated = validate(productId, sellerId, name, description, price, stock, active);
        return products.save(validated);
    }

    public long saveAdminProduct(long productId, long sellerId, String name, String description,
                                 BigDecimal price, int stock) throws SQLException {
        boolean active = productId == 0 || products.findById(productId)
                .orElseThrow(() -> new IllegalArgumentException("Product was not found.")).active();
        Product validated = validate(productId, sellerId, name, description, price, stock, active);
        return products.saveAsAdmin(validated);
    }

    private static Product validate(long productId, long sellerId, String name, String description,
                                    BigDecimal price, int stock, boolean active) {
        String cleanName = name == null ? "" : name.trim();
        String cleanDescription = description == null ? "" : description.trim();
        if (sellerId <= 0) throw new IllegalArgumentException("A seller account is required.");
        if (productId < 0) throw new IllegalArgumentException("Product id is invalid.");
        if (cleanName.isBlank() || cleanName.length() > 180) {
            throw new IllegalArgumentException("Product name is required and must be at most 180 characters.");
        }
        if (cleanDescription.isBlank() || cleanDescription.length() > 10_000) {
            throw new IllegalArgumentException("Product description is required and must be at most 10,000 characters.");
        }
        if (price == null || price.signum() < 0 || price.scale() > 2 || price.precision() > 12) {
            throw new IllegalArgumentException("Price must be a non-negative amount with up to two decimal places.");
        }
        if (stock < 0) throw new IllegalArgumentException("Inventory cannot be negative.");
        return new Product(productId, sellerId, cleanName, cleanDescription, price, stock, active);
    }
}
