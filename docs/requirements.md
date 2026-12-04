# Review 2 requirements and evidence

This project is a Java web application built with Servlets and JDBC, so the **Java Web Based Projects** rubric in the current challenge brief applies. The separate GUI rubric describes Servlet implementation and is inconsistent with its “GUI” label; this browser-based project should be assessed against the Java Web rubric.

## Review 2 project requirements

| Requirement | Project evidence |
|---|---|
| Project structure | Java sources are organized into `config`, `dao`, `domain`, `security`, `service`, and `web` packages. |
| Database design and connectivity | H2 and MySQL schemas, JDBC repositories, prepared statements, and transactional checkout are included. |
| UI, aesthetics, and responsiveness | The interface uses shared CSS with responsive product grids, forms, tables, and dashboards. |
| Presentation visuals | The deck in `submission/Online Marketplace Presentation Revised.pptx` includes architecture, database, checkout flow, buyer payment and price alerts, seller/admin workflows, and the verified four-test result. |
| Public project repository | The source repository is public and the setup instructions are in `README.md`. |
| Code quality | Services, repositories, and domain records separate validation, data access, and presentation. Four automated tests passed, and GitHub Actions is configured to run `clean verify` on pushes and pull requests to `main`. |

## Current Java Web rubric — 17 marks

| Criterion | Marks | Evidence / remaining action |
|---|---:|---|
| Code quality and testing | 10 | Modular Java 17 Servlet/JDBC code. `mvn --batch-mode --no-transfer-progress verify` succeeded locally on 5 December 2026: 4 tests passed, with 0 failures, errors, or skips. The first GitHub Actions run should be checked after the latest push. |
| Teamwork and collaboration | 5 | Add actual member names, responsibilities, and evidence such as commits, reviews, or meeting notes. This section must be completed by the team; do not invent contributions. |
| Innovation / extra effort | 2 | Multi-seller checkout, wishlist price-change notices, recently viewed products, seller inventory and sales charts, low-stock alerts, and admin activity updates. |

## Implemented marketplace workflows

- **Buyer:** browse, search, filter, sort, save favorites, see wishlist price changes, manage account details and delivery addresses, add demo payment choices, checkout, and track orders.
- **Seller:** manage listings and stock, process orders, see low-stock alerts, inspect stock levels in a chart, and view monthly sales.
- **Admin:** manage accounts, products, and orders; the activity panel checks for new events every three seconds without reloading the whole page.

## Safe demo payment behavior

Cash on delivery is available. UPI and card entries are demo choices only: they record the selected method with an opaque local identifier, do not connect to a payment provider, and never ask for card or bank credentials. Do not enter real payment details.

## Database upgrades

The H2 startup schema adds the wishlist saved-price column and fills it for older local wishlist entries. For an existing MySQL database created from an older version of `schema.sql`, run `src/main/resources/db/schema-mysql-upgrade.sql` once before starting the new app. Fresh MySQL databases can use the updated `schema.sql` directly.

## Submission checklist

- Check the GitHub Actions run after the latest push and re-run `mvn --batch-mode --no-transfer-progress verify` after any further code edits.
- Add the real team contribution details and supporting evidence.
- Check that the presentation and public repository links open for reviewers.
- Submit the presentation and repository URL through the instructor’s form. The challenge page listed 30 November 2026 as its deadline; confirm whether late submissions are accepted.

See [`review2-verification.md`](review2-verification.md) for the detailed evidence and remaining submission items.
