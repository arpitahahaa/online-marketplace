-- Run once against an existing MySQL database created before wishlist price tracking.
ALTER TABLE wishlist_items
    ADD COLUMN saved_price DECIMAL(12,2) NOT NULL DEFAULT 0 AFTER product_id;

UPDATE wishlist_items AS w
JOIN products AS p ON p.id = w.product_id
SET w.saved_price = p.price
WHERE w.saved_price = 0;

-- Payment methods were unused in older releases, so saved demo option labels should be unique per buyer.
ALTER TABLE customer_payment_methods
    ADD UNIQUE KEY uq_payment_methods_buyer_label (buyer_id, label);
