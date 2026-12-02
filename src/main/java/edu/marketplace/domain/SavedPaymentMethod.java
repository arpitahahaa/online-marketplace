package edu.marketplace.domain;

/** A demo payment choice. It never contains card or bank credentials. */
public record SavedPaymentMethod(long id, String code) {
    public String displayName() {
        return switch (code) {
            case "DEMO_UPI" -> "UPI (demo only)";
            case "DEMO_CARD" -> "Card (demo only)";
            default -> "Unknown demo method";
        };
    }
}
