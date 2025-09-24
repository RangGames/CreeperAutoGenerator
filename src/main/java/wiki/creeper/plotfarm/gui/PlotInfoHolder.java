package wiki.creeper.plotfarm.gui;

import java.util.UUID;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class PlotInfoHolder implements InventoryHolder {

    private final UUID plotId;

    public PlotInfoHolder(UUID plotId) {
        this.plotId = plotId;
    }

    public UUID getPlotId() {
        return plotId;
    }

    @Override
    public Inventory getInventory() {
        return null;
    }
}
