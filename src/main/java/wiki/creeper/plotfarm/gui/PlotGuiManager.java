package wiki.creeper.plotfarm.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import com.bgsoftware.superiorskyblock.api.island.Island;

import wiki.creeper.plotfarm.config.PlotFarmConfiguration;
import wiki.creeper.plotfarm.config.PlotFarmConfiguration.CropConfiguration;
import wiki.creeper.plotfarm.crop.CropType;
import wiki.creeper.plotfarm.message.PlotMessages;
import wiki.creeper.plotfarm.model.PlotRecord;
import wiki.creeper.plotfarm.scan.ScanResult;
import wiki.creeper.plotfarm.service.PlotCreationException;
import wiki.creeper.plotfarm.service.PlotService;
import wiki.creeper.plotfarm.util.PlotItemFactory;
import wiki.creeper.plotfarm.util.PlotKeys;
import wiki.creeper.plotfarm.util.UuidUtil;

public final class PlotGuiManager {

    private static final int NEXT_PAYOUT_SLOT = 22;

    private final Plugin plugin;
    private final PlotFarmConfiguration configuration;
    private final PlotMessages messages;
    private final PlotService plotService;
    private final Map<UUID, PlotCreationSession> creationSessions = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> infoUpdateTasks = new ConcurrentHashMap<>();

    public PlotGuiManager(Plugin plugin, PlotFarmConfiguration configuration, PlotMessages messages, PlotService plotService) {
        this.plugin = plugin;
        this.configuration = configuration;
        this.messages = messages;
        this.plotService = plotService;
    }

    public void openCreationGui(Player player, Island island) {
        int active = plotService.getActivePlotCount(island);
        int limit = plotService.getSlotLimit(island);
        if (active >= limit) {
            player.sendMessage(messages.format("plot_limit", "current", String.valueOf(active), "limit", String.valueOf(limit)));
            return;
        }
        PlotCreationHolder holder = new PlotCreationHolder();
        int size = Math.max(9, ((CropType.values().length - 1) / 9 + 1) * 9);
        Inventory inventory = Bukkit.createInventory(holder, size, messages.get("create_gui_title"));
        int slot = 0;
        for (CropType cropType : CropType.values()) {
            CropConfiguration cropConfiguration = configuration.crops().get(cropType);
            Material icon = cropType.payoutMaterial();
            ItemStack item = new ItemStack(icon);
            ItemMeta meta = item.getItemMeta();
            meta.setDisplayName(styleTitle(prettifyName(cropType), ChatColor.AQUA));
            if (cropConfiguration != null) {
                List<String> lore = new ArrayList<>();
                lore.add(formatStatLine("Base Yield", String.format(Locale.ENGLISH, "%.2f", cropConfiguration.basePerTilePerHour())));
                lore.add(formatStatLine("Hour Cap", String.format(Locale.ENGLISH, "%.2f", cropConfiguration.capPerHour())));
                lore.add(" ");
                lore.add(formatHint("Left-click to receive a core."));
                meta.setLore(lore);
            }
            meta.getPersistentDataContainer().set(PlotKeys.GUI_ACTION, PersistentDataType.STRING, "create");
            meta.getPersistentDataContainer().set(PlotKeys.GUI_PAYLOAD, PersistentDataType.STRING, cropType.name());
            item.setItemMeta(meta);
            inventory.setItem(slot++, item);
        }
        creationSessions.put(player.getUniqueId(), new PlotCreationSession(player.getUniqueId(), island));
        player.openInventory(inventory);
    }

    public void handleCropSelection(Player player, CropType cropType) {
        if (!player.hasPermission("pf.user.create")) {
            player.sendMessage(messages.get("no_permission"));
            return;
        }
        PlotCreationSession session = creationSessions.remove(player.getUniqueId());
        if (session == null) {
            return;
        }
        int active = plotService.getActivePlotCount(session.island());
        int limit = plotService.getSlotLimit(session.island());
        if (active >= limit) {
            player.sendMessage(messages.format("plot_limit", "current", String.valueOf(active), "limit", String.valueOf(limit)));
            return;
        }
        int tier = configuration.radiusTiers().isEmpty() ? 1 : configuration.radiusTiers().get(0).tier();
        int radius = configuration.radiusForTier(tier);
        double baseMultiplier = configuration.baseEfficiencyMultiplier();
        ItemStack core = PlotItemFactory.createPlotCore(UUID.randomUUID(), null, cropType, radius, tier, baseMultiplier);
        player.getInventory().addItem(core);
        player.sendMessage(messages.get("create_given"));
    }

