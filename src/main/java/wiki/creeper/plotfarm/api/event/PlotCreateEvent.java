package wiki.creeper.plotfarm.api.event;

import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.event.HandlerList;

import wiki.creeper.plotfarm.api.PlotSnapshot;

public final class PlotCreateEvent extends PlotEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID actor;
    private final Location coreLocation;

    public PlotCreateEvent(PlotSnapshot plot, UUID actor, Location coreLocation) {
        super(plot);
        this.actor = actor;
        this.coreLocation = coreLocation.clone();
    }

    public UUID getActor() {
        return actor;
    }

    public Location getCoreLocation() {
        return coreLocation.clone();
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
