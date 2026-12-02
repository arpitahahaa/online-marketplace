# Application architecture

The browser interface runs in an embedded Tomcat server. Servlets handle requests, services validate business rules, and repositories isolate JDBC and SQL.

```mermaid
flowchart LR
    B[Browser] --> T[Embedded Tomcat]
    T --> S[Servlets\nMarketplaceServlet · AssetsServlet]
    S --> V[Services\nAuthService · ProductService]
    V --> D[Repositories\nUser · Product · Order · Buyer · Dashboard]
    D --> DB[(H2 locally or MySQL via JDBC)]
    DB --> TBL[Tables\nusers · products · orders · order_items\nwishlist · views · addresses · activity]
```

## Request flow

1. The user interface collects input and identifies the signed-in account.
2. Services validate values and apply role-specific rules.
3. Repository classes execute parameterized JDBC statements.
4. Checkout locks requested products, splits mixed-seller carts into seller orders, reduces inventory, saves order-item and delivery snapshots, and records activity in one transaction.

Keeping SQL in repositories and validation in services makes role boundaries and checkout behavior easier to review.
