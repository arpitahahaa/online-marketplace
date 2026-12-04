# Online Marketplace

A role-based Java e-commerce project using Java 17, Servlets, JDBC, and a responsive web interface.

## Current data model

Buyers can search and filter products, shop from a cart, save favorites and see price changes since saving them, manage profile and delivery addresses, select a demo payment choice, and track order status and delivery details. Sellers can manage listings and inventory, process orders, review low-stock alerts, view stock levels in a chart, and inspect monthly sales. Admins can create and edit accounts, manage products, review all orders, and receive activity updates without reloading the dashboard. Removing users or products archives them so existing order history stays readable.

Source is organized into `domain`, `dao`, `service`, `security`, and `config` packages. JDBC queries use prepared statements; checkout splits a multi-seller cart into seller-specific orders and updates all product stock in one transaction.

## Run locally

The app starts with an embedded Tomcat server and an embedded H2 database. No separate Tomcat or MySQL installation is needed for a local demonstration.

1. Install Java 17 or later. Maven 3.9 or later is also needed if the project has not already been built.
2. Double-click `Start Marketplace.bat`. It builds the app, starts it in the background, and opens the shop in your browser. You can also run `.\run.ps1` from PowerShell to keep the server attached to that window.
3. When finished, double-click `Stop Marketplace.bat`. The start and stop files use port 8080.
4. If startup fails, check `logs\marketplace.err.log`.

The local database file is created at `data/marketplace`. Existing H2 installations are upgraded when the app starts. On first launch, the app creates demo admin, seller, and buyer accounts with unique randomly generated passwords and prints them to `logs\marketplace.out.log`. Keep that local log private. The passwords are shown only when the accounts are first created; deleting the local `data` folder resets the demo database and generates new ones.

New public registrations create buyer accounts. Seller and admin accounts are provisioned separately. Buyers add a delivery address in Account before their first checkout. Cash on delivery is available. UPI and card entries are demo choices only: the app records a selection but does not connect to a payment provider, charge money, or ask for card or bank credentials. Never enter real payment details.

## Run the checks

Run `mvn --batch-mode --no-transfer-progress verify` to compile the project, execute the automated tests, and package the runnable application. The tests use an isolated in-memory H2 database and do not use the local demo data file. Verified on 5 December 2026: build succeeded; 4 tests passed with 0 failures, errors, or skips. GitHub Actions runs the same check for pushes and pull requests to `main`.

## Use MySQL instead

Run `src/main/resources/db/schema.sql` in MySQL 8 or later, then set `DB_URL`, `DB_USER`, and `DB_PASSWORD` before starting the app. For an existing MySQL database from an older project version, run `src/main/resources/db/schema-mysql-upgrade.sql` once first. For example, `DB_URL=jdbc:mysql://localhost:3306/marketplace?serverTimezone=UTC`. The default local run uses H2; the included schema and repositories use JDBC.

## Submission preparation

The classroom demo supports cash on delivery; it does not collect or store card numbers. The project presentation is in `submission/Online Marketplace Presentation Revised.pptx`. Review the evidence and remaining submission items in [`docs/review2-verification.md`](docs/review2-verification.md). The Java Web rubric also requires real team contribution evidence; add member names, responsibilities, and actual collaboration records before submitting. The challenge page listed 30 November 2026 as the deadline, so confirm that late submissions are accepted.

Repository: https://github.com/arpitahahaa/online-marketplace
