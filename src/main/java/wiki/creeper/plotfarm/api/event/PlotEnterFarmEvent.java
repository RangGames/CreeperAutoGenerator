package wiki.creeper.plotfarm.api.event;

import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.event.HandlerList;

import wiki.creeper.plotfarm.api.PlotSnapshot;

public final class PlotEnterFarmEvent extends PlotEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID playerId;
    private final Location from;
    private final Location to;

    public PlotEnterFarmEvent(PlotSnapshot plot, UUID playerId, Location from, Location to) {
        super(plot);
        this.playerId = playerId;
        this.from = from == null ? null : from.clone();
        this.to = to == null ? null : to.clone();
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public Location getFrom() {
        return from == null ? null : from.clone();
    }

    public Location getTo() {
        return to == null ? null : to.clone();
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
