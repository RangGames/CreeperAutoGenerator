package wiki.creeper.plotfarm.listener;

import java.util.Arrays;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.inventory.EquipmentSlot;

import com.bgsoftware.superiorskyblock.api.island.Island;

import wiki.creeper.plotfarm.api.PlotFarmAPI;
import wiki.creeper.plotfarm.api.PlotSnapshot;
import wiki.creeper.plotfarm.config.PlotFarmConfiguration;
import wiki.creeper.plotfarm.crop.CropType;
import wiki.creeper.plotfarm.model.PlotRecord;
import wiki.creeper.plotfarm.gui.PlotGuiManager;
import wiki.creeper.plotfarm.message.PlotMessages;
import wiki.creeper.plotfarm.service.PlotCreationException;
import wiki.creeper.plotfarm.service.PlotService;
import wiki.creeper.plotfarm.ssb.SuperiorSkyblockBridge;
import wiki.creeper.plotfarm.util.PlotItemFactory;
import wiki.creeper.plotfarm.util.PlotKeys;
import wiki.creeper.plotfarm.util.UuidUtil;

public final class PlotListeners implements Listener {

    private final Plugin plugin;
    private final PlotService plotService;
    private final PlotFarmConfiguration configuration;
    private final PlotMessages messages;
    private final PlotGuiManager guiManager;

    public PlotListeners(Plugin plugin, PlotService plotService, PlotFarmConfiguration configuration, PlotMessages messages, PlotGuiManager guiManager) {
        this.plugin = plugin;
        this.plotService = plotService;
        this.configuration = configuration;
        this.messages = messages;
        this.guiManager = guiManager;
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        ItemStack item = event.getItemInHand();
        if (!item.hasItemMeta()) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        PersistentDataContainer container = meta.getPersistentDataContainer();
        if (!container.has(PlotKeys.PLOT_ID, PersistentDataType.BYTE_ARRAY)) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.hasPermission("pf.user.create")) {
            player.sendMessage(messages.get("no_permission"));
            event.setCancelled(true);
            return;
        }
        byte[] plotBytes = container.get(PlotKeys.PLOT_ID, PersistentDataType.BYTE_ARRAY);
        byte[] islandBytes = container.get(PlotKeys.ISLAND_ID, PersistentDataType.BYTE_ARRAY);
        String cropRaw = container.get(PlotKeys.CROP_TYPE, PersistentDataType.STRING);
        if (plotBytes == null || cropRaw == null) {
            event.setCancelled(true);
            return;
        }
        UUID plotId = UuidUtil.fromBytes(plotBytes);
        UUID islandId = islandBytes != null ? UuidUtil.fromBytes(islandBytes) : null;
        Integer radiusStored = container.get(PlotKeys.RADIUS, PersistentDataType.INTEGER);
        int tier = container.getOrDefault(PlotKeys.TIER, PersistentDataType.INTEGER, 0);
        Double efficiencyStored = container.get(PlotKeys.EFFICIENCY_MULTIPLIER, PersistentDataType.DOUBLE);
        CropType cropType = CropType.fromString(cropRaw).orElseThrow(() -> new IllegalStateException("Unknown crop"));
        Island expectedIsland = islandId != null ? SuperiorSkyblockBridge.getIsland(islandId).orElse(null) : null;
        Island locationIsland = SuperiorSkyblockBridge.getIslandAt(event.getBlockPlaced().getLocation());
        if (expectedIsland == null) {
            if (locationIsland != null) {
                expectedIsland = locationIsland;
                islandId = expectedIsland.getUniqueId();
            } else {
                expectedIsland = SuperiorSkyblockBridge.islandOfPlayer(player.getUniqueId()).orElse(null);
                if (expectedIsland == null) {
                    player.sendMessage(messages.get("no_island"));
                    event.setCancelled(true);
                    return;
                }
                islandId = expectedIsland.getUniqueId();
            }
        }
        if (locationIsland != null && locationIsland.getUniqueId() != null && !locationIsland.getUniqueId().equals(islandId)) {
            player.sendMessage(messages.get("no_permission"));
            event.setCancelled(true);
            return;
        }
        if (!SuperiorSkyblockBridge.canManage(player.getUniqueId(), expectedIsland)) {
            player.sendMessage(messages.get("no_permission"));
            event.setCancelled(true);
            return;
        }
        Island island = locationIsland != null ? locationIsland : expectedIsland;
        int radius = radiusStored != null ? radiusStored : configuration.radiusForTier(tier);
        double efficiencyMultiplier = efficiencyStored != null
                ? efficiencyStored
                : configuration.efficiencyMultiplierForTier(tier);
        Location location = event.getBlockPlaced().getLocation();
        Block headroomBlock = location.clone().add(0, 1, 0).getBlock();
        if (!headroomBlock.isEmpty() && headroomBlock.getType() != Material.AIR) {
            player.sendMessage(messages.get("chest_blocked"));
            event.setCancelled(true);
            return;
        }

