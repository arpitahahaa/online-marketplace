package edu.marketplace.web;

import edu.marketplace.domain.Product;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class InventoryChartTest {
    @Test
    void rendersAccessibleStockLevelsAndEscapesProductNames() {
        String html = InventoryChart.render(List.of(
                new Product(1, 1, "Desk lamp", "Light", BigDecimal.TEN, 8, true),
                new Product(2, 1, "<Notebook>", "Paper", BigDecimal.ONE, 2, true)));

        assertTrue(html.contains("role='list'"));
        assertTrue(html.contains("Desk lamp: 8 in stock"));
        assertTrue(html.contains("max='8' value='2'"));
        assertTrue(html.contains("inventory-low"));
        assertTrue(html.contains("&lt;Notebook&gt;"));
        assertTrue(InventoryChart.render(List.of()).contains("No active inventory"));
    }
}
