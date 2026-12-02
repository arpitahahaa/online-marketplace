package edu.marketplace.web;

import edu.marketplace.domain.Product;

import java.util.List;

/** Accessible stock-level bars used by the seller inventory overview. */
public final class InventoryChart {
    private InventoryChart() {}

    public static String render(List<Product> products) {
        if (products.isEmpty()) return "<p class='muted'>No active inventory to display.</p>";
        int maximum = Math.max(1, products.stream().mapToInt(Product::stock).max().orElse(1));
        StringBuilder html = new StringBuilder("<div class='inventory-chart' role='list' aria-label='Current stock by product'>");
        for (Product product : products) {
            String stockClass = product.stock() <= 5 ? " inventory-low" : "";
            html.append("<div class='inventory-row' role='listitem'><div class='inventory-label'><span>")
                    .append(Html.escape(product.name())).append("</span><strong>").append(product.stock())
                    .append(" in stock</strong></div><progress class='inventory-progress")
                    .append(stockClass).append("' max='").append(maximum).append("' value='").append(product.stock())
                    .append("' aria-label='").append(Html.escape(product.name())).append(": ")
                    .append(product.stock()).append(" in stock'></progress></div>");
        }
        return html.append("</div>").toString();
    }
}
