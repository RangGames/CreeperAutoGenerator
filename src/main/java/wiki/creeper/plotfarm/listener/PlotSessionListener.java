package wiki.creeper.plotfarm.listener;

import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import wiki.creeper.plotfarm.config.PlotFarmConfiguration;
import wiki.creeper.plotfarm.service.PlotService;

public final class PlotSessionListener implements Listener {

    private final PlotService plotService;
    private final PlotFarmConfiguration configuration;
    private final Plugin plugin;

    public PlotSessionListener(PlotService plotService, PlotFarmConfiguration configuration, Plugin plugin) {
        this.plotService = plotService;
        this.configuration = configuration;
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (isInFarmWorld(event.getPlayer().getWorld().getName())) {
            plotService.returnFromFarm(event.getPlayer(), false);
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (isInFarmWorld(event.getPlayer().getWorld().getName())) {
            Bukkit.getScheduler().runTask(plugin, () -> plotService.returnFromFarm(event.getPlayer(), false));
        }
    }

    private boolean isInFarmWorld(String worldName) {
        return worldName != null && worldName.equalsIgnoreCase(configuration.farmWorld().worldName());
    }
}
