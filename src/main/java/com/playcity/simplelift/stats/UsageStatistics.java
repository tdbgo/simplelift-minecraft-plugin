package com.playcity.simplelift.stats;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

/** Counts successful departures. Only the short counter operations run during a ride. */
public final class UsageStatistics {
    public static final class Totals {
        public final long rides;
        public final long playerBoardings;

        Totals(long rides, long playerBoardings) {
            this.rides = rides;
            this.playerBoardings = playerBoardings;
        }
    }

    private final Path file;
    private final Logger logger;
    private final ScheduledExecutorService worker;
    private Totals current;
    private Totals saved;

    public UsageStatistics(Path file, Logger logger) throws IOException {
        this.file = file;
        this.logger = logger;
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.US_ASCII);
            String[] fields = lines.size() == 1 ? lines.get(0).split(" ", -1) : new String[0];
            if (fields.length != 3 || !"v1".equals(fields[0])) {
                throw new IOException("Invalid usage statistics file");
            }
            current = new Totals(Long.parseLong(fields[1]), Long.parseLong(fields[2]));
            if (current.rides < 0 || current.playerBoardings < 0) {
                throw new IOException("Negative usage totals");
            }
            saved = current;
        } catch (NoSuchFileException missing) {
            current = new Totals(0, 0);
        } catch (NumberFormatException invalid) {
            throw new IOException("Invalid usage totals", invalid);
        }
        worker = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "SimpleLift usage statistics");
            thread.setDaemon(true);
            return thread;
        });
    }

    public void start() {
        worker.scheduleWithFixedDelay(this::save, 0, 60, TimeUnit.SECONDS);
    }

    public synchronized void recordDeparture(int playerCount) {
        current = new Totals(current.rides + 1, current.playerBoardings + playerCount);
    }

    public synchronized Totals totals() {
        return current;
    }

    // Serialize periodic and shutdown writes without holding the ride counter lock during I/O.
    private final Object fileLock = new Object();

    void checkpoint() throws IOException {
        synchronized (fileLock) {
            Totals snapshot = totals();
            if (snapshot != saved) {
                Path temp = Files.createTempFile(file.getParent(), "usage-", ".tmp");
                try {
                    String row = "v1 " + snapshot.rides + " " + snapshot.playerBoardings;
                    Files.write(temp, Collections.singletonList(row), StandardCharsets.US_ASCII);
                    Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                    saved = snapshot;
                } finally {
                    Files.deleteIfExists(temp);
                }
            }
        }
    }

    private void save() {
        try {
            checkpoint();
        } catch (IOException exception) {
            logger.warning("Could not save usage statistics: " + exception.getMessage());
        }
    }

    public void close() {
        worker.shutdownNow();
        save();
    }
}
