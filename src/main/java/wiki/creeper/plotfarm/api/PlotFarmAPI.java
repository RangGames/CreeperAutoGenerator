package wiki.creeper.plotfarm.api;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;

import wiki.creeper.plotfarm.PlotFarmPlugin;
import wiki.creeper.plotfarm.api.event.PlotCreateEvent;
import wiki.creeper.plotfarm.api.event.PlotEnterFarmEvent;
import wiki.creeper.plotfarm.api.event.PlotLeaveFarmEvent;
import wiki.creeper.plotfarm.api.event.PlotPayoutEvent;
import wiki.creeper.plotfarm.api.event.PlotRemoveEvent;
import wiki.creeper.plotfarm.api.event.PlotRescanEvent;
import wiki.creeper.plotfarm.scan.ScanResult;

public final class PlotFarmAPI {

    private static PlotFarmPlugin plugin;
    private static PlotManager manager;

    private PlotFarmAPI() {
    }

    public static void initialize(PlotFarmPlugin plugin, PlotManager manager) {
        PlotFarmAPI.plugin = Objects.requireNonNull(plugin, "plugin");
        PlotFarmAPI.manager = Objects.requireNonNull(manager, "manager");
    }

    public static void shutdown() {
        plugin = null;
        manager = null;
    }

    public static PlotFarmPlugin getPlugin() {
        return plugin;
    }

    public static PlotManager plots() {
        return manager;
    }

    public static Optional<PlotSnapshot> findPlot(UUID plotId) {
        if (manager == null) {
            return Optional.empty();
        }
        return manager.find(plotId);
    }

    public static List<PlotSnapshot> getPlots(UUID islandId) {
        if (manager == null) {
            return Collections.emptyList();
        }
        return manager.listByIsland(islandId);
    }

    public static void firePlotCreate(PlotSnapshot snapshot, UUID actor, Location location) {
        if (plugin == null) {
            return;
        }
        Bukkit.getPluginManager().callEvent(new PlotCreateEvent(snapshot, actor, location));
    }

    public static void firePlotRemove(PlotSnapshot snapshot, boolean dropCore) {
        if (plugin == null) {
            return;
        }
        Bukkit.getPluginManager().callEvent(new PlotRemoveEvent(snapshot, dropCore));
    }

    public static void firePlotRescan(PlotSnapshot snapshot, UUID actor, ScanResult result) {
        if (plugin == null) {
            return;
        }
        Bukkit.getPluginManager().callEvent(new PlotRescanEvent(snapshot, actor, result));
    }

    public static void firePlotPayout(PlotSnapshot snapshot, int amount, double remainder, long periodStart) {
        if (plugin == null) {
            return;
        }
        Bukkit.getPluginManager().callEvent(new PlotPayoutEvent(snapshot, amount, remainder, periodStart));
    }

    public static void firePlotEnterFarm(PlotSnapshot snapshot, UUID playerId, Location from, Location to) {
        if (plugin == null) {
            return;
        }
        Bukkit.getPluginManager().callEvent(new PlotEnterFarmEvent(snapshot, playerId, from, to));
    }

    public static void firePlotLeaveFarm(PlotSnapshot snapshot, UUID playerId, Location from, Location to) {
        if (plugin == null) {
            return;
        }
        Bukkit.getPluginManager().callEvent(new PlotLeaveFarmEvent(snapshot, playerId, from, to));
    }
}
