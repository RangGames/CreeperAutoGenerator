package wiki.creeper.plotfarm.listener;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;

import wiki.creeper.plotfarm.config.PlotFarmConfiguration;
import wiki.creeper.plotfarm.model.PlotRecord;
import wiki.creeper.plotfarm.service.PlotService;

public final class FarmWorldMovementListener implements Listener {

    private final PlotService plotService;
    private final PlotFarmConfiguration configuration;

    public FarmWorldMovementListener(PlotService plotService, PlotFarmConfiguration configuration) {
        this.plotService = plotService;
        this.configuration = configuration;
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        Location to = event.getTo();
        if (to == null || !isFarmWorld(to)) {
            return;
        }
        int platformY = configuration.farmWorld().platformY();
        if (to.getBlockY() >= platformY) {
            return;
        }
        plotService.findPlotByFarmLocation(to).ifPresent(plot -> {
            Location center = plotService.getFarmCenter(plot);
            center.setY(plot.farmY() + 1.0D);
            center.setYaw(player.getLocation().getYaw());
            center.setPitch(0F);
            player.teleport(center);
            player.setFallDistance(0F);
        });
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onFallDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause != EntityDamageEvent.DamageCause.FALL && cause != EntityDamageEvent.DamageCause.VOID) {
            return;
        }
        Location location = player.getLocation();
        if (!isFarmWorld(location)) {
            return;
        }
        PlotRecord plot = plotService.findPlotByFarmLocation(location).orElse(null);
        if (plot != null) {
            event.setCancelled(true);
            player.setFallDistance(0F);
            if (cause == EntityDamageEvent.DamageCause.VOID) {
                Location center = plotService.getFarmCenter(plot);
                center.setY(plot.farmY() + 1.0D);
                center.setYaw(player.getLocation().getYaw());
                center.setPitch(0F);
                player.teleport(center);
            }
        }
    }

    private boolean isFarmWorld(Location location) {
        return location.getWorld() != null
                && location.getWorld().getName().equalsIgnoreCase(configuration.farmWorld().worldName());
    }
}
