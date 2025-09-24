package wiki.creeper.plotfarm.api.event;

import org.bukkit.event.HandlerList;

import wiki.creeper.plotfarm.api.PlotSnapshot;

public final class PlotRemoveEvent extends PlotEvent {

    private static final HandlerList HANDLERS = new HandlerList();
    private final boolean dropCore;

    public PlotRemoveEvent(PlotSnapshot plot, boolean dropCore) {
        super(plot);
        this.dropCore = dropCore;
    }

    public boolean isDropCore() {
        return dropCore;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
