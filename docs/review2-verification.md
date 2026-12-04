# Review 2 readiness and verification

This project is a browser-based Java Servlet/JDBC application. The Java Web Based Projects rubric in the supplied challenge brief applies.

## Evidence in the repository

- **Project structure:** Java code is separated into `config`, `dao`, `domain`, `security`, `service`, and `web` packages.
- **Database design and connectivity:** H2 and MySQL schemas are included. JDBC repositories use prepared statements, and multi-seller checkout updates orders and stock in a transaction. The MySQL upgrade script documents the wishlist schema change.
- **User interface:** Shared CSS supports the shop, forms, tables, and role-specific dashboards across screen sizes. Buyer, seller, and admin workflows are implemented.
- **Presentation:** `submission/Online Marketplace Presentation Revised.pptx` contains architecture, database, and checkout flow diagrams, current buyer/seller/admin workflows, and the four-test result.
- **Automated checks:** `mvn --batch-mode --no-transfer-progress verify` completed successfully on 5 December 2026: 4 tests passed, with 0 failures, 0 errors, and 0 skipped. The tests use an isolated in-memory H2 database.
- **Continuous integration:** `.github/workflows/ci.yml` runs `mvn --batch-mode --no-transfer-progress clean verify` on pushes and pull requests to `main`, and supports manual dispatch. Check the workflow run for this commit before citing a hosted CI result.
- **Public repository and setup:** The repository is public. `README.md` explains Java/Maven requirements, start and stop files, local demo data, database configuration, and safe demo payment behavior.

## Java Web rubric evidence

| Criterion | Marks | Current evidence and remaining work |
|---|---:|---|
| Code quality and testing | 10 | Modular Java 17 Servlet/JDBC code and the passing four-test local verification above. Confirm the hosted GitHub Actions result after the latest push. |
| Teamwork and collaboration | 5 | The team must add actual member names, responsibilities, and evidence such as authored commits, reviews, or meeting notes. Those facts were not supplied, so this section is intentionally left for the team. |
| Innovation / extra effort | 2 | Multi-seller checkout, wishlist price-change notices, seller stock charts and low-stock alerts, buyer order tracking, and live admin activity updates. |

## Before submitting

1. Add the real team contribution details and supporting evidence to the presentation or repository.
2. Open the public repository and presentation links from a reviewer account or signed-out browser.
3. The challenge page listed **30 November 2026** as the submission deadline. The current date is **5 December 2026**; ask the instructor whether late submissions are accepted before relying on eligibility.
4. Submit the presentation and repository URL through the instructor's form if late submission is permitted.