        EquipmentSlot hand = event.getHand();
        ItemStack coreCopy = item.clone();
        Location blockLocation = location.clone();
        Island finalIsland = island;
        event.setCancelled(true);

        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) {
                player.getInventory().addItem(coreCopy);
                player.updateInventory();
                return;
            }
            if (!consumePlotCore(player, hand, coreCopy)) {
                return;
            }
            Block targetBlock = blockLocation.getBlock();
            if (!targetBlock.isEmpty() && targetBlock.getType() != Material.AIR) {
                player.sendMessage(messages.get("chest_blocked"));
                player.getInventory().addItem(coreCopy);
                player.updateInventory();
                return;
            }
            Block targetAbove = blockLocation.clone().add(0, 1, 0).getBlock();
            if (!targetAbove.isEmpty() && targetAbove.getType() != Material.AIR) {
                player.sendMessage(messages.get("chest_blocked"));
                player.getInventory().addItem(coreCopy);
                player.updateInventory();
                return;
            }
            try {
                PlotRecord record = plotService.createPlot(plotId, finalIsland, player.getUniqueId(), cropType, blockLocation, radius, efficiencyMultiplier, tier);
                Block plotBlock = blockLocation.getBlock();
                plotBlock.setType(Material.PURPLE_SHULKER_BOX, false);
                if (!applyPersistentData(plotBlock.getState(), record, cropType)) {
                    schedulePersistentDataUpdate(blockLocation, record, cropType);
                }

                PlotSnapshot snapshot = new PlotSnapshot(
                        record.plotId(),
                        record.islandId(),
                        record.ownerUuid(),
                        record.cropType(),
                        record.tier(),
                        record.radius(),
                        record.efficiencyMultiplier(),
                        record.capacityPerHour(),
                        record.tilesWeight(),
                        record.alphaUsed(),
                        record.world(),
                        record.x(),
                        record.y(),
                        record.z(),
                        record.farmWorld(),
                        record.farmX(),
                        record.farmY(),
                        record.farmZ(),
                        record.homeServer(),
                        record.intervalMinutes(),
                        record.remainder(),
                        record.nextAt(),
                        record.active(),
                        record.createdAt()
                );
                PlotFarmAPI.firePlotCreate(snapshot, player.getUniqueId(), blockLocation.clone());
                player.sendMessage(messages.format("created", "crop", cropType.name()));
            } catch (PlotCreationException exception) {
                player.sendMessage(exception.getMessage());
                player.getInventory().addItem(coreCopy);
                player.updateInventory();
            } catch (Exception exception) {
                player.sendMessage(exception.getMessage() != null ? exception.getMessage() : messages.get("invalid_world"));
                player.getInventory().addItem(coreCopy);
                player.updateInventory();
            }
        });
    }

    @EventHandler
    public void onBlockInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (event.getClickedBlock() == null || event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block block = event.getClickedBlock();
        Material type = block.getType();
        if (type != Material.LODESTONE && type != Material.PURPLE_SHULKER_BOX) {
            return;
        }
        BlockState state = block.getState();
        if (!(state instanceof TileState tileState)) {
            return;
        }
        PersistentDataContainer container = tileState.getPersistentDataContainer();
        byte[] raw = container.get(PlotKeys.PLOT_ID, PersistentDataType.BYTE_ARRAY);
        if (raw == null) {
            return;
        }
        UUID plotId = UuidUtil.fromBytes(raw);
        Player player = event.getPlayer();
        PlotRecord plot = plotService.getPlot(plotId).orElse(null);
        if (plot == null) {
            return;
        }
        boolean allowed = SuperiorSkyblockBridge.islandOfPlayer(player.getUniqueId())
                .map(island -> island.getUniqueId().equals(plot.islandId()))
                .orElse(false);
        boolean adminBypass = player.hasPermission("pf.admin.*");
        if (!allowed && !adminBypass) {
            event.setCancelled(true);
            player.sendMessage(messages.get("no_permission"));
            return;
        }
        boolean isShulker = type == Material.PURPLE_SHULKER_BOX;
        if (!isShulker) {
            if (!player.hasPermission("pf.user.info")) {
                player.sendMessage(messages.get("no_permission"));
                event.setCancelled(true);
                return;
            }
            guiManager.openInfoGui(player, plot);
            event.setCancelled(true);
            return;
        }
        if (!player.isSneaking()) {
            return;
        }
        event.setCancelled(true);
        if (!player.hasPermission("pf.user.info") && !adminBypass) {
            player.sendMessage(messages.get("no_permission"));
            return;
        }
        guiManager.openInfoGui(player, plot);
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        BlockState state = block.getState();
        if (!(state instanceof TileState tileState)) {
            return;
        }
        PersistentDataContainer container = tileState.getPersistentDataContainer();
        if (!container.has(PlotKeys.PLOT_ID, PersistentDataType.BYTE_ARRAY)) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.hasPermission("pf.user.remove")) {
            player.sendMessage(messages.get("no_permission"));
            event.setCancelled(true);
            return;
        }
        UUID plotId = UuidUtil.fromBytes(container.get(PlotKeys.PLOT_ID, PersistentDataType.BYTE_ARRAY));
        PlotRecord plot = plotService.getPlot(plotId).orElse(null);
        if (plot == null) {
            return;
        }
        Island island = SuperiorSkyblockBridge.getIslandAt(block.getLocation());
        if (island == null || !SuperiorSkyblockBridge.canManage(player.getUniqueId(), island)) {
            player.sendMessage(messages.get("no_permission"));
            event.setCancelled(true);
            return;
        }
        plotService.removePlot(plot, false);
        event.setDropItems(false);
        block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5),
                PlotItemFactory.createPlotCore(plot.plotId(), null, plot.cropType(), plot.radius(), plot.tier(), plot.efficiencyMultiplier()));
        player.sendMessage(messages.get("plot_removed"));
    }

    private boolean consumePlotCore(Player player, EquipmentSlot hand, ItemStack template) {
        if (removeFromSlot(player, hand, template)) {
            return true;
        }
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack stack = contents[slot];
            if (matchesPlotCore(stack, template)) {
                int amount = stack.getAmount() - 1;
                if (amount <= 0) {
                    player.getInventory().setItem(slot, null);
                } else {
                    stack.setAmount(amount);
                }
                player.updateInventory();
                return true;
            }
        }
        return false;
    }

    private boolean removeFromSlot(Player player, EquipmentSlot hand, ItemStack template) {
        ItemStack stack = hand == EquipmentSlot.HAND ? player.getInventory().getItemInMainHand() : player.getInventory().getItemInOffHand();
        if (!matchesPlotCore(stack, template)) {
            return false;
        }
        int amount = stack.getAmount() - 1;
        if (amount <= 0) {
            if (hand == EquipmentSlot.HAND) {
                player.getInventory().setItemInMainHand(null);
            } else {
                player.getInventory().setItemInOffHand(null);
            }
        } else {
            stack.setAmount(amount);
        }
        player.updateInventory();
        return true;
    }

    private boolean matchesPlotCore(ItemStack stack, ItemStack template) {
        if (stack == null || template == null) {
            return false;
        }
        if (stack.getType() != template.getType()) {
            return false;
        }
        if (!stack.hasItemMeta() || !template.hasItemMeta()) {
            return false;
        }
        byte[] stackId = stack.getItemMeta().getPersistentDataContainer().get(PlotKeys.PLOT_ID, PersistentDataType.BYTE_ARRAY);
        byte[] templateId = template.getItemMeta().getPersistentDataContainer().get(PlotKeys.PLOT_ID, PersistentDataType.BYTE_ARRAY);
        return stackId != null && templateId != null && java.util.Arrays.equals(stackId, templateId);
    }

    private boolean applyPersistentData(BlockState state, PlotRecord record, CropType cropType) {
        if (!(state instanceof TileState tileState)) {
            return false;
        }
        PersistentDataContainer container = tileState.getPersistentDataContainer();
        container.set(PlotKeys.PLOT_ID, PersistentDataType.BYTE_ARRAY, UuidUtil.toBytes(record.plotId()));
        container.set(PlotKeys.ISLAND_ID, PersistentDataType.BYTE_ARRAY, UuidUtil.toBytes(record.islandId()));
        container.set(PlotKeys.CROP_TYPE, PersistentDataType.STRING, cropType.name());
        container.set(PlotKeys.RADIUS, PersistentDataType.INTEGER, record.radius());
        container.set(PlotKeys.TIER, PersistentDataType.INTEGER, record.tier());
        container.set(PlotKeys.GENERATOR_FLAG, PersistentDataType.BYTE, (byte) 1);
        container.set(PlotKeys.EFFICIENCY_MULTIPLIER, PersistentDataType.DOUBLE, record.efficiencyMultiplier());
        tileState.update(true, false);
        return true;
    }

    private void schedulePersistentDataUpdate(Location coreLocation, PlotRecord record, CropType cropType) {
        BukkitScheduler scheduler = plugin.getServer().getScheduler();
        scheduler.runTask(plugin, () -> {
            Block coreBlock = coreLocation.getBlock();
            if (coreBlock.getType() == Material.LODESTONE || coreBlock.getType() == Material.PURPLE_SHULKER_BOX) {
                applyPersistentData(coreBlock.getState(), record, cropType);
            }
            Block chestBlock = coreLocation.clone().add(0, 1, 0).getBlock();
            if (chestBlock.getType() == Material.PURPLE_SHULKER_BOX) {
                applyPersistentData(chestBlock.getState(), record, cropType);
            }
        });
    }
}
