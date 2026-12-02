package com.playcity.simplelift.stats;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SimpleLiftMetricsTest {
    @Test void packagedPluginSchedulesRegisteredProject(@TempDir Path plugins) throws Exception {
        verifyRegistration(plugins, true);
    }

    @Test void packagedPluginHonorsGlobalOptOut(@TempDir Path plugins) throws Exception {
        verifyRegistration(plugins, false);
    }

    private void verifyRegistration(Path plugins, boolean enabled) throws Exception {
        Path config = Files.createDirectories(plugins.resolve("bStats")).resolve("config.yml");
        Files.write(config, ("enabled: " + enabled + "\n").getBytes(StandardCharsets.UTF_8));
        Plugin plugin = (Plugin) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Plugin.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getDataFolder")) {
                        return plugins.resolve("SimpleLift").toFile();
                    }
                    throw new AssertionError(method.getName());
                });

        URL jar = Paths.get(System.getProperty("simplelift.test.jar")).toUri().toURL();
        // Load the distribution's entry point directly, sharing only the server API with the fixture.
        class Distribution extends URLClassLoader {
            Distribution() { super(new URL[]{jar}, SimpleLiftMetricsTest.class.getClassLoader()); }
            Class<?> entryPoint() throws ClassNotFoundException { return findClass(SimpleLiftMetrics.class.getName()); }
        }
        try (Distribution loader = new Distribution()) {
            Object metrics = loader.entryPoint().getMethod("start", Plugin.class).invoke(null, plugin);
            try {
                Object base = field(metrics, "metricsBase");
                assertEquals(35850, field(base, "serviceId"));
                assertEquals(enabled, field(base, "enabled"));
                ScheduledThreadPoolExecutor scheduler = (ScheduledThreadPoolExecutor) field(base, "scheduler");
                assertEquals(enabled, !scheduler.getQueue().isEmpty());
                assertEquals(enabled, org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(config.toFile())
                        .getBoolean("enabled", !enabled));
            } finally {
                metrics.getClass().getMethod("shutdown").invoke(metrics);
            }
        }
    }

    private static Object field(Object object, String name) throws ReflectiveOperationException {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }
}
