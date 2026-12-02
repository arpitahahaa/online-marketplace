# Requirements and implementation map

This document maps the assignment brief to the implemented Java web marketplace. The Servlet web rubric applies to this online platform; the separate Java GUI rubric is for desktop applications.

## Roles and workflows

| Role | Assignment requirement | Shared project support |
|---|---|---|
| Buyer | Browse, search, filter, and sort products | `ProductRepository.findActive` |
| Buyer | Purchase and track orders and delivery details | `OrderRepository.placeOrder` and buyer order queries |
| Buyer | Wishlist and recently viewed products | `BuyerRepository` |
| Buyer | Account details, delivery addresses, default address, and COD payment option | `/account`, `/checkout`, `BuyerRepository`, and order delivery snapshots |
| Seller | List products and manage inventory | `ProductService` and `ProductRepository` |
| Seller | Process orders | `OrderRepository.updateStatus` |
| Seller | Low-stock alerts and sales trends | `DashboardRepository` |
| Admin | Create/edit/remove users and add/edit/archive products | Admin dashboard, `AuthService`, `ProductService`, and repositories |
| Admin | View orders and system activity | `OrderRepository` and `ActivityRepository` |

## Design choices to state in the presentation

- Public registration creates buyer accounts. Admins provision seller and admin accounts.
- A cart may contain products from multiple sellers. Checkout creates one fulfillment order per seller while committing all inventory changes together.
- Payment is modeled as cash on delivery for the classroom MVP; no card number is stored.
- Checkout locks product rows and decrements inventory inside the same transaction as order creation.
- Product and user removal is represented by an inactive flag so old orders remain readable.
- Checkout requires an address owned by the signed-in buyer and snapshots the recipient and destination onto the order.
- Admin and seller order changes are role-checked; seller changes follow the allowed fulfillment sequence.

## Rubric evidence to include

- **Problem understanding and solution design (8):** role workflows, request flow, security boundaries, and database relationship diagram.
- **Core Java concepts (10):** domain records/enums, service validation, generic repository interface, cart collections, PBKDF2 password hashing, and exception handling.
- **Database integration with JDBC (8):** prepared statements, repository classes, generated keys, transactions, rollback, and row locking during checkout.
- **Servlets and web integration (7):** embedded Tomcat, Servlet routes, session authentication, CSRF protection, role checks, and responsive HTML/CSS.
- **Separate GUI rubric:** not applicable to this browser-based Servlet project. It would require a desktop Java GUI and explicit GUI-focused concurrency evidence.

## Suggested presentation order

1. Problem and roles
2. Main buyer, seller, and admin workflows
3. Architecture and project structure
4. Database design and JDBC transaction flow
5. Buyer, seller, and admin workflows, supported by the editable diagrams in the project presentation
6. Rubric mapping, setup instructions, and repository link
