package vn.qnu.littlestation.model;

public record FireSnapshot(
        boolean enabled,
        boolean activeLow,
        boolean active,
        long sequence,
        long remainingMs,
        String source,
        int pin
) {
}