    public boolean isCreationInventory(Inventory inventory) {
        return inventory != null && inventory.getHolder() instanceof PlotCreationHolder;
    }

    public void clearSession(UUID playerId) {
        creationSessions.remove(playerId);
        stopInfoUpdater(playerId);
    }

    public boolean isInfoInventory(Inventory inventory) {
        return inventory != null && inventory.getHolder() instanceof PlotInfoHolder;
    }

    public void openInfoGui(Player player, PlotRecord plot) {
        if (plot == null) {
            player.sendMessage(messages.get("plot_not_found"));
            return;
        }
        PlotInfoHolder holder = new PlotInfoHolder(plot.plotId());
        Inventory inventory = Bukkit.createInventory(holder, 45, messages.get("info_gui_title"));
        ItemStack filler = createFillerPane();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            inventory.setItem(slot, filler.clone());
        }

        inventory.setItem(4, createSectionItem(Material.OAK_SIGN, messages.get("info_section_overview"), ChatColor.GOLD));
        inventory.setItem(38, createSectionItem(Material.DARK_OAK_SIGN, messages.get("info_section_actions"), ChatColor.LIGHT_PURPLE));

        inventory.setItem(20, createInfoItem(plot));
        inventory.setItem(22, createNextPayoutItem(plot));
        inventory.setItem(24, createFarmLocationItem(plot));

        inventory.setItem(30, createButton(Material.CLOCK,
                messages.get("info_button_rescan"),
                List.of(messages.get("info_button_rescan_lore")),
                "info_rescan", plot.plotId(), ChatColor.AQUA));
        inventory.setItem(32, createButton(Material.ENDER_EYE,
                messages.get("info_button_enter"),
                List.of(messages.get("info_button_enter_lore")),
                "info_enter", plot.plotId(), ChatColor.GREEN));
        inventory.setItem(34, createButton(Material.DIAMOND_AXE,
                messages.get("info_button_upgrade_radius"),
                List.of(messages.get("info_button_upgrade_radius_lore")),
                "info_upgrade_radius", plot.plotId(), ChatColor.BLUE));
        inventory.setItem(35, createButton(Material.BLAZE_POWDER,
                messages.get("info_button_upgrade_efficiency"),
                List.of(messages.get("info_button_upgrade_efficiency_lore")),
                "info_upgrade_efficiency", plot.plotId(), ChatColor.GOLD));

        inventory.setItem(40, createButton(Material.BARRIER,
                messages.get("info_button_remove"),
                List.of(messages.get("info_button_remove_lore")),
                "info_remove", plot.plotId(), ChatColor.RED));

