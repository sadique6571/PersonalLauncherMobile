package com.sadique.launcher.mobile;

/** Eighths of a mean lunar month from the 3 Jan 2026 11:00 UTC full Moon. */
final class LunarPhase {
    private LunarPhase() { }

    static int index(long utcMillis) {
        double cycles = (utcMillis - 1_767_438_000_000.0) / (29.53059 * 86_400_000);
        return (int) (Math.round(8 * cycles) & 7L);
    }
}
