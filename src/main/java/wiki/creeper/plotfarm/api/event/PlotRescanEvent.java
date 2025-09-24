package wiki.creeper.plotfarm.api.event;

import java.util.UUID;

import org.bukkit.event.HandlerList;

import wiki.creeper.plotfarm.api.PlotSnapshot;
import wiki.creeper.plotfarm.scan.ScanResult;

public final class PlotRescanEvent extends PlotEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID actor;
    private final ScanResult scanResult;

    public PlotRescanEvent(PlotSnapshot plot, UUID actor, ScanResult scanResult) {
        super(plot);
        this.actor = actor;
        this.scanResult = scanResult;
    }

    public UUID getActor() {
        return actor;
    }

    public ScanResult getScanResult() {
        return scanResult;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
