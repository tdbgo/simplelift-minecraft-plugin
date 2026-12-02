package com.playcity.simplelift.stats;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class UsageStatisticsTest {
    @TempDir Path folder;
    final Logger logger = Logger.getAnonymousLogger();

    @Test void countsGroupAndMobDeparturesAcrossRestarts() throws IOException {
        Path file = folder.resolve("usage.stats");
        UsageStatistics first = new UsageStatistics(file, logger);
        first.recordDeparture(3);
        first.recordDeparture(0);
        first.checkpoint();
        first.recordDeparture(2);
        first.close();
        UsageStatistics second = new UsageStatistics(file, logger);
        assertEquals(3, second.totals().rides);
        assertEquals(5, second.totals().playerBoardings);
        second.close();
    }

    @Test void refusesDamagedStateWithoutOverwritingIt() throws IOException {
        Path file = folder.resolve("usage.stats");
        for (String row : Arrays.asList("", "v1 1", "v1 -2 3", "v1 2 invalid", "v2 2 3")) {
            Files.write(file, row.getBytes(StandardCharsets.UTF_8));
            assertThrows(IOException.class, () -> new UsageStatistics(file, logger));
            assertEquals(row, new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
        }
    }
}
