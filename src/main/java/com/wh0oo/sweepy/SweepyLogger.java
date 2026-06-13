package com.wh0oo.sweepy;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.List;

public class SweepyLogger {
    private final Path logFile;

    public SweepyLogger(MinecraftServer server) {
        Path logsDir = FabricLoader.getInstance().getGameDir().resolve("logs");

        try {
            Files.createDirectories(logsDir);
        } catch (IOException ignored) {
        }

        this.logFile = logsDir.resolve("sweepy.log");
    }

    public void writeBlock(List<String> lines) {
        StringBuilder sb = new StringBuilder();

        sb.append("[").append(Instant.now()).append("]").append(System.lineSeparator());

        for (String line : lines) {
            sb.append(line).append(System.lineSeparator());
        }

        sb.append(System.lineSeparator());

        try {
            Files.writeString(
                    logFile,
                    sb.toString(),
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND
            );
        } catch (IOException ignored) {
        }
    }
}