package com.playcity.simplelift.stats;

import org.bstats.bukkit.Metrics;
import org.bukkit.plugin.Plugin;

public final class SimpleLiftMetrics {
    // Bukkit project playcity-simplelift, owned by tdb.
    private static final int SERVICE_ID = 35850;

    private SimpleLiftMetrics() { }

    public static Metrics start(Plugin plugin) {
        return new Metrics(plugin, SERVICE_ID);
    }
}
