package wiki.creeper.plotfarm.command;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import com.bgsoftware.superiorskyblock.api.island.Island;

import wiki.creeper.plotfarm.config.PlotFarmConfiguration;
import wiki.creeper.plotfarm.crop.CropType;
import wiki.creeper.plotfarm.gui.PlotGuiManager;
import wiki.creeper.plotfarm.message.PlotMessages;
import wiki.creeper.plotfarm.model.PlotRecord;
import wiki.creeper.plotfarm.scan.ScanResult;
import wiki.creeper.plotfarm.service.PlotCreationException;
import wiki.creeper.plotfarm.service.PlotService;
import wiki.creeper.plotfarm.ssb.SuperiorSkyblockBridge;
import wiki.creeper.plotfarm.util.PlotItemFactory;

public final class PlotFarmCommand implements CommandExecutor, TabCompleter {

    private final PlotService plotService;
    private final PlotFarmConfiguration configuration;
    private final PlotGuiManager guiManager;
    private final PlotMessages messages;

    public PlotFarmCommand(PlotService plotService, PlotFarmConfiguration configuration, PlotGuiManager guiManager, PlotMessages messages) {
        this.plotService = plotService;
        this.configuration = configuration;
        this.guiManager = guiManager;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage("PlotFarm commands:");
            sender.sendMessage(" /pf create [crop]");
            sender.sendMessage(" /pf list");
            sender.sendMessage(" /pf info <plotId>");
            sender.sendMessage(" /pf rescan <plotId>");
            sender.sendMessage(" /pf remove <plotId>");
            sender.sendMessage(" /pf upgrade <radius|efficiency> <plotId>");
            sender.sendMessage(" /pf return");
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        return switch (sub) {
            case "create" -> handleCreate(sender, args);
            case "list" -> handleList(sender);
            case "info" -> handleInfo(sender, args);
            case "rescan" -> handleRescan(sender, args);
            case "remove" -> handleRemove(sender, args);
            case "upgrade" -> handleUpgrade(sender, args);
            case "return" -> handleReturn(sender);
            default -> {
                sender.sendMessage(messages.get("unknown_command"));
                yield true;
            }
        };
    }

