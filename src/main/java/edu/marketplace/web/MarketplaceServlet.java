package edu.marketplace.web;

import edu.marketplace.dao.ActivityRepository;
import edu.marketplace.dao.BuyerRepository;
import edu.marketplace.dao.DashboardRepository;
import edu.marketplace.dao.OrderRepository;
import edu.marketplace.dao.ProductRepository;
import edu.marketplace.dao.UserRepository;
import edu.marketplace.domain.BuyerAddress;
import edu.marketplace.domain.CartLine;
import edu.marketplace.domain.OrderStatus;
import edu.marketplace.domain.OrderSummary;
import edu.marketplace.domain.Product;
import edu.marketplace.domain.Role;
import edu.marketplace.domain.SavedPaymentMethod;
import edu.marketplace.domain.SalesByMonth;
import edu.marketplace.domain.UserAccount;
import edu.marketplace.domain.WishlistEntry;
import edu.marketplace.service.AuthService;
import edu.marketplace.service.ProductService;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class MarketplaceServlet extends HttpServlet {
    private final UserRepository users = new UserRepository();
    private final ProductRepository products = new ProductRepository();
    private final OrderRepository orders = new OrderRepository();
    private final BuyerRepository buyers = new BuyerRepository();
    private final ActivityRepository activity = new ActivityRepository();
    private final DashboardRepository dashboards = new DashboardRepository();
    private final AuthService auth = new AuthService(users);
    private final ProductService productService = new ProductService(products);

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String path = path(request);
        try {
            if (expireInactiveSession(request, response)) return;
            if ("/admin/activity/updates".equals(path)) {
                adminActivityUpdates(request, response);
                return;
            }
            String body = switch (path) {
                case "/", "/shop" -> home(request);
                case "/product" -> productPage(request);
                case "/login" -> loginPage(request);
                case "/register" -> registerPage(request);
                case "/cart" -> cartPage(request);
                case "/checkout" -> checkoutPage(request);
                case "/orders" -> ordersPage(request, response);
                case "/wishlist" -> wishlistPage(request, response);
                case "/account" -> accountPage(request, response);
                case "/seller" -> sellerPage(request, response);
                case "/admin" -> adminPage(request, response);
                default -> null;
            };
            if (body == null) { if (!response.isCommitted()) response.sendError(HttpServletResponse.SC_NOT_FOUND); return; }
            writePage(response, request, title(path), body);
        } catch (SQLException ex) {
            getServletContext().log("Marketplace database operation failed", ex);
            flash(request.getSession(), "The database could not complete that request.");
            response.sendRedirect("/");
        } catch (IllegalArgumentException ex) {
            flash(request.getSession(), ex.getMessage());
            response.sendRedirect("/");
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        request.setCharacterEncoding("UTF-8");
        HttpSession session = request.getSession();
        String path = path(request);
        try {
            if (expireInactiveSession(request, response)) return;
            if (!validCsrf(request, session)) { response.sendError(HttpServletResponse.SC_FORBIDDEN); return; }
            switch (path) {
                case "/login" -> login(request, response);
                case "/register" -> register(request, response);
                case "/logout" -> logout(request, response);
                case "/cart/add" -> addToCart(request, response);
                case "/cart/update" -> updateCart(request, response);
                case "/cart/remove" -> removeFromCart(request, response);
                case "/checkout" -> checkout(request, response);
                case "/wishlist/toggle" -> toggleWishlist(request, response);
                case "/admin/user/create" -> adminCreateUser(request, response);
                case "/account/profile" -> updateProfile(request, response);
                case "/account/address/add" -> addAddress(request, response);
                case "/account/address/remove" -> removeAddress(request, response);
                case "/account/address/default" -> defaultAddress(request, response);
                case "/account/payment/add" -> addPaymentMethod(request, response);
                case "/account/payment/remove" -> removePaymentMethod(request, response);
                case "/seller/product/save" -> saveProduct(request, response);
                case "/seller/product/archive" -> archiveSellerProduct(request, response);
                case "/seller/order/status" -> sellerOrderStatus(request, response);
                case "/admin/user/active" -> adminUserActive(request, response);
                case "/admin/user/edit" -> adminUserEdit(request, response);
                case "/admin/product/save" -> adminSaveProduct(request, response);
                case "/admin/product/active" -> adminProductActive(request, response);
                case "/admin/order/status" -> adminOrderStatus(request, response);
                default -> response.sendError(HttpServletResponse.SC_NOT_FOUND);
            }
        } catch (SQLException ex) {
            getServletContext().log("Marketplace database operation failed", ex);
            flash(session, "The database could not complete that request.");
            response.sendRedirect(safeReturn(request));
        } catch (IllegalArgumentException ex) {
            flash(session, ex.getMessage());
            response.sendRedirect(safeReturn(request));
        }
    }

    private String home(HttpServletRequest request) throws SQLException {
        String search = request.getParameter("q");
        if (search != null && search.length() > 120) throw new IllegalArgumentException("Search text must be 120 characters or fewer.");
        BigDecimal minimum = optionalPrice(request.getParameter("minPrice"), "Minimum price");
        BigDecimal maximum = optionalPrice(request.getParameter("maxPrice"), "Maximum price");
        if (minimum != null && maximum != null && minimum.compareTo(maximum) > 0) {
            throw new IllegalArgumentException("Minimum price must not exceed maximum price.");
        }
        boolean availableOnly = "true".equals(request.getParameter("inStock"));
        String sort = switch (request.getParameter("sort") == null ? "" : request.getParameter("sort")) {
            case "name", "price-low", "price-high" -> request.getParameter("sort");
            default -> "newest";
        };
        List<Product> items = products.findActive(search, minimum, maximum, availableOnly, sort);
        StringBuilder html = new StringBuilder("<section class='hero'><div class='hero-copy'><p class='eyebrow'>Good things, thoughtfully found</p>"
                + "<h1>Find your next<br>everyday favorite.</h1><p>Shop small collections from independent sellers. Browse, discover, and keep track of what you love.</p>"
                + "<div class='hero-actions'><a class='btn' href='#collection'>Explore the collection</a><a class='btn btn-secondary' href='/register'>Join Marketly</a></div></div></section>");
        html.append("<section id='collection'><div class='section-head'><div><p class='eyebrow'>The marketplace</p><h2>Explore the collection</h2></div><span class='muted'>")
                .append(items.size()).append(" items</span></div>");
        html.append("<form class='search filters' method='get' action='/'><label class='field'><span>Search</span><input name='q' aria-label='Search products' placeholder='Name or description' value='")
                .append(Html.escape(search)).append("'></label>")
                .append(Html.input("Minimum price (₹)", "minPrice", "number", request.getParameter("minPrice"), false))
                .append(Html.input("Maximum price (₹)", "maxPrice", "number", request.getParameter("maxPrice"), false))
                .append("<label class='field'><span>Sort by</span><select name='sort'>")
                .append(option("newest", "Newest", sort)).append(option("name", "Name", sort))
                .append(option("price-low", "Price: low to high", sort)).append(option("price-high", "Price: high to low", sort))
                .append("</select></label><label class='check-field'><input type='checkbox' name='inStock' value='true'")
                .append(availableOnly ? " checked" : "").append("> In stock only</label>")
                .append("<div class='filter-actions'><button class='btn' type='submit'>Apply filters</button><a href='/'>Clear</a></div></form>");
        if (items.isEmpty()) html.append("<div class='empty'>No products found. Try another search.</div>");
        else {
            html.append("<div class='product-grid'>");
            for (Product product : items) html.append(productCard(product, request));
            html.append("</div>");
        }
        return html.append("</section>").toString();
    }

    private String productPage(HttpServletRequest request) throws SQLException {
        long id = number(request.getParameter("id"), 0);
        Product product = products.findById(id).filter(Product::active).orElse(null);
        if (product == null) return "<div class='empty'><h2>Product not found</h2><a class='btn' href='/'>Back to shop</a></div>";
        UserAccount user = currentUser(request);
        if (user != null && user.role() == Role.BUYER) {
            buyers.recordProductView(user.id(), id);
            activity.log(user.id(), "PRODUCT_VIEWED", "Buyer viewed product #" + id + ".");
        }
        StringBuilder html = new StringBuilder("<p class='eyebrow'><a href='/'>Shop</a> / Product details</p><div class='detail-grid'>")
                .append("<div class='detail-art'>✳</div><div class='detail-copy'><p class='eyebrow'>Independent seller</p><h1>")
                .append(Html.escape(product.name())).append("</h1><p class='muted'>").append(Html.escape(product.description()))
                .append("</p><p class='product-price'>").append(price(product.price())).append("</p><p>")
                .append(product.stock() > 0 ? "<span class='pill'>In stock · " + product.stock() + " available</span>" : "<span class='pill low'>Out of stock</span>")
                .append("</p><div class='hero-actions'>");
        if (product.stock() > 0) html.append(addForm(product.id(), request.getSession(), "Add to cart"));
        if (user != null && user.role() == Role.BUYER) html.append(wishlistForm(product.id(), request.getSession(),
                buyers.isInWishlist(user.id(), product.id()) ? "Remove saved item" : "Save to wishlist", "/product?id=" + product.id()));
        return html.append("</div></div></div>").toString();
    }

    private String loginPage(HttpServletRequest request) {
        StringBuilder b = new StringBuilder("<div class='auth-wrap'><div class='auth-card'><p class='eyebrow'>Welcome back</p><h1>Sign in</h1><p class='muted'>Use a buyer, seller, or admin demo account.</p>")
                .append("<form method='post' action='/login'>").append(Html.csrfInput(request.getSession()))
                .append(Html.input("Email", "email", "email", "", true))
                .append(Html.input("Password", "password", "password", "", true))
                .append(Html.button("Sign in", "btn")).append("</form><p class='subtle'>New to Marketly? <a href='/register'>Create a buyer account</a>.</p></div></div>");
        return b.toString();
    }

    private String registerPage(HttpServletRequest request) {
        return "<div class='auth-wrap'><div class='auth-card'><p class='eyebrow'>Join the marketplace</p><h1>Create your account</h1>"
                + "<p class='muted'>Buyer accounts can browse, shop, and track orders. Seller and admin accounts are provisioned separately.</p>"
                + "<form method='post' action='/register'>" + Html.csrfInput(request.getSession())
                + Html.input("Your name", "name", "text", "", true)
                + Html.input("Email", "email", "email", "", true)
                + Html.input("Password (at least 8 characters)", "password", "password", "", true)
                + Html.button("Create account", "btn") + "</form></div></div>";
    }

    private String cartPage(HttpServletRequest request) throws SQLException {
        Map<Long, Integer> cart = cart(request.getSession());
        if (cart.isEmpty()) return "<div class='empty'><p class='eyebrow'>Your cart</p><h2>Nothing in your cart yet</h2><p>Browse the collection to find something you love.</p><a class='btn' href='/'>Browse products</a></div>";
        StringBuilder rows = new StringBuilder();
        BigDecimal total = BigDecimal.ZERO;
        List<Long> stale = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : cart.entrySet()) {
            Optional<Product> found = products.findById(entry.getKey());
            if (found.isEmpty() || !found.get().active()) { stale.add(entry.getKey()); continue; }
            Product p = found.get();
            BigDecimal line = p.price().multiply(BigDecimal.valueOf(entry.getValue()));
            total = total.add(line);
            rows.append("<tr><td><a href='/product?id=").append(p.id()).append("'>").append(Html.escape(p.name()))
                    .append("</a></td><td>").append(price(p.price())).append("</td><td><form class='inline-form' method='post' action='/cart/update'>")
                    .append(Html.csrfInput(request.getSession())).append("<input type='hidden' name='productId' value='").append(p.id())
                    .append("'><input style='width:78px' type='number' min='1' max='").append(Math.max(1, p.stock()))
                    .append("' name='quantity' value='").append(entry.getValue()).append("'><button class='btn btn-small' type='submit'>Update</button></form></td><td>")
                    .append(price(line)).append("</td><td><form method='post' action='/cart/remove'>").append(Html.csrfInput(request.getSession()))
                    .append("<input type='hidden' name='productId' value='").append(p.id()).append("'><button class='btn btn-small btn-danger' type='submit'>Remove</button></form></td></tr>");
        }
        stale.forEach(cart::remove);
        if (rows.isEmpty()) return "<div class='empty'>Your cart items are no longer available. <a href='/'>Return to shop</a></div>";
        return "<div class='toolbar'><div><p class='eyebrow'>Ready when you are</p><h1>Your cart</h1></div><a href='/'>Continue shopping</a></div>"
                + "<div class='panel table-wrap'><table><thead><tr><th>Item</th><th>Price</th><th>Quantity</th><th>Subtotal</th><th></th></tr></thead><tbody>"
                + rows + "</tbody></table><div class='panel-head' style='margin:18px 0 0'><strong>Total</strong><strong>" + price(total)
                + "</strong></div><a class='btn' href='/checkout'>Continue to checkout</a></div>";
    }

    private String checkoutPage(HttpServletRequest request) throws SQLException {
        UserAccount user = currentUser(request);
        if (user == null) return signInPrompt("Sign in as a buyer to checkout.");
        if (user.role() != Role.BUYER) return "<div class='empty'>Checkout is available to buyer accounts.</div>";
        Map<Long, Integer> cart = cart(request.getSession());
        if (cart.isEmpty()) return "<div class='empty'>Your cart is empty. <a href='/'>Browse products</a></div>";
        List<BuyerAddress> addresses = buyers.findAddresses(user.id());
        if (addresses.isEmpty()) return "<section class='panel'><h1>Add a delivery address</h1><p>Save an address before placing your order.</p><a class='btn' href='/account'>Open address book</a></section>";
        BigDecimal total = BigDecimal.ZERO;
        StringBuilder items = new StringBuilder("<ul class='order-lines'>");
        for (Map.Entry<Long, Integer> entry : cart.entrySet()) {
            Product p = products.findById(entry.getKey()).filter(Product::active).orElse(null);
            if (p == null) continue;
            BigDecimal line = p.price().multiply(BigDecimal.valueOf(entry.getValue())); total = total.add(line);
            items.append("<li>").append(entry.getValue()).append(" × ").append(Html.escape(p.name())).append(" — ").append(price(line)).append("</li>");
        }
        items.append("</ul>");
        StringBuilder addressOptions = new StringBuilder("<option value='' disabled")
                .append(addresses.stream().noneMatch(BuyerAddress::defaultAddress) ? " selected" : "")
                .append(">Choose a delivery address</option>");
        for (BuyerAddress address : addresses) {
            addressOptions.append("<option value='").append(address.id()).append("'")
                    .append(address.defaultAddress() ? " selected" : "").append(">")
                    .append(Html.escape(address.label())).append(" — ").append(Html.escape(address.recipientName()))
                    .append(", ").append(Html.escape(address.addressLine())).append(", ")
                    .append(Html.escape(address.city())).append(" ").append(Html.escape(address.postalCode()))
                    .append("</option>");
        }
        List<SavedPaymentMethod> savedMethods = buyers.findDemoPaymentMethods(user.id());
        StringBuilder paymentOptions = new StringBuilder("<option value='CASH_ON_DELIVERY' selected>Cash on delivery</option>");
        for (SavedPaymentMethod method : savedMethods) {
            paymentOptions.append("<option value='").append(Html.escape(method.code())).append("'>")
                    .append(Html.escape(method.displayName())).append("</option>");
        }
        return "<div class='toolbar'><div><p class='eyebrow'>Almost there</p><h1>Review your order</h1></div><a href='/cart'>Edit cart</a></div>"
                + "<section class='panel'><div class='panel-head'><h2>Order summary</h2><span class='pill neutral'>Payment selected below</span></div>" + items
                + "<div class='panel-head'><strong>Order total</strong><strong>" + price(total) + "</strong></div>"
                + "<form method='post' action='/checkout'>" + Html.csrfInput(request.getSession())
                + "<label class='field'><span>Delivery address</span><select name='addressId' required>" + addressOptions + "</select></label>"
                + "<label class='field'><span>Payment method</span><select name='paymentMethod'>" + paymentOptions + "</select></label>"
                + "<p class='subtle'>Demo UPI and card selections are recorded for the project demo only. No payment is processed and no card details are collected.</p>"
                + Html.button("Place order", "btn") + "</form></section>";
    }

    private String ordersPage(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount user = requireRole(request, response, Role.BUYER);
        if (user == null) return null;
        List<OrderSummary> list = orders.findForBuyer(user.id());
        StringBuilder b = new StringBuilder("<div class='toolbar'><div><p class='eyebrow'>Your purchases</p><h1>Order history</h1></div></div>");
        if (list.isEmpty()) return b.append("<div class='empty'>No orders yet. <a href='/'>Start browsing</a></div>").toString();
        for (OrderSummary order : list) b.append(orderCard(order));
        return b.toString();
    }

    private String wishlistPage(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount user = requireRole(request, response, Role.BUYER);
        if (user == null) return null;
        List<WishlistEntry> list = buyers.findWishlist(user.id());
        StringBuilder b = new StringBuilder("<div class='toolbar'><div><p class='eyebrow'>Saved for later</p><h1>Your wishlist</h1></div></div>");
        if (list.isEmpty()) return b.append("<div class='empty'>Your wishlist is empty. Save products while browsing.</div>").toString();
        b.append("<div class='product-grid'>");
        for (WishlistEntry entry : list) {
            Product p = entry.product();
            b.append("<article class='product-card'><a class='product-info' href='/product?id=").append(p.id()).append("'><h3>")
                    .append(Html.escape(p.name())).append("</h3><p>").append(Html.escape(p.description())).append("</p><span class='product-price'>")
                    .append(price(p.price())).append("</span></a>");
            int comparison = p.price().compareTo(entry.savedPrice());
            if (comparison < 0) b.append("<p class='price-change price-down'>Price dropped from ").append(price(entry.savedPrice())).append(" since you saved it.</p>");
            else if (comparison > 0) b.append("<p class='price-change'>Price changed from ").append(price(entry.savedPrice())).append(" since you saved it.</p>");
            else b.append("<p class='price-change subtle'>Price unchanged since saved.</p>");
            b.append("<div class='product-info'>").append(wishlistForm(p.id(), request.getSession(), "Remove from wishlist", "/wishlist"))
                    .append("</div></article>");
        }
        return b.append("</div>").toString();
    }

    private String accountPage(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount user = requireRole(request, response, Role.BUYER);
        if (user == null) return null;
        List<BuyerAddress> addresses = buyers.findAddresses(user.id());
        List<SavedPaymentMethod> paymentMethods = buyers.findDemoPaymentMethods(user.id());
        List<Product> recent = buyers.findRecentlyViewed(user.id(), 6);
        StringBuilder b = new StringBuilder("<div class='toolbar'><div><p class='eyebrow'>Your details</p><h1>Account overview</h1></div></div>")
                .append("<section class='panel'><h2>Personal details</h2><form method='post' action='/account/profile'>")
                .append(Html.csrfInput(request.getSession())).append(Html.input("Name", "name", "text", user.name(), true))
                .append(Html.input("Phone", "phone", "tel", user.phone(), false))
                .append("<label class='field'><span>Email</span><input type='email' value='").append(Html.escape(user.email())).append("' disabled></label><p class='subtle'>Email changes are disabled in this classroom version.</p>")
                .append(Html.button("Save details", "btn")).append("</form></section>");
        b.append("<div class='split'><section class='panel'><h2>Address book</h2>");
        if (addresses.isEmpty()) b.append("<p class='muted'>Add an address for your next order.</p>");
        for (BuyerAddress a : addresses) {
            b.append("<div class='address-card'><div><strong>").append(Html.escape(a.label())).append(a.defaultAddress() ? " <span class='pill'>Default</span>" : "")
                    .append("</strong><div>").append(Html.escape(a.recipientName())).append(" · ").append(Html.escape(a.addressLine())).append(", ")
                    .append(Html.escape(a.city())).append(" ").append(Html.escape(a.postalCode())).append("</div></div><div class='address-actions'>");
            if (!a.defaultAddress()) b.append("<form method='post' action='/account/address/default'>").append(Html.csrfInput(request.getSession()))
                    .append("<input type='hidden' name='addressId' value='").append(a.id()).append("'><button class='btn btn-small btn-secondary' type='submit'>Make default</button></form>");
            b.append("<form method='post' action='/account/address/remove'>").append(Html.csrfInput(request.getSession()))
                    .append("<input type='hidden' name='addressId' value='").append(a.id())
                    .append("'><button class='btn btn-small btn-danger' type='submit'>Remove</button></form></div>");
        }
        b.append("<h3>Add an address</h3><form method='post' action='/account/address/add'>").append(Html.csrfInput(request.getSession()))
                .append("<div class='form-grid'>").append(Html.input("Label", "label", "text", "Home", true))
                .append(Html.input("Recipient", "recipient", "text", user.name(), true)).append(Html.input("Address", "address", "text", "", true))
                .append(Html.input("City", "city", "text", "", true)).append(Html.input("Postal code", "postalCode", "text", "", true))
                .append("</div>").append(Html.button("Add address", "btn btn-small")).append("</form></section>")
                .append("<section class='panel'><h2>Payment methods</h2><div class='address-card'><div><strong>Cash on delivery</strong><div class='subtle'>Always available at checkout</div></div><span class='pill neutral'>Available</span></div>");
        for (SavedPaymentMethod method : paymentMethods) {
            b.append("<div class='address-card'><div><strong>").append(Html.escape(method.displayName()))
                    .append("</strong><div class='subtle'>Demo choice only · no payment credentials stored</div></div><form method='post' action='/account/payment/remove'>")
                    .append(Html.csrfInput(request.getSession())).append("<input type='hidden' name='methodId' value='").append(method.id())
                    .append("'><button class='btn btn-small btn-danger' type='submit'>Remove</button></form></div>");
        }
        b.append("<p class='subtle'>These UPI/card options only demonstrate account management. They do not process payments. Never enter real card or bank details here.</p>");
        if (paymentMethods.stream().noneMatch(method -> method.code().equals("DEMO_UPI"))) {
            b.append("<form method='post' action='/account/payment/add'>").append(Html.csrfInput(request.getSession()))
                    .append("<input type='hidden' name='method' value='DEMO_UPI'>").append(Html.button("Add demo UPI", "btn btn-small btn-secondary")).append("</form>");
        }
        if (paymentMethods.stream().noneMatch(method -> method.code().equals("DEMO_CARD"))) {
            b.append("<form method='post' action='/account/payment/add'>").append(Html.csrfInput(request.getSession()))
                    .append("<input type='hidden' name='method' value='DEMO_CARD'>").append(Html.button("Add demo card option", "btn btn-small btn-secondary")).append("</form>");
        }
        b.append("</section></div>");
        b.append("<section class='panel'><div class='panel-head'><h2>Recently viewed</h2><span class='subtle'>Your latest product views</span></div>");
        if (recent.isEmpty()) b.append("<p class='muted'>Products you open will appear here.</p>");
        else { b.append("<div class='product-grid'>"); for (Product p : recent) b.append(productCard(p, request)); b.append("</div>"); }
        return b.append("</section>").toString();
    }

    private String sellerPage(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount user = requireRole(request, response, Role.SELLER);
        if (user == null) return null;
        List<Product> ownProducts = products.findBySeller(user.id());
        List<OrderSummary> ownOrders = orders.findForSeller(user.id());
        List<Product> lowStock = dashboards.findLowStockProducts(user.id(), 5);
        List<SalesByMonth> sales = dashboards.findMonthlySales(user.id(), 6);
        BigDecimal revenue = ownOrders.stream().filter(o -> o.status() != OrderStatus.CANCELLED)
                .map(OrderSummary::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        StringBuilder b = new StringBuilder("<div class='toolbar'><div><p class='eyebrow'>Seller workspace</p><h1>Your dashboard</h1></div><span class='pill'>Store active</span></div>")
                .append("<div class='dashboard-grid'><div class='metric'><small>Active listings</small><strong>").append(ownProducts.stream().filter(Product::active).count())
                .append("</strong></div><div class='metric'><small>Orders</small><strong>").append(ownOrders.size())
                .append("</strong></div><div class='metric'><small>Recorded sales</small><strong>").append(price(revenue))
                .append("</strong></div><div class='metric'><small>Low stock</small><strong class='").append(lowStock.isEmpty() ? "" : "low-alert").append("'>").append(lowStock.size()).append("</strong></div></div>");
        b.append("<section class='panel'><div class='panel-head'><h2>Sales performance</h2><span class='subtle'>Last six months</span></div>");
        if (sales.isEmpty()) b.append("<p class='muted'>Sales will appear here after orders are placed.</p>");
        else {
            BigDecimal max = sales.stream().map(SalesByMonth::amount).max(BigDecimal::compareTo).orElse(BigDecimal.ONE);
            b.append("<div class='bar-chart'>");
            for (SalesByMonth point : sales) {
                int height = max.signum() == 0 ? 4 : Math.max(4, point.amount().multiply(BigDecimal.valueOf(100)).divide(max, 0, java.math.RoundingMode.HALF_UP).intValue());
                b.append("<div class='bar-item' title='").append(price(point.amount())).append("'><span class='bar' style='height:").append(height)
                        .append("%'></span>").append(point.month().toString()).append("</div>");
            }
            b.append("</div>");
        }
        b.append("</section><section class='panel'><div class='panel-head'><h2>Inventory overview</h2><span class='subtle'>Current stock by active listing</span></div>");
        List<Product> activeInventory = ownProducts.stream().filter(Product::active).toList();
        b.append(InventoryChart.render(activeInventory));
        b.append("<h3 style='margin-top:22px'>Low-stock alerts <span class='subtle'>(5 items or fewer)</span></h3>");
        if (lowStock.isEmpty()) b.append("<p class='muted'>No low-stock alerts.</p>");
        else { b.append("<div class='stack'>"); for (Product p : lowStock) b.append("<div class='address-card'><strong>").append(Html.escape(p.name())).append("</strong><span class='pill low'>Only ").append(p.stock()).append(" left</span></div>"); b.append("</div>"); }
        b.append("</section><section class='panel'><h2>Product listings</h2><div class='table-wrap'><table><thead><tr><th>Product</th><th>Price</th><th>Stock</th><th>Status</th><th>Update</th></tr></thead><tbody>");
        for (Product p : ownProducts) b.append("<tr><td>").append(Html.escape(p.name())).append("</td><td>").append(price(p.price())).append("</td><td>").append(p.stock())
                .append("</td><td>").append(p.active() ? "Active" : "Archived").append("</td><td><form class='inline-form' method='post' action='/seller/product/save'>")
                .append(Html.csrfInput(request.getSession())).append("<input type='hidden' name='id' value='").append(p.id()).append("'><input type='hidden' name='name' value='").append(Html.escape(p.name()))
                .append("'><input type='hidden' name='description' value='").append(Html.escape(p.description())).append("'><input style='width:90px' name='price' type='number' min='0' step='.01' value='").append(p.price())
                .append("'><input style='width:78px' name='stock' type='number' min='0' value='").append(p.stock()).append("'><button class='btn btn-small' type='submit'>Save</button></form></td></tr>");
        b.append("</tbody></table></div><h3 style='margin-top:22px'>Add a product</h3><form method='post' action='/seller/product/save'><input type='hidden' name='id' value='0'>")
                .append(Html.csrfInput(request.getSession())).append("<div class='form-grid'>").append(Html.input("Product name", "name", "text", "", true))
                .append(Html.input("Price (₹)", "price", "number", "", true)).append(Html.input("Initial stock", "stock", "number", "0", true))
                .append(Html.textarea("Description", "description", "", true)).append("</div>").append(Html.button("Create listing", "btn")).append("</form></section>");
        b.append("<section class='panel'><h2>Order management</h2>");
        if (ownOrders.isEmpty()) b.append("<p class='muted'>No orders yet.</p>");
        else { b.append("<div class='table-wrap'><table><thead><tr><th>Order</th><th>Buyer and delivery</th><th>Total</th><th>Status</th><th>Update</th></tr></thead><tbody>");
            for (OrderSummary o : ownOrders) b.append(orderRow(o, request, "/seller/order/status"));
            b.append("</tbody></table></div>"); }
        return b.append("</section>").toString();
    }

    private String adminPage(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount user = requireRole(request, response, Role.ADMIN);
        if (user == null) return "";
        DashboardRepository.AdminSummary summary = dashboards.findAdminSummary();
        List<UserAccount> allUsers = users.findAll();
        List<UserAccount> activeSellers = allUsers.stream()
                .filter(account -> account.role() == Role.SELLER && account.active()).toList();
        StringBuilder b = new StringBuilder("<div class='toolbar'><div><p class='eyebrow'>System overview</p><h1>Admin dashboard</h1></div><span class='pill'>Activity stream · checks every 3 sec</span></div>")
                .append("<div class='dashboard-grid'><div class='metric'><small>Buyers</small><strong>").append(summary.buyers())
                .append("</strong></div><div class='metric'><small>Sellers</small><strong>").append(summary.sellers())
                .append("</strong></div><div class='metric'><small>Products</small><strong>").append(summary.products())
                .append("</strong></div><div class='metric'><small>Orders</small><strong>").append(summary.orders()).append("</strong></div></div>")
                .append("<section class='panel'><div class='panel-head'><h2>User management</h2><span class='subtle'>Recorded sales ")
                .append(price(summary.sales())).append(" · removals are reversible</span></div><div class='table-wrap'><table><thead><tr><th>Name</th><th>Email</th><th>Role</th><th>State</th><th>Actions</th></tr></thead><tbody>");
        for (UserAccount account : allUsers) {
            b.append("<tr><td>").append(Html.escape(account.name())).append("</td><td>").append(Html.escape(account.email())).append("</td><td>").append(account.role())
                    .append("</td><td>").append(account.active() ? "Active" : "Removed").append("</td><td>");
            if (account.role() != Role.ADMIN) {
                b.append("<details><summary>Edit details</summary><form method='post' action='/admin/user/edit' class='admin-edit-form'>")
                        .append(Html.csrfInput(request.getSession())).append("<input type='hidden' name='id' value='").append(account.id())
                        .append("'><label class='field'><span>Name</span><input name='name' value='").append(Html.escape(account.name()))
                        .append("' required maxlength='120'></label><label class='field'><span>Email</span><input name='email' type='email' value='")
                        .append(Html.escape(account.email())).append("' required maxlength='190'></label>")
                        .append(Html.button("Save account", "btn btn-small")).append("</form>")
                        .append("<form method='post' action='/admin/user/active' class='inline-form'>").append(Html.csrfInput(request.getSession()))
                        .append("<input type='hidden' name='id' value='").append(account.id()).append("'><input type='hidden' name='active' value='").append(!account.active())
                        .append("'><button class='btn btn-small ").append(account.active() ? "btn-danger" : "").append("' type='submit'>")
                        .append(account.active() ? "Remove account" : "Restore account").append("</button></form></details>");
            }
            b.append("</td></tr>");
        }
        b.append("</tbody></table></div><h3 style='margin-top:22px'>Add a user account</h3><form method='post' action='/admin/user/create'>")
                .append(Html.csrfInput(request.getSession())).append("<div class='form-grid'>").append(Html.input("Name", "name", "text", "", true))
                .append(Html.input("Email", "email", "email", "", true)).append(Html.input("Temporary password", "password", "password", "", true))
                .append("<label class='field'><span>Role</span><select name='role'><option>BUYER</option><option>SELLER</option></select></label></div>")
                .append(Html.button("Create account", "btn btn-small")).append("</form></section><section class='panel'><h2>Product management</h2><div class='table-wrap'><table><thead><tr><th>Product</th><th>Seller ID</th><th>Price</th><th>Stock</th><th>State</th><th>Actions</th></tr></thead><tbody>");
        for (Product p : products.findAll()) {
            b.append("<tr><td>").append(Html.escape(p.name())).append("</td><td>").append(p.sellerId()).append("</td><td>")
                    .append(price(p.price())).append("</td><td>").append(p.stock()).append("</td><td>")
                    .append(p.active() ? "Active" : "Archived").append("</td><td><details><summary>Edit listing</summary>")
                    .append(adminProductForm(p, activeSellers, request.getSession()))
                    .append("<form method='post' action='/admin/product/active' class='inline-form'>").append(Html.csrfInput(request.getSession()))
                    .append("<input type='hidden' name='id' value='").append(p.id()).append("'><input type='hidden' name='active' value='").append(!p.active())
                    .append("'><button class='btn btn-small' type='submit'>").append(p.active() ? "Archive" : "Restore").append("</button></form></details></td></tr>");
        }
        b.append("</tbody></table></div><h3 style='margin-top:22px'>Add a product listing</h3>");
        if (activeSellers.isEmpty()) b.append("<p class='muted'>Create an active seller account before adding a product.</p>");
        else b.append(adminProductForm(new Product(0, activeSellers.get(0).id(), "", "", BigDecimal.ZERO, 0, true),
                activeSellers, request.getSession()));
        b.append("</section>");
        b.append("<section class='panel'><h2>Order management</h2><div class='table-wrap'><table><thead><tr><th>Order</th><th>Buyer</th><th>Seller</th><th>Total</th><th>Status</th><th>Update</th></tr></thead><tbody>");
        for (OrderSummary order : orders.findAll()) b.append(orderRow(order, request, "/admin/order/status"));
        List<ActivityRepository.ActivityEvent> recentEvents = activity.findRecent(25);
        long latestEventId = recentEvents.stream().mapToLong(ActivityRepository.ActivityEvent::id).max().orElse(0);
        b.append("</tbody></table></div></section><section class='panel'><div class='panel-head'><h2>System activity</h2><span class='subtle'>New actions appear automatically</span></div>")
                .append("<div class='stack' id='system-activity' data-after-id='").append(latestEventId).append("'>");
        for (ActivityRepository.ActivityEvent event : recentEvents) b.append(activityCard(event));
        return b.append("</div></section><script>(function(){const feed=document.getElementById('system-activity');if(!feed)return;let cursor=Number(feed.dataset.afterId||0),busy=false;async function poll(){if(busy)return;busy=true;try{const response=await fetch('/admin/activity/updates?after='+cursor,{cache:'no-store',headers:{'Accept':'text/html'}});if(!response.ok)return;const template=document.createElement('template');template.innerHTML=await response.text();for(const item of template.content.querySelectorAll('[data-event-id]')){const id=Number(item.dataset.eventId);if(id>cursor){feed.prepend(item);cursor=id;}}feed.dataset.afterId=String(cursor);while(feed.children.length>100)feed.lastElementChild.remove();}catch(error){}finally{busy=false;}}poll();window.setInterval(poll,3000);})();</script>").toString();
    }

    private void adminActivityUpdates(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        if (requireRole(request, response, Role.ADMIN) == null) return;
        long afterId = Math.max(0, number(request.getParameter("after"), 0));
        response.setContentType("text/html; charset=UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        for (ActivityRepository.ActivityEvent event : activity.findAfter(afterId, 100)) {
            response.getWriter().write(activityCard(event));
        }
    }

    private static String activityCard(ActivityRepository.ActivityEvent event) {
        return "<div class='address-card' data-event-id='" + event.id() + "'><div><strong>" + Html.escape(event.type())
                + "</strong><div>" + Html.escape(event.details()) + "</div><div class='subtle'>"
                + (event.actorName() == null ? "Guest or system" : Html.escape(event.actorName()) + " · " + Html.escape(event.actorEmail()))
                + "</div></div><span class='subtle'>" + event.createdAt().format(DateTimeFormatter.ofPattern("dd MMM, HH:mm")) + "</span></div>";
    }

    private void login(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        Optional<UserAccount> account = auth.authenticate(request.getParameter("email"), chars(request.getParameter("password")));
        if (account.isEmpty()) { flash(request.getSession(), "Email or password is incorrect."); response.sendRedirect("/login"); return; }
        request.changeSessionId();
        request.getSession().setAttribute("user", account.get());
        activity.log(account.get().id(), "USER_LOGIN", account.get().email() + " signed in.");
        flash(request.getSession(), "Welcome back, " + account.get().name() + ".");
        response.sendRedirect(account.get().role() == Role.SELLER ? "/seller" : account.get().role() == Role.ADMIN ? "/admin" : "/");
    }

    private void register(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount account = auth.registerBuyer(request.getParameter("name"), request.getParameter("email"), chars(request.getParameter("password")));
        request.changeSessionId();
        request.getSession().setAttribute("user", account);
        activity.log(account.id(), "BUYER_REGISTERED", account.email() + " created an account.");
        flash(request.getSession(), "Your account is ready. Welcome to Marketly!");
        response.sendRedirect("/");
    }

    private void logout(HttpServletRequest request, HttpServletResponse response) throws IOException {
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
        response.sendRedirect("/");
    }

    private void addToCart(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        long productId = number(request.getParameter("productId"), 0);
        int quantity = (int) number(request.getParameter("quantity"), 1);
        Product p = products.findById(productId).filter(Product::active).orElseThrow(() -> new IllegalArgumentException("Product is unavailable."));
        if (quantity < 1 || quantity > p.stock()) throw new IllegalArgumentException("Choose a quantity available in stock.");
        Map<Long, Integer> cart = cart(request.getSession());
        int updated = cart.getOrDefault(productId, 0) + quantity;
        if (updated > p.stock()) throw new IllegalArgumentException("That quantity is higher than the available stock.");
        cart.put(productId, updated);
        UserAccount user = currentUser(request);
        activity.log(user == null ? null : user.id(), "CART_UPDATED", "A product was added to a shopping cart.");
        flash(request.getSession(), p.name() + " added to your cart.");
        response.sendRedirect("/cart");
    }

    private void updateCart(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        long id = number(request.getParameter("productId"), 0);
        int quantity = (int) number(request.getParameter("quantity"), 0);
        Product p = products.findById(id).filter(Product::active).orElseThrow(() -> new IllegalArgumentException("Product is unavailable."));
        if (quantity < 1 || quantity > p.stock()) throw new IllegalArgumentException("Choose a quantity available in stock.");
        cart(request.getSession()).put(id, quantity);
        flash(request.getSession(), "Cart updated."); response.sendRedirect("/cart");
    }

    private void removeFromCart(HttpServletRequest request, HttpServletResponse response) throws IOException {
        cart(request.getSession()).remove(number(request.getParameter("productId"), 0));
        flash(request.getSession(), "Item removed."); response.sendRedirect("/cart");
    }

    private void checkout(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount user = requireRole(request, response, Role.BUYER); if (user == null) return;
        List<CartLine> lines = cart(request.getSession()).entrySet().stream().map(e -> new CartLine(e.getKey(), e.getValue())).toList();
        BuyerAddress deliveryAddress = buyers.findAddress(user.id(), number(request.getParameter("addressId"), 0))
                .orElseThrow(() -> new IllegalArgumentException("Choose one of your saved delivery addresses."));
        String paymentMethod = request.getParameter("paymentMethod");
        if (paymentMethod == null || paymentMethod.isBlank()) paymentMethod = "CASH_ON_DELIVERY";
        if (!"CASH_ON_DELIVERY".equals(paymentMethod) && !buyers.hasDemoPaymentMethod(user.id(), paymentMethod)) {
            throw new IllegalArgumentException("Choose a payment option saved to your account.");
        }
        List<Long> orderIds = orders.placeOrders(user.id(), lines, paymentMethod, deliveryAddress);
        activity.log(user.id(), "ORDER_CONFIRMED", "Buyer confirmed " + orderIds.size() + " seller order(s).");
        cart(request.getSession()).clear();
        String references = orderIds.stream().map(id -> "#" + id).reduce((left, right) -> left + ", " + right).orElse("");
        String paymentLabel = switch (paymentMethod) {
            case "DEMO_UPI" -> "UPI demo option recorded; no payment was processed.";
            case "DEMO_CARD" -> "Card demo option recorded; no payment was processed.";
            default -> "Pay cash on delivery.";
        };
        flash(request.getSession(), "Order " + references + " placed. " + paymentLabel);
        response.sendRedirect("/orders");
    }

    private void toggleWishlist(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount user = requireRole(request, response, Role.BUYER); if (user == null) return;
        long productId = number(request.getParameter("productId"), 0);
        if (buyers.isInWishlist(user.id(), productId)) {
            buyers.removeFromWishlist(user.id(), productId);
            activity.log(user.id(), "WISHLIST_UPDATED", "Buyer removed product #" + productId + " from the wishlist.");
            flash(request.getSession(), "Removed from your wishlist.");
        } else {
            buyers.addToWishlist(user.id(), productId);
            activity.log(user.id(), "WISHLIST_UPDATED", "Buyer saved product #" + productId + " to the wishlist.");
            flash(request.getSession(), "Saved to your wishlist.");
        }
        response.sendRedirect(safeReturn(request));
    }

    private void updateProfile(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount user = requireRole(request, response, Role.BUYER); if (user == null) return;
        String name = request.getParameter("name");
        String phone = request.getParameter("phone");
        auth.updateBuyerProfile(user.id(), name, phone);
        request.getSession().setAttribute("user", new UserAccount(user.id(), name.trim(), user.email(), user.role(), user.active(), phone == null ? null : phone.trim()));
        activity.log(user.id(), "PROFILE_UPDATED", "Buyer updated account details.");
        flash(request.getSession(), "Profile updated."); response.sendRedirect("/account");
    }

    private void addAddress(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount user = requireRole(request, response, Role.BUYER); if (user == null) return;
        String label = required(request, "label", 60), recipient = required(request, "recipient", 120), address = required(request, "address", 255), city = required(request, "city", 100), postal = required(request, "postalCode", 20);
        buyers.addAddress(user.id(), new BuyerAddress(0, label, recipient, address, city, postal, false));
        activity.log(user.id(), "ADDRESS_ADDED", "Buyer added a delivery address.");
        flash(request.getSession(), "Address added."); response.sendRedirect("/account");
    }

    private void removeAddress(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount user = requireRole(request, response, Role.BUYER); if (user == null) return;
        buyers.deleteAddress(user.id(), number(request.getParameter("addressId"), 0));
        activity.log(user.id(), "ADDRESS_REMOVED", "Buyer removed a delivery address.");
        flash(request.getSession(), "Address removed."); response.sendRedirect("/account");
    }

    private void defaultAddress(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount user = requireRole(request, response, Role.BUYER); if (user == null) return;
        buyers.setDefaultAddress(user.id(), number(request.getParameter("addressId"), 0));
        activity.log(user.id(), "ADDRESS_DEFAULT_CHANGED", "Buyer changed the default delivery address.");
        flash(request.getSession(), "Default address updated."); response.sendRedirect("/account");
    }

    private void addPaymentMethod(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount user = requireRole(request, response, Role.BUYER); if (user == null) return;
        String method = request.getParameter("method");
        buyers.addDemoPaymentMethod(user.id(), method);
        activity.log(user.id(), "PAYMENT_METHOD_ADDED", "Buyer saved a demo payment option.");
        flash(request.getSession(), "Demo payment option saved. No payment details were collected.");
        response.sendRedirect("/account");
    }

    private void removePaymentMethod(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount user = requireRole(request, response, Role.BUYER); if (user == null) return;
        buyers.removeDemoPaymentMethod(user.id(), number(request.getParameter("methodId"), 0));
        activity.log(user.id(), "PAYMENT_METHOD_REMOVED", "Buyer removed a demo payment option.");
        flash(request.getSession(), "Demo payment option removed.");
        response.sendRedirect("/account");
    }

    private void saveProduct(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount user = requireRole(request, response, Role.SELLER); if (user == null) return;
        long id = number(request.getParameter("id"), 0);
        BigDecimal price = parsePrice(request.getParameter("price"), "Product price");
        int stock = nonNegativeInt(request.getParameter("stock"), "Inventory");
        productService.saveSellerProduct(user.id(), id, request.getParameter("name"), request.getParameter("description"), price, stock);
        activity.log(user.id(), "PRODUCT_SAVED", "Seller updated a product listing.");
        flash(request.getSession(), "Product listing saved."); response.sendRedirect("/seller");
    }

    private void archiveSellerProduct(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount user = requireRole(request, response, Role.SELLER); if (user == null) return;
        long id = number(request.getParameter("id"), 0);
        Product p = products.findById(id).filter(x -> x.sellerId() == user.id()).orElseThrow(() -> new IllegalArgumentException("Product not found."));
        products.setActive(id, !p.active());
        flash(request.getSession(), "Product listing updated."); response.sendRedirect("/seller");
    }

    private void sellerOrderStatus(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount user = requireRole(request, response, Role.SELLER); if (user == null) return;
        orders.updateStatus(number(request.getParameter("id"), 0), user.id(), parseOrderStatus(request.getParameter("status")));
        flash(request.getSession(), "Order status updated."); response.sendRedirect("/seller");
    }

    private void adminUserActive(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount admin = requireRole(request, response, Role.ADMIN); if (admin == null) return;
        long id = number(request.getParameter("id"), 0);
        boolean active = Boolean.parseBoolean(request.getParameter("active"));
        users.setActive(id, active);
        activity.log(admin.id(), "USER_ACCESS_CHANGED", "Account #" + id + " active=" + active + ".");
        flash(request.getSession(), "User account removal state updated."); response.sendRedirect("/admin");
    }

    private void adminUserEdit(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount admin = requireRole(request, response, Role.ADMIN); if (admin == null) return;
        long id = number(request.getParameter("id"), 0);
        auth.updateManagedAccount(id, request.getParameter("name"), request.getParameter("email"));
        activity.log(admin.id(), "USER_UPDATED", "Admin edited account #" + id + ".");
        flash(request.getSession(), "User account updated."); response.sendRedirect("/admin");
    }

    private void adminCreateUser(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount admin = requireRole(request, response, Role.ADMIN); if (admin == null) return;
        Role role = parseRole(request.getParameter("role"));
        if (role == Role.ADMIN) throw new IllegalArgumentException("Create buyer or seller accounts here.");
        UserAccount created = auth.provisionAccount(request.getParameter("name"), request.getParameter("email"), chars(request.getParameter("password")), role);
        activity.log(admin.id(), "USER_CREATED", "Admin created a " + role + " account: " + created.email());
        flash(request.getSession(), role + " account created."); response.sendRedirect("/admin");
    }

    private void adminProductActive(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount admin = requireRole(request, response, Role.ADMIN); if (admin == null) return;
        long id = number(request.getParameter("id"), 0);
        products.setActive(id, Boolean.parseBoolean(request.getParameter("active")));
        activity.log(admin.id(), "PRODUCT_VISIBILITY_CHANGED", "Admin changed visibility for product #" + id + ".");
        flash(request.getSession(), "Product visibility updated."); response.sendRedirect("/admin");
    }

    private void adminSaveProduct(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount admin = requireRole(request, response, Role.ADMIN); if (admin == null) return;
        long productId = number(request.getParameter("id"), 0);
        long sellerId = number(request.getParameter("sellerId"), 0);
        if (!users.isActiveSeller(sellerId)) throw new IllegalArgumentException("Choose an active seller for this product.");
        BigDecimal price = parsePrice(request.getParameter("price"), "Product price");
        int stock = nonNegativeInt(request.getParameter("stock"), "Inventory");
        productService.saveAdminProduct(productId, sellerId, request.getParameter("name"),
                request.getParameter("description"), price, stock);
        activity.log(admin.id(), "PRODUCT_SAVED_BY_ADMIN", "Admin saved product #" + productId + ".");
        flash(request.getSession(), "Product details saved."); response.sendRedirect("/admin");
    }

    private void adminOrderStatus(HttpServletRequest request, HttpServletResponse response) throws SQLException, IOException {
        UserAccount admin = requireRole(request, response, Role.ADMIN); if (admin == null) return;
        orders.updateStatusAsAdmin(number(request.getParameter("id"), 0), parseOrderStatus(request.getParameter("status")), admin.id());
        flash(request.getSession(), "Order status updated."); response.sendRedirect("/admin");
    }

    private String productCard(Product p, HttpServletRequest request) throws SQLException {
        StringBuilder b = new StringBuilder("<article class='product-card'><a class='product-art' href='/product?id=").append(p.id()).append("'>✳</a><div class='product-info'><h3><a href='/product?id=")
                .append(p.id()).append("'>").append(Html.escape(p.name())).append("</a></h3><p>").append(Html.escape(shorten(p.description(), 72))).append("</p><div class='product-price'>").append(price(p.price()))
                .append("</div><div class='product-actions'>");
        if (p.stock() > 0) b.append(addForm(p.id(), request.getSession(), "Add to cart")); else b.append("<span class='pill low'>Sold out</span>");
        UserAccount user = currentUser(request);
        if (user != null && user.role() == Role.BUYER) {
            boolean saved = buyers.isInWishlist(user.id(), p.id());
            String returnTo = request.getRequestURI();
            if (request.getQueryString() != null) returnTo += "?" + request.getQueryString();
            b.append(wishlistForm(p.id(), request.getSession(), saved ? "♥ Saved" : "♡ Save", returnTo));
        }
        return b.append("</div></div></article>").toString();
    }

    private String addForm(long productId, HttpSession session, String label) {
        return "<form method='post' action='/cart/add'>" + Html.csrfInput(session) + "<input type='hidden' name='productId' value='" + productId
                + "'><input type='hidden' name='quantity' value='1'><button class='btn btn-small' type='submit'>" + Html.escape(label) + "</button></form>";
    }

    private String wishlistForm(long productId, HttpSession session, String label) {
        return wishlistForm(productId, session, label, "/wishlist");
    }

    private String wishlistForm(long productId, HttpSession session, String label, String returnTo) {
        return "<form method='post' action='/wishlist/toggle'>" + Html.csrfInput(session) + "<input type='hidden' name='productId' value='" + productId
                + "'><input type='hidden' name='returnTo' value='" + Html.escape(returnTo) + "'><button class='btn btn-small btn-secondary' type='submit'>" + Html.escape(label) + "</button></form>";
    }

    private String orderCard(OrderSummary order) throws SQLException {
        StringBuilder b = new StringBuilder("<article class='order-card'><div class='order-top'><div><strong>Order #").append(order.id()).append("</strong><div class='subtle'>")
                .append(order.createdAt().format(DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm"))).append("</div></div><span class='pill neutral'>").append(order.status()).append("</span><strong>").append(price(order.total())).append("</strong></div>");
        if (order.deliveryAddress() != null) b.append("<p class='subtle'>Deliver to ").append(Html.escape(order.deliveryRecipient()))
                .append(" · ").append(Html.escape(order.deliveryAddress())).append("</p>");
        b.append("<ul class='order-lines'>");
        for (var line : orders.findItems(order.id())) b.append("<li>").append(line.quantity()).append(" × ").append(Html.escape(line.productName())).append(" — ").append(price(line.lineTotal())).append("</li>");
        return b.append("</ul></article>").toString();
    }

    private String orderRow(OrderSummary o, HttpServletRequest request, String action) {
        boolean sellerView = "/seller/order/status".equals(action);
        StringBuilder b = new StringBuilder("<tr><td>#").append(o.id()).append("<div class='subtle'>")
                .append(o.createdAt().format(DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm"))).append("</div></td><td>")
                .append(Html.escape(o.buyerName())).append(" <span class='subtle'>#").append(o.buyerId()).append("</span>");
        if (sellerView && o.deliveryAddress() != null) b.append("<div class='subtle'>Deliver to ")
                .append(Html.escape(o.deliveryRecipient())).append(" · ").append(Html.escape(o.deliveryAddress())).append("</div>");
        if (!sellerView) b.append("</td><td>").append(Html.escape(o.sellerName())).append(" <span class='subtle'>#").append(o.sellerId()).append("</span>");
        StringBuilder row = b.append("</td><td>").append(price(o.total())).append("</td><td><span class='pill neutral'>")
                .append(o.status()).append("</span></td><td><form class='inline-form' method='post' action='").append(action).append("'>");
        row
                .append(Html.csrfInput(request.getSession())).append("<input type='hidden' name='id' value='").append(o.id()).append("'><select name='status'>");
        List<OrderStatus> availableStatuses = new ArrayList<>();
        availableStatuses.add(o.status());
        availableStatuses.addAll(o.status().allowedNextStatuses());
        for (OrderStatus status : availableStatuses) row.append("<option value='").append(status).append("'")
                .append(status == o.status() ? " selected" : "").append(">").append(status).append("</option>");
        return row.append("</select><button class='btn btn-small' type='submit'>Apply</button></form></td></tr>").toString();
    }

    private String adminProductForm(Product product, List<UserAccount> sellers, HttpSession session) {
        StringBuilder options = new StringBuilder();
        for (UserAccount seller : sellers) {
            options.append("<option value='").append(seller.id()).append("'")
                    .append(seller.id() == product.sellerId() ? " selected" : "").append(">")
                    .append(Html.escape(seller.name())).append(" (#").append(seller.id()).append(")</option>");
        }
        return "<form method='post' action='/admin/product/save' class='admin-edit-form'>"
                + Html.csrfInput(session) + "<input type='hidden' name='id' value='" + product.id() + "'>"
                + Html.input("Product name", "name", "text", product.name(), true)
                + "<label class='field'><span>Description</span><textarea name='description' rows='3' required maxlength='10000'>"
                + Html.escape(product.description()) + "</textarea></label>"
                + "<label class='field'><span>Seller</span><select name='sellerId' required>" + options + "</select></label>"
                + "<label class='field'><span>Price (₹)</span><input name='price' type='number' min='0' step='.01' value='"
                + product.price().toPlainString() + "' required></label>"
                + "<label class='field'><span>Stock</span><input name='stock' type='number' min='0' value='"
                + product.stock() + "' required></label>"
                + Html.button(product.id() == 0 ? "Create listing" : "Save listing", "btn btn-small") + "</form>";
    }

    private static String option(String value, String label, String selected) {
        return "<option value='" + Html.escape(value) + "'" + (value.equals(selected) ? " selected" : "")
                + ">" + Html.escape(label) + "</option>";
    }

    private UserAccount requireRole(HttpServletRequest request, HttpServletResponse response, Role role) throws IOException {
        UserAccount user = currentUser(request);
        if (user == null) { response.sendRedirect("/login"); return null; }
        if (user.role() != role) { response.sendError(HttpServletResponse.SC_FORBIDDEN); return null; }
        return user;
    }

    private boolean expireInactiveSession(HttpServletRequest request, HttpServletResponse response)
            throws SQLException, IOException {
        UserAccount user = currentUser(request);
        if (user == null || users.isAccountActive(user.id())) return false;
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
        response.sendRedirect("/login");
        return true;
    }

    private static boolean validCsrf(HttpServletRequest request, HttpSession session) {
        Object token = session.getAttribute("csrf");
        return token != null && token.toString().equals(request.getParameter("_csrf"));
    }

    private static void writePage(HttpServletResponse response, HttpServletRequest request, String title, String body) throws IOException {
        response.setContentType("text/html; charset=UTF-8");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Referrer-Policy", "same-origin");
        response.getWriter().write(Html.page(title, currentUser(request), body, request.getSession()));
    }

    private static UserAccount currentUser(HttpServletRequest request) {
        Object value = request.getSession(false) == null ? null : request.getSession(false).getAttribute("user");
        return value instanceof UserAccount user ? user : null;
    }

    @SuppressWarnings("unchecked")
    private static Map<Long, Integer> cart(HttpSession session) {
        Object cart = session.getAttribute("cart");
        if (cart instanceof Map<?, ?>) return (Map<Long, Integer>) cart;
        Map<Long, Integer> created = new LinkedHashMap<>(); session.setAttribute("cart", created); return created;
    }

    private static String path(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.isBlank() ? "/" : path;
    }

    private static String title(String path) {
        return switch (path) {
            case "/login" -> "Sign in"; case "/register" -> "Create account"; case "/seller" -> "Seller dashboard";
            case "/admin" -> "Admin dashboard"; case "/orders" -> "Order history"; case "/account" -> "Account";
            case "/wishlist" -> "Wishlist"; case "/cart" -> "Your cart"; case "/checkout" -> "Checkout"; default -> "Shop";
        };
    }

    private static String price(BigDecimal amount) { return "₹" + amount.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString(); }
    private static long number(String raw, long fallback) { try { return raw == null ? fallback : Long.parseLong(raw); } catch (NumberFormatException ex) { return fallback; } }
    private static BigDecimal optionalPrice(String raw, String label) {
        if (raw == null || raw.isBlank()) return null;
        return parsePrice(raw, label);
    }
    private static BigDecimal parsePrice(String raw, String label) {
        try {
            BigDecimal amount = new BigDecimal(raw == null ? "" : raw.trim());
            if (amount.signum() < 0 || amount.scale() > 2 || amount.precision() > 12) throw new NumberFormatException();
            return amount;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(label + " must be a non-negative amount with up to two decimal places.");
        }
    }
    private static int nonNegativeInt(String raw, String label) {
        try {
            long value = Long.parseLong(raw == null ? "" : raw.trim());
            if (value < 0 || value > Integer.MAX_VALUE) throw new NumberFormatException();
            return (int) value;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(label + " must be a whole number from 0 to " + Integer.MAX_VALUE + ".");
        }
    }
    private static OrderStatus parseOrderStatus(String raw) {
        try { return OrderStatus.valueOf(raw == null ? "" : raw.trim()); }
        catch (IllegalArgumentException ex) { throw new IllegalArgumentException("Choose a valid order status."); }
    }
    private static Role parseRole(String raw) {
        try { return Role.valueOf(raw == null ? "" : raw.trim()); }
        catch (IllegalArgumentException ex) { throw new IllegalArgumentException("Choose a valid account role."); }
    }
    private static String required(HttpServletRequest request, String field, int max) {
        String value = request.getParameter(field);
        if (value == null || value.trim().isEmpty() || value.trim().length() > max) throw new IllegalArgumentException(field + " is required (max " + max + " characters).");
        return value.trim();
    }
    private static char[] chars(String value) { return value == null ? new char[0] : value.toCharArray(); }
    private static void flash(HttpSession session, String message) { session.setAttribute("flash", message == null ? "Please check your input." : message); }
    private static String safeReturn(HttpServletRequest request) {
        String returnTo = request.getParameter("returnTo");
        if (returnTo != null && returnTo.startsWith("/") && !returnTo.startsWith("//")
                && !returnTo.contains("\r") && !returnTo.contains("\n") && returnTo.length() <= 500) return returnTo;
        return switch (path(request)) {
            case "/seller/product/save", "/seller/product/archive", "/seller/order/status" -> "/seller";
            case "/admin/user/create", "/admin/user/edit", "/admin/user/active",
                    "/admin/product/save", "/admin/product/active", "/admin/order/status" -> "/admin";
            case "/account/profile", "/account/address/add", "/account/address/remove",
                    "/account/address/default" -> "/account";
            case "/checkout" -> "/checkout";
            case "/cart/add", "/cart/update", "/cart/remove" -> "/cart";
            case "/login" -> "/login";
            case "/register" -> "/register";
            default -> "/";
        };
    }
    private static String shorten(String value, int max) { return value == null || value.length() <= max ? value : value.substring(0, max - 1) + "…"; }
    private static String signInPrompt(String message) { return "<div class='empty'><h2>Sign in to continue</h2><p>" + Html.escape(message) + "</p><a class='btn' href='/login'>Sign in</a></div>"; }
}
