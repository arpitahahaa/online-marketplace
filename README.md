# Online Marketplace

A role-based Java e-commerce project using Java 17, Servlets, JDBC, and a responsive web interface.

## Current data model

Buyers can search and filter products, shop from a cart, save favorites, manage profile and delivery addresses, and track order status and delivery details. Sellers can manage listings and inventory, process orders, and review low-stock alerts and monthly sales. Admins can create and edit accounts, manage products, review all orders, and monitor recent activity. Removing users or products archives them so existing order history stays readable.

Source is organized into `domain`, `dao`, `service`, `security`, and `config` packages. JDBC queries use prepared statements; checkout splits a multi-seller cart into seller-specific orders and updates all product stock in one transaction.

## Run locally

The app starts with an embedded Tomcat server and an embedded H2 database. No separate Tomcat or MySQL installation is needed for a local demonstration.

1. Install Java 17 or later. Maven 3.9 or later is also needed if the project has not already been built.
2. Double-click `Start Marketplace.bat`. It builds the app, starts it in the background, and opens the shop in your browser. You can also run `.\run.ps1` from PowerShell to keep the server attached to that window.
3. When finished, double-click `Stop Marketplace.bat`. The start and stop files use port 8080.
4. If startup fails, check `logs\marketplace.err.log`.

The local database file is created at `data/marketplace`. Existing H2 installations are upgraded when the app starts. On first launch, the app creates demo admin, seller, and buyer accounts with unique randomly generated passwords and prints them to `logs\marketplace.out.log`. Keep that local log private. The passwords are shown only when the accounts are first created; deleting the local `data` folder resets the demo database and generates new ones.

New public registrations create buyer accounts. Seller and admin accounts are provisioned separately. Buyers add a delivery address in Account before their first checkout. The demo uses cash on delivery and does not collect card details.

## Use MySQL instead

Run `src/main/resources/db/schema.sql` in MySQL 8 or later, then set `DB_URL`, `DB_USER`, and `DB_PASSWORD` before starting the app. For example, `DB_URL=jdbc:mysql://localhost:3306/marketplace?serverTimezone=UTC`. The default local run uses H2; the included schema and repositories use JDBC.

## Submission preparation

The classroom demo supports cash on delivery; it does not collect or store card numbers. The project presentation is in `submission/Online Marketplace Presentation Revised.pptx`. Add your public GitHub repository URL to the final submission and check that reviewers can access it.
