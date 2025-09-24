package wiki.creeper.plotfarm.listener;

import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;

import wiki.creeper.plotfarm.model.PlotRecord;
import wiki.creeper.plotfarm.message.PlotMessages;
import wiki.creeper.plotfarm.service.PlotService;
import wiki.creeper.plotfarm.config.PlotFarmConfiguration;
import wiki.creeper.plotfarm.ssb.SuperiorSkyblockBridge;

public final class FarmWorldProtectionListener implements Listener {

    private final PlotService plotService;
    private final PlotMessages messages;
    private final PlotFarmConfiguration configuration;

    public FarmWorldProtectionListener(PlotService plotService, PlotMessages messages, PlotFarmConfiguration configuration) {
        this.plotService = plotService;
        this.messages = messages;
        this.configuration = configuration;
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onBlockPlace(BlockPlaceEvent event) {
        Location location = event.getBlockPlaced().getLocation();
        if (!isFarmWorld(location)) {
            return;
        }
        if (!isAllowed(event.getPlayer(), location)) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(messages.get("outside_plot_area"));
            return;
        }
        plotService.findPlotByFarmLocation(location).ifPresent(plot -> {
            int maxY = plot.farmY() + configuration.farmWorld().interiorHeight() - 1;
            if (location.getBlockY() > maxY) {
                event.setCancelled(true);
                event.getPlayer().sendMessage(messages.format("farm_height_limit", "height", String.valueOf(maxY)));
            }
        }
        );
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!isFarmWorld(event.getBlock().getLocation())) {
            return;
        }
        if (!isAllowed(event.getPlayer(), event.getBlock().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(messages.get("outside_plot_area"));
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (!isFarmWorld(event.getBlock().getLocation())) {
            return;
        }
        if (!isAllowed(event.getPlayer(), event.getBlock().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(messages.get("outside_plot_area"));
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        if (!isFarmWorld(event.getBlock().getLocation())) {
            return;
        }
        if (!isAllowed(event.getPlayer(), event.getBlock().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(messages.get("outside_plot_area"));
        }
    }

    private boolean isFarmWorld(Location location) {
        return location != null
                && location.getWorld() != null
                && location.getWorld().getName().equalsIgnoreCase(configuration.farmWorld().worldName());
    }

    private boolean isAllowed(org.bukkit.entity.Player player, Location location) {
        if (player != null && player.hasPermission("pf.admin.*")) {
            return true;
        }
        if (location == null) {
            return false;
        }
        java.util.Optional<PlotRecord> plotOptional = plotService.findPlotByFarmLocation(location);
        if (plotOptional.isEmpty()) {
            return false;
        }
        PlotRecord plot = plotOptional.get();
        java.util.UUID islandId = plot.islandId();
        return SuperiorSkyblockBridge.islandOfPlayer(player.getUniqueId())
                .map(island -> island.getUniqueId().equals(islandId))
                .orElse(false);
    }
}
