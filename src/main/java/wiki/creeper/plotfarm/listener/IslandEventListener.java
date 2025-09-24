package wiki.creeper.plotfarm.listener;

import com.bgsoftware.superiorskyblock.api.events.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import wiki.creeper.plotfarm.service.PlotService;

public final class IslandEventListener implements Listener {

    private final PlotService plotService;

    public IslandEventListener(PlotService plotService) {
        this.plotService = plotService;
    }

    @EventHandler
    public void onIslandDisband(IslandDisbandEvent event) {
        plotService.deactivateIslandPlots(event.getIsland().getUniqueId());
    }

    @EventHandler
    public void onIslandMemberJoin(IslandJoinEvent event) {
        plotService.handleIslandMembershipChange(event.getIsland());
    }

    @EventHandler
    public void onIslandMemberLeave(IslandQuitEvent event) {
        plotService.handleIslandMembershipChange(event.getIsland());
    }

    @EventHandler
    public void onIslandKick(IslandKickEvent event) {
        plotService.handleIslandMembershipChange(event.getIsland());
    }

    @EventHandler
    public void onIslandTransfer(IslandTransferEvent event) {
        plotService.handleIslandMembershipChange(event.getIsland());
    }

}
