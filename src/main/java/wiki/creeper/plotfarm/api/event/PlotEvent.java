package wiki.creeper.plotfarm.api.event;

import org.bukkit.Bukkit;
import org.bukkit.event.Event;

import wiki.creeper.plotfarm.api.PlotSnapshot;

public abstract class PlotEvent extends Event {

    private final PlotSnapshot plot;

    protected PlotEvent(PlotSnapshot plot) {
        super(!Bukkit.isPrimaryThread());
        this.plot = plot;
    }

    public PlotSnapshot getPlot() {
        return plot;
    }
}
