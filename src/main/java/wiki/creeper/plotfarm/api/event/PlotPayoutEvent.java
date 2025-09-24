package wiki.creeper.plotfarm.api.event;

import org.bukkit.event.HandlerList;

import wiki.creeper.plotfarm.api.PlotSnapshot;

public final class PlotPayoutEvent extends PlotEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final int amount;
    private final double remainder;
    private final long periodStart;

    public PlotPayoutEvent(PlotSnapshot plot, int amount, double remainder, long periodStart) {
        super(plot);
        this.amount = amount;
        this.remainder = remainder;
        this.periodStart = periodStart;
    }

    public int getAmount() {
        return amount;
    }

    public double getRemainder() {
        return remainder;
    }

    public long getPeriodStart() {
        return periodStart;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