        player.openInventory(inventory);
        startInfoUpdater(player, plot.plotId());
    }


    public void reopenInfoGui(Player player, UUID plotId) {
        plotService.getPlot(plotId).ifPresentOrElse(
                plot -> openInfoGui(player, plot),
                () -> player.sendMessage(messages.get("plot_not_found"))
        );
    }

    public void handleInfoAction(Player player, UUID plotId, String action) {
        plotService.getPlot(plotId).ifPresentOrElse(plot -> {
            try {
                switch (action) {
                    case "info_enter" -> {
                        if (!player.hasPermission("pf.user.enter")) {
                            player.sendMessage(messages.get("no_permission"));
                            return;
                        }
                        plotService.teleportToFarm(player, plot);
                        player.sendMessage(messages.get("enter_success"));
                        player.closeInventory();
                    }
                    case "info_rescan" -> {
                        if (!player.hasPermission("pf.user.rescan")) {
                            player.sendMessage(messages.get("no_permission"));
                            return;
                        }
                        ScanResult result = plotService.rescanPlot(plotId, player.getUniqueId());
                        player.sendMessage(messages.format("rescan_ok", "per_hour", String.format(Locale.ENGLISH, "%.2f", result.capacityPerHour())));
                        reopenInfoGui(player, plotId);
                    }
                    case "info_upgrade_radius" -> {
                        if (!player.hasPermission("pf.user.upgrade")) {
                            player.sendMessage(messages.get("no_permission"));
                            return;
                        }
                        ScanResult result = plotService.upgradeRadius(plot, player.getUniqueId());
                        PlotRecord updated = plotService.getPlot(plotId).orElse(plot);
                        player.sendMessage(messages.format("upgrade_success", "type", messages.get("upgrade_type_radius"), "value", String.valueOf(updated.radius())));
                        player.sendMessage(messages.format("rescan_ok", "per_hour", String.format(Locale.ENGLISH, "%.2f", result.capacityPerHour())));
                        reopenInfoGui(player, plotId);
                    }
                    case "info_upgrade_efficiency" -> {
                        if (!player.hasPermission("pf.user.upgrade")) {
                            player.sendMessage(messages.get("no_permission"));
                            return;
                        }
                        ScanResult result = plotService.upgradeEfficiency(plot, player.getUniqueId());
                        PlotRecord updated = plotService.getPlot(plotId).orElse(plot);
                        player.sendMessage(messages.format("upgrade_success", "type", messages.get("upgrade_type_efficiency"), "value", String.format(Locale.ENGLISH, "%.2fx", updated.efficiencyMultiplier())));
                        player.sendMessage(messages.format("rescan_ok", "per_hour", String.format(Locale.ENGLISH, "%.2f", result.capacityPerHour())));
                        reopenInfoGui(player, plotId);
                    }
                    case "info_remove" -> {
                        if (!player.hasPermission("pf.user.remove")) {
                            player.sendMessage(messages.get("no_permission"));
                            return;
                        }
                        plotService.removePlot(plot, true);
                        player.closeInventory();
                        player.sendMessage(messages.get("plot_removed"));
                    }
                    default -> player.sendMessage(messages.get("unknown_command"));
                }
            } catch (PlotCreationException exception) {
                player.sendMessage(exception.getMessage());
            } catch (Exception exception) {
                String message = exception.getMessage();
                player.sendMessage(message != null ? message : messages.get("invalid_world"));
            }
        }, () -> {
            player.sendMessage(messages.get("plot_not_found"));
            player.closeInventory();
        });
    }

    private ItemStack createFillerPane() {
        ItemStack item = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.DARK_GRAY + " ");
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createSectionItem(Material material, String name, ChatColor titleColor) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(styleTitle(name, titleColor));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createFarmLocationItem(PlotRecord plot) {
        ItemStack item = new ItemStack(Material.COMPASS);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(styleTitle(messages.get("info_farm_location_title"), ChatColor.GREEN));
        List<String> lore = new ArrayList<>();
        if (plot.farmWorld() != null && plot.farmX() != null && plot.farmY() != null && plot.farmZ() != null) {
            lore.add(messages.format("info_farm_location_world", "world", plot.farmWorld()));
            lore.add(messages.format("info_farm_location_coords",
                    "x", String.valueOf(plot.farmX()),
                    "y", String.valueOf(plot.farmY()),
                    "z", String.valueOf(plot.farmZ())));
        } else {
            lore.add(messages.get("info_farm_location_unknown"));
        }
        meta.setLore(styleLore(lore));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createInfoItem(PlotRecord plot) {
        ItemStack item = new ItemStack(Material.BOOK);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(styleTitle(messages.get("info_stats_title"), ChatColor.GOLD));
        List<String> lore = new ArrayList<>();
        lore.add(messages.format("info_stats_crop", "crop", plot.cropType().name()));
        lore.add(messages.format("info_stats_radius", "size", String.valueOf(plot.radius() * 2 + 1)));
        lore.add(messages.format("info_stats_efficiency", "efficiency", String.format(Locale.ENGLISH, "%.2f", plot.efficiencyMultiplier())));
        lore.add(messages.format("info_stats_capacity", "capacity", String.format(Locale.ENGLISH, "%.2f", plot.capacityPerHour())));
        lore.add(messages.format("info_stats_location", "x", String.valueOf(plot.x()), "y", String.valueOf(plot.y()), "z", String.valueOf(plot.z()), "world", plot.world()));
        if (plot.farmWorld() != null && plot.farmX() != null && plot.farmY() != null && plot.farmZ() != null) {
            lore.add(messages.format("info_stats_farm_location",
                    "x", String.valueOf(plot.farmX()),
                    "y", String.valueOf(plot.farmY()),
                    "z", String.valueOf(plot.farmZ()),
                    "world", plot.farmWorld()));
        }
        meta.setLore(styleLore(lore));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createNextPayoutItem(PlotRecord plot) {
        ItemStack item = new ItemStack(Material.CLOCK);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(styleTitle(messages.get("info_next_payout_title"), ChatColor.AQUA));
        long seconds = Math.max(0, (plot.nextAt() - System.currentTimeMillis()) / 1000L);
        meta.setLore(styleLore(List.of(
                messages.format("info_next_payout_time", "seconds", String.valueOf(seconds)),
                messages.format("info_next_payout_interval", "interval", String.valueOf(plot.intervalMinutes())))));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createButton(Material material, String name, List<String> lore, String action, UUID plotId) {
        return createButton(material, name, lore, action, plotId, ChatColor.AQUA);
    }

    private ItemStack createButton(Material material, String name, List<String> lore, String action, UUID plotId, ChatColor titleColor) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(styleTitle(name, titleColor));
        List<String> processedLore = new ArrayList<>();
        for (String line : lore) {
            if (line == null) {
                continue;
            }
            for (String part : line.split("\\n")) {
                processedLore.add(part);
            }
        }
        meta.setLore(styleLore(processedLore));
        PersistentDataContainer container = meta.getPersistentDataContainer();
        container.set(PlotKeys.GUI_ACTION, PersistentDataType.STRING, action);
        container.set(PlotKeys.PLOT_ID, PersistentDataType.BYTE_ARRAY, UuidUtil.toBytes(plotId));
        item.setItemMeta(meta);
        return item;
    }

    private void startInfoUpdater(Player player, UUID plotId) {
        UUID playerId = player.getUniqueId();
        stopInfoUpdater(playerId);
        BukkitTask task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline()) {
                stopInfoUpdater(playerId);
                return;
            }
            InventoryView view = player.getOpenInventory();
            if (view == null) {
                stopInfoUpdater(playerId);
                return;
            }
            Inventory topInventory = view.getTopInventory();
            if (!(topInventory.getHolder() instanceof PlotInfoHolder holder) || !holder.getPlotId().equals(plotId)) {
                stopInfoUpdater(playerId);
                return;
            }
            Optional<PlotRecord> optionalPlot = plotService.getPlot(plotId);
            if (optionalPlot.isEmpty()) {
                stopInfoUpdater(playerId);
                return;
            }
            topInventory.setItem(NEXT_PAYOUT_SLOT, createNextPayoutItem(optionalPlot.get()));
        }, 20L, 20L);
        infoUpdateTasks.put(playerId, task);
    }

    private void stopInfoUpdater(UUID playerId) {
        BukkitTask task = infoUpdateTasks.remove(playerId);
        if (task != null) {
            task.cancel();
        }
    }

    private String prettifyName(Enum<?> value) {
        String[] parts = value.name().toLowerCase(Locale.ENGLISH).split("_");
        StringBuilder builder = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return builder.toString();
    }

    private String formatStatLine(String label, String value) {
        return ChatColor.DARK_GRAY + "• " + ChatColor.GRAY + label + ChatColor.DARK_GRAY + ": " + ChatColor.WHITE + value;
    }

    private String formatHint(String text) {
        return ChatColor.GRAY + "" + ChatColor.ITALIC + text;
    }

    private String styleTitle(String raw, ChatColor color) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        if (raw.indexOf(ChatColor.COLOR_CHAR) >= 0) {
            return raw;
        }
        return color + "" + ChatColor.BOLD + raw;
    }

    private List<String> styleLore(List<String> lines) {
        List<String> styled = new ArrayList<>();
        if (lines == null) {
            return styled;
        }
        for (String line : lines) {
            if (line == null) {
                continue;
            }
            if (line.isEmpty()) {
                styled.add(" ");
                continue;
            }
            if (line.indexOf(ChatColor.COLOR_CHAR) >= 0) {
                styled.add(line);
            } else {
                styled.add(ChatColor.DARK_GRAY + "• " + ChatColor.GRAY + line);
            }
        }
        return styled;
    }
}
