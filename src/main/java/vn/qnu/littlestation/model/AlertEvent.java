package vn.qnu.littlestation.model;

public record AlertEvent(long epoch, long uptime, int mask, int previous, int reason) {
}
