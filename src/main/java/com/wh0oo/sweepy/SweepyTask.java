package com.wh0oo.sweepy;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

public class SweepyTask implements Runnable {
    private final MinecraftServer server;
    private final SweepyConfig config;
    private final SweepyLogger logger;

    private final int intervalTicks;
    private final int minItemAgeTicks;
    private final int[] warnAtTicks;

    private long tick;
    private final Set<Integer> warnedThisCycle = new HashSet<>();

    public SweepyTask(MinecraftServer server, SweepyConfig config) {
        this.server = server;
        this.config = config;
        this.logger = new SweepyLogger(server);

        this.intervalTicks = config.intervalTicks();
        this.minItemAgeTicks = config.minItemAgeTicks();
        this.warnAtTicks = config.warnAtTicks();

        this.tick = 0;
    }

    @Override
    public void run() {
        if (!config.enabled) return;
        if (server.getPlayerList() == null) return;

        tick++;

        int pos = (int) (tick % intervalTicks);
        if (pos == 0) pos = intervalTicks;

        handleWarnings(pos);

        if (pos == intervalTicks) {
            runSweep();
            warnedThisCycle.clear();
        }
    }

    private void handleWarnings(int pos) {
        if (!config.broadcastWarnings) return;

        for (int warnPos : warnAtTicks) {
            if (pos == warnPos && !warnedThisCycle.contains(warnPos)) {
                int secondsLeft = Math.max(1, (intervalTicks - warnPos) / 20);

                if (config.dryRun) {
                    broadcast("[Sweepy] Ground items would be removed in " + secondsLeft + " seconds (dry run).");
                } else {
                    broadcast("[Sweepy] Ground items will be removed in " + secondsLeft + " seconds.");
                }

                warnedThisCycle.add(warnPos);
            }
        }
    }

    private void runSweep() {
        int totalScanned = 0;
        int totalMatched = 0;
        int totalRemoved = 0;

        List<String> lines = new ArrayList<>();

        lines.add("Sweepy pass:");
        lines.add("enabled=" + config.enabled
                + ", dryRun=" + config.dryRun
                + ", interval=" + config.intervalSeconds + "s"
                + ", warn=" + arr(config.warnSeconds)
                + ", minAge=" + config.minItemAgeSeconds + "s");

        for (ServerLevel level : server.getAllLevels()) {
            int scannedWorld = 0;
            int matchedWorld = 0;
            int removedWorld = 0;
            int loggedWorld = 0;

            String dim = level.dimension().identifier().toString();

            AABB searchBox = new AABB(
                    -30_000_000, -2048, -30_000_000,
                    30_000_000, 4096, 30_000_000
            );

            Predicate<ItemEntity> allItems = item -> true;
            List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, searchBox, allItems);

            for (ItemEntity item : items) {
                scannedWorld++;
                totalScanned++;

                // In Mojang mappings, Entity.tickCount is a reliable age-in-ticks value here.
                if (item.tickCount < minItemAgeTicks) {
                    continue;
                }

                matchedWorld++;
                totalMatched++;

                if (config.logIndividualItems && loggedWorld < config.logMaxPerWorld) {
                    lines.add(describeItem(dim, item));
                    loggedWorld++;
                }

                if (!config.dryRun) {
                    item.discard();
                    removedWorld++;
                    totalRemoved++;
                }
            }

            lines.add(dim
                    + " | scanned=" + scannedWorld
                    + " | matched=" + matchedWorld
                    + " | removed=" + removedWorld
                    + (loggedWorld >= config.logMaxPerWorld ? " | item log truncated" : ""));
        }

        logger.writeBlock(lines);

        if (config.broadcastSweepSummary) {
            if (config.dryRun) {
                broadcast("[Sweepy] Dry run: would remove "
                        + totalMatched
                        + " dropped items. Scanned "
                        + totalScanned
                        + ". See logs/sweepy.log");
            } else {
                broadcast("[Sweepy] Removed "
                        + totalRemoved
                        + " dropped items. Scanned "
                        + totalScanned
                        + ". See logs/sweepy.log");
            }
        }
    }

    private String describeItem(String dim, ItemEntity item) {
        ItemStack stack = item.getItem();
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());

        int seconds = item.tickCount / 20;

        int x = (int) Math.floor(item.getX());
        int y = (int) Math.floor(item.getY());
        int z = (int) Math.floor(item.getZ());

        return dim
                + " | age=" + seconds + "s"
                + " | " + stack.getCount() + "x " + id
                + " @ (" + x + ", " + y + ", " + z + ")";
    }

    private void broadcast(String msg) {
        Component text = Component.literal(msg);

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.sendSystemMessage(text);
        }
    }

    private static String arr(int[] values) {
        StringBuilder sb = new StringBuilder("[");

        for (int i = 0; i < values.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(values[i]);
        }

        return sb.append("]").toString();
    }
}