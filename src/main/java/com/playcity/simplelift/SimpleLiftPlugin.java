package com.playcity.simplelift;

import com.playcity.simplelift.compat.ServerCompatibility;
import com.playcity.simplelift.command.LiftCommand;
import com.playcity.simplelift.config.ConfigLoader;
import com.playcity.simplelift.config.LiftConfigurationException;
import com.playcity.simplelift.config.LiftSettings;
import com.playcity.simplelift.listener.LiftListener;
import com.playcity.simplelift.lift.LiftScanner;
import com.playcity.simplelift.ride.RideManager;
import com.playcity.simplelift.stats.SimpleLiftMetrics;
import com.playcity.simplelift.stats.UsageStatistics;
import java.io.IOException;
import java.util.Objects;
import java.util.logging.Level;
import org.bstats.bukkit.Metrics;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

public final class SimpleLiftPlugin extends JavaPlugin {

    private LiftSettings settings;
    private LiftScanner scanner;
    private RideManager rideManager;
    private LiftListener liftListener;
    private UsageStatistics statistics;
    private Metrics metrics;

    @Override
    public void onEnable() {
        try {
            if (ServerCompatibility.isFolia()) {
                getLogger().severe("Folia is not supported: a moving lift can cross region ownership boundaries.");
                getServer().getPluginManager().disablePlugin(this);
                return;
            }
            ConfigLoader.prepareFirstRun(this);
            settings = ConfigLoader.load(this);
            try {
                statistics = new UsageStatistics(getDataFolder().toPath().resolve("usage.stats"), getLogger());
                statistics.start();
            } catch (IOException exception) {
                getLogger().log(Level.WARNING, "Usage statistics unavailable. Check usage.stats and restart.", exception);
            }
            scanner = new LiftScanner(this::settings, getLogger());
            rideManager = new RideManager(this, players -> {
                if (statistics != null) {
                    statistics.recordDeparture(players);
                }
            });

            liftListener = new LiftListener(this, scanner, rideManager);
            getServer().getPluginManager().registerEvents(liftListener, this);
            Objects.requireNonNull(getCommand("lift"), "lift command missing from plugin.yml")
                    .setExecutor(new LiftCommand(this));

            try {
                metrics = SimpleLiftMetrics.start(this);
            } catch (RuntimeException exception) {
                getLogger().log(Level.WARNING, "Could not initialize bStats", exception);
            }
            getLogger().info("SimpleLift " + pluginVersion()
                    + " enabled on " + getServer().getVersion());
        } catch (RuntimeException exception) {
            getLogger().log(Level.SEVERE, "SimpleLift could not be enabled", exception);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        if (metrics != null) {
            metrics.shutdown();
            metrics = null;
        }
        if (liftListener != null) {
            liftListener.shutdown();
        }
        if (rideManager != null) {
            rideManager.shutdown();
        }
        if (statistics != null) {
            statistics.close();
        }
    }

    public void showStatistics(CommandSender sender) {
        if (statistics == null) {
            sender.sendMessage(settings().messages().text("statsUnavailable"));
            return;
        }
        UsageStatistics.Totals totals = statistics.totals();
        sender.sendMessage(settings().messages().text("commandStats")
                .replace("{rides}", Long.toString(totals.rides))
                .replace("{boardings}", Long.toString(totals.playerBoardings)));
    }

    public LiftSettings settings() {
        return Objects.requireNonNull(settings, "Settings are not loaded");
    }

    @SuppressWarnings("deprecation")
    public String pluginVersion() {
        return getDescription().getVersion();
    }

    public boolean reloadSettings(CommandSender sender) {
        try {
            LiftSettings candidate = ConfigLoader.load(this);
            settings = candidate;
            if (rideManager != null) { rideManager.cancelChimes(); }
            if (liftListener != null) {
                liftListener.settingsReloaded();
            }
            sender.sendMessage(settings.messages().text("reloadSucceeded"));
            getLogger().info("Configuration reloaded successfully");
            return true;
        } catch (LiftConfigurationException exception) {
            sender.sendMessage(settings().messages().text("reloadFailed").replace("{error}", exception.getMessage()));
            getLogger().log(Level.WARNING,
                    "Configuration reload failed; keeping the last known-good settings", exception);
            return false;
        }
    }
}
