# Database design

The project uses MySQL tables for accounts, products, inventory, orders, buyer features, and the admin activity feed.

```mermaid
erDiagram
    USERS ||--o{ PRODUCTS : lists
    USERS ||--o{ ORDERS : buys
    USERS ||--o{ ORDERS : fulfills
    ORDERS ||--|{ ORDER_ITEMS : contains
    PRODUCTS ||--o{ ORDER_ITEMS : snapshot_source
    USERS ||--o{ WISHLIST_ITEMS : saves
    PRODUCTS ||--o{ WISHLIST_ITEMS : appears_in
    USERS ||--o{ PRODUCT_VIEWS : views
    PRODUCTS ||--o{ PRODUCT_VIEWS : viewed
    USERS ||--o{ CUSTOMER_ADDRESSES : owns
    USERS ||--o{ CUSTOMER_PAYMENT_METHODS : owns
    USERS ||--o{ ACTIVITY_LOG : triggers

    USERS {
        bigint id PK
        varchar name
        varchar email UK
        varchar password_hash
        enum role
        boolean active
    }
    PRODUCTS {
        bigint id PK
        bigint seller_id FK
        varchar name
        decimal price
        int stock
        boolean active
    }
    ORDERS {
        bigint id PK
        bigint buyer_id FK
        bigint seller_id FK
        decimal total
        enum status
        varchar delivery_recipient
        varchar delivery_address
        timestamp created_at
    }
    ORDER_ITEMS {
        bigint id PK
        bigint order_id FK
        bigint product_id FK
        varchar product_name
        decimal unit_price
        int quantity
    }
```

Order items copy the product name and unit price at checkout. This preserves the receipt if a seller later edits a listing. Product rows are locked during checkout so two buyers cannot both purchase stock that is no longer available.

Checkout also copies the selected buyer address onto the order. Later changes to the address book do not change an existing order's destination.

The local demo stores only an opaque `local-demo-*` marker and a `DEMO_UPI` or `DEMO_CARD` label in `customer_payment_methods`. It does not store a payment-provider token, card number, bank detail, or credential, and it does not process payments. The existing `provider_token` column is reused only to satisfy the starter schema; its value is not sent to a payment provider. Real payment processing is outside this project scope.