    private boolean handleCreate(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.get("no_permission"));
            return true;
        }
        if (!checkPermission(player, "pf.user.create")) {
            return true;
        }
        Island island = resolveIslandOrInform(player);
        if (island == null) {
            return true;
        }
        if (!plotService.canCreateMorePlots(island)) {
            int active = plotService.getActivePlotCount(island);
            int limit = plotService.getSlotLimit(island);
            player.sendMessage(messages.format("plot_limit", "current", String.valueOf(active), "limit", String.valueOf(limit)));
            return true;
        }
        if (args.length < 2) {
            guiManager.openCreationGui(player, island);
            return true;
        }
        Optional<CropType> cropType = CropType.fromString(args[1]);
        if (cropType.isEmpty()) {
            player.sendMessage(messages.get("invalid_crop"));
            return true;
        }
        givePlotCore(player, island, cropType.get());
        return true;
    }

    private boolean handleList(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.get("no_permission"));
            return true;
        }
        if (!checkPermission(player, "pf.user.list")) {
            return true;
        }
        Island island = resolveIslandOrInform(player);
        if (island == null) {
            return true;
        }
        List<PlotRecord> plots = plotService.listPlots(island.getUniqueId());
        List<PlotRecord> active = plots.stream().filter(PlotRecord::active).collect(Collectors.toList());
        if (active.isEmpty()) {
            player.sendMessage(messages.get("no_plots"));
            return true;
        }
        int limit = plotService.getSlotLimit(island);
        player.sendMessage(messages.format("plot_list_header", "current", String.valueOf(active.size()), "limit", String.valueOf(limit)));
        active.forEach(plot -> player.sendMessage(messages.format("plot_info_body",
                "crop", plot.cropType().name(),
                "size", String.valueOf(plot.radius() * 2 + 1),
                "efficiency", String.format(Locale.ENGLISH, "%.2f", plot.efficiencyMultiplier()),
                "capacity", String.format(Locale.ENGLISH, "%.2f", plot.capacityPerHour()))));
        return true;
    }

    private boolean handleInfo(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(messages.get("plot_not_found"));
            return true;
        }
        UUID plotId = parseUuid(args[1]);
        if (plotId == null) {
            sender.sendMessage(messages.get("plot_not_found"));
            return true;
        }
        PlotRecord plot = plotService.getPlot(plotId).orElse(null);
        if (plot == null) {
            sender.sendMessage(messages.get("plot_not_found"));
            return true;
        }
        if (sender instanceof Player player) {
            if (!checkPermission(player, "pf.user.info")) {
                return true;
            }
            org.bukkit.World world = Bukkit.getWorld(plot.world());
            if (world == null) {
                player.sendMessage(messages.get("invalid_world"));
                return true;
            }
            Island island = SuperiorSkyblockBridge.getIslandAt(new Location(world, plot.x(), plot.y(), plot.z()));
            if (island == null || !SuperiorSkyblockBridge.canManage(player.getUniqueId(), island)) {
                player.sendMessage(messages.get("no_permission"));
                return true;
            }
            guiManager.openInfoGui(player, plot);
            return true;
        }

        sender.sendMessage(messages.format("plot_info_header", "plotId", plot.plotId().toString()));
        long diff = plot.nextAt() - System.currentTimeMillis();
        long seconds = Math.max(0, diff / 1000L);
        sender.sendMessage(messages.format("plot_info_body",
                "crop", plot.cropType().name(),
                "size", String.valueOf(plot.radius() * 2 + 1),
                "efficiency", String.format(Locale.ENGLISH, "%.2f", plot.efficiencyMultiplier()),
                "capacity", String.format(Locale.ENGLISH, "%.2f", plot.capacityPerHour())));
        sender.sendMessage(messages.format("plot_info_schedule",
                "interval", String.valueOf(plot.intervalMinutes()),
                "time", String.valueOf(seconds)));
        return true;
    }

    private boolean handleRescan(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.get("no_permission"));
            return true;
        }
        if (!checkPermission(player, "pf.user.rescan")) {
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage(messages.get("plot_not_found"));
            return true;
        }
        UUID plotId = parseUuid(args[1]);
        if (plotId == null) {
            sender.sendMessage(messages.get("plot_not_found"));
            return true;
        }
        PlotRecord plot = plotService.getPlot(plotId).orElse(null);
        if (plot == null) {
            sender.sendMessage(messages.get("plot_not_found"));
            return true;
        }
        org.bukkit.World world = Bukkit.getWorld(plot.world());
        if (world == null) {
            player.sendMessage(messages.get("invalid_world"));
            return true;
        }
        Island island = SuperiorSkyblockBridge.getIslandAt(new Location(world, plot.x(), plot.y(), plot.z()));
        if (island == null || !SuperiorSkyblockBridge.canManage(player.getUniqueId(), island)) {
            player.sendMessage(messages.get("no_permission"));
            return true;
        }
        try {
            ScanResult result = plotService.rescanPlot(plotId, player.getUniqueId());
            player.sendMessage(messages.format("rescan_ok", "per_hour", String.format(Locale.ENGLISH, "%.2f", result.capacityPerHour())));
        } catch (PlotCreationException exception) {
            player.sendMessage(exception.getMessage());
        } catch (Exception exception) {
            player.sendMessage(exception.getMessage());
        }
        return true;
    }

    private boolean handleRemove(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.get("no_permission"));
            return true;
        }
        if (!checkPermission(player, "pf.user.remove")) {
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage(messages.get("plot_not_found"));
            return true;
        }
        UUID plotId = parseUuid(args[1]);
        if (plotId == null) {
            sender.sendMessage(messages.get("plot_not_found"));
            return true;
        }
        PlotRecord plot = plotService.getPlot(plotId).orElse(null);
        if (plot == null) {
            sender.sendMessage(messages.get("plot_not_found"));
            return true;
        }
        org.bukkit.World world = Bukkit.getWorld(plot.world());
        if (world != null) {
            Island island = SuperiorSkyblockBridge.getIslandAt(new Location(world, plot.x(), plot.y(), plot.z()));
            if (island == null || !SuperiorSkyblockBridge.canManage(player.getUniqueId(), island)) {
                player.sendMessage(messages.get("no_permission"));
                return true;
            }
            plotService.removePlot(plot, true);
            Location location = new Location(world, plot.x(), plot.y(), plot.z());
            location.getBlock().setType(Material.AIR);
        } else {
            player.sendMessage(messages.get("invalid_world"));
            return true;
        }
        player.sendMessage(messages.get("plot_removed"));
        return true;
    }

    private boolean handleUpgrade(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.get("no_permission"));
            return true;
        }
        if (!checkPermission(player, "pf.user.upgrade")) {
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage(messages.get("plot_not_found"));
            return true;
        }
        String type = args[1].toLowerCase(Locale.ROOT);
        UUID plotId = parseUuid(args[2]);
        if (plotId == null) {
            player.sendMessage(messages.get("plot_not_found"));
            return true;
        }
        PlotRecord plot = plotService.getPlot(plotId).orElse(null);
        if (plot == null) {
            player.sendMessage(messages.get("plot_not_found"));
            return true;
        }
        org.bukkit.World world = Bukkit.getWorld(plot.world());
        if (world == null) {
            player.sendMessage(messages.get("invalid_world"));
            return true;
        }
        Island island = SuperiorSkyblockBridge.getIslandAt(new Location(world, plot.x(), plot.y(), plot.z()));
        if (island == null || !SuperiorSkyblockBridge.canManage(player.getUniqueId(), island)) {
            player.sendMessage(messages.get("no_permission"));
            return true;
        }
        try {
            ScanResult result;
            PlotRecord refreshed;
            if (type.startsWith("rad")) {
                result = plotService.upgradeRadius(plot, player.getUniqueId());
                refreshed = plotService.getPlot(plotId).orElse(plot);
                player.sendMessage(messages.format("upgrade_success",
                        "type", messages.get("upgrade_type_radius"),
                        "value", String.valueOf(refreshed.radius())));
            } else {
                result = plotService.upgradeEfficiency(plot, player.getUniqueId());
                refreshed = plotService.getPlot(plotId).orElse(plot);
                player.sendMessage(messages.format("upgrade_success",
                        "type", messages.get("upgrade_type_efficiency"),
                        "value", String.format(Locale.ENGLISH, "%.2fx", refreshed.efficiencyMultiplier())));
            }
            player.sendMessage(messages.format("rescan_ok", "per_hour", String.format(Locale.ENGLISH, "%.2f", result.capacityPerHour())));
        } catch (PlotCreationException exception) {
            player.sendMessage(exception.getMessage());
        } catch (Exception exception) {
            player.sendMessage(messages.get("upgrade_max"));
        }
        return true;
    }

    private boolean handleReturn(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.get("no_permission"));
            return true;
        }
        if (!checkPermission(player, "pf.user.enter")) {
            return true;
        }
        if (plotService.returnFromFarm(player, false)) {
            player.sendMessage(messages.get("return_success"));
        } else {
            player.sendMessage(messages.get("return_unavailable"));
        }
        return true;
    }

    private void givePlotCore(Player player, Island island, CropType cropType) {
        UUID plotId = UUID.randomUUID();
        int tier = configuration.radiusTiers().isEmpty() ? 1 : configuration.radiusTiers().get(0).tier();
        int radius = configuration.radiusForTier(tier);
        double baseMultiplier = configuration.baseEfficiencyMultiplier();
        player.getInventory().addItem(PlotItemFactory.createPlotCore(plotId, null, cropType, radius, tier, baseMultiplier));
        player.sendMessage(messages.get("create_given"));
    }

    private boolean checkPermission(CommandSender sender, String permission) {
        if (permission == null || permission.isEmpty()) {
            return true;
        }
        if (sender.hasPermission(permission)) {
            return true;
        }
        sender.sendMessage(messages.get("no_permission"));
        return false;
    }

    private UUID parseUuid(String input) {
        try {
            return UUID.fromString(input);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private Island resolveIslandOrInform(Player player) {
        Optional<Island> islandOptional = SuperiorSkyblockBridge.islandOfPlayer(player.getUniqueId());
        if (islandOptional.isEmpty()) {
            player.sendMessage(messages.get("no_island"));
            return null;
        }
        return islandOptional.get();
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return StringUtil.copyPartialMatches(args[0].toLowerCase(Locale.ROOT), List.of("create", "list", "info", "rescan", "remove", "upgrade", "return"), new ArrayList<>());
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("create")) {
            List<String> crops = new ArrayList<>();
            for (CropType type : CropType.values()) {
                crops.add(type.name().toLowerCase(Locale.ROOT));
            }
            return crops.stream().filter(entry -> entry.startsWith(args[1].toLowerCase(Locale.ROOT))).collect(Collectors.toList());
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("upgrade")) {
                return StringUtil.copyPartialMatches(args[1].toLowerCase(Locale.ROOT), List.of("radius", "efficiency"), new ArrayList<>());
            }
            if (sub.equals("info") || sub.equals("rescan") || sub.equals("remove")) {
                if (sender instanceof Player player) {
                    return suggestPlotIds(player, args[1]);
                }
            }
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("upgrade")) {
            if (sender instanceof Player player) {
                return suggestPlotIds(player, args[2]);
            }
        }
        return Collections.emptyList();
    }

    private List<String> suggestPlotIds(Player player, String prefix) {
        return SuperiorSkyblockBridge.islandOfPlayer(player.getUniqueId())
                .map(island -> {
                    List<String> suggestions = new ArrayList<>();
                    for (PlotRecord plot : plotService.listPlots(island.getUniqueId())) {
                        if (!plot.active()) {
                            continue;
                        }
                        String id = plot.plotId().toString();
                        if (StringUtil.startsWithIgnoreCase(id, prefix)) {
                            suggestions.add(id);
                        }
                    }
                    return suggestions;
                })
                .orElseGet(ArrayList::new);
    }
}
