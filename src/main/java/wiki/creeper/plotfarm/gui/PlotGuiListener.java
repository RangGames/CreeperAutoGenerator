package wiki.creeper.plotfarm.gui;

import java.util.Optional;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import wiki.creeper.plotfarm.crop.CropType;
import wiki.creeper.plotfarm.util.PlotKeys;

public final class PlotGuiListener implements Listener {

    private final PlotGuiManager guiManager;

    public PlotGuiListener(PlotGuiManager guiManager) {
        this.guiManager = guiManager;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (guiManager.isCreationInventory(event.getInventory())) {
            event.setCancelled(true);
            ItemStack current = event.getCurrentItem();
            if (current == null || !current.hasItemMeta()) {
                return;
            }
            ItemMeta meta = current.getItemMeta();
            PersistentDataContainer container = meta.getPersistentDataContainer();
            String action = container.get(PlotKeys.GUI_ACTION, PersistentDataType.STRING);
            if (!"create".equalsIgnoreCase(action)) {
                return;
            }
            String cropRaw = container.get(PlotKeys.GUI_PAYLOAD, PersistentDataType.STRING);
            Optional<CropType> cropType = CropType.fromString(cropRaw);
            if (cropType.isEmpty()) {
                return;
            }
            player.closeInventory();
            guiManager.handleCropSelection(player, cropType.get());
            return;
        }

        if (guiManager.isInfoInventory(event.getInventory())) {
            event.setCancelled(true);
            ItemStack current = event.getCurrentItem();
            if (current == null || !current.hasItemMeta()) {
                return;
            }
            ItemMeta meta = current.getItemMeta();
            PersistentDataContainer container = meta.getPersistentDataContainer();
            String action = container.get(PlotKeys.GUI_ACTION, PersistentDataType.STRING);
            if (action == null) {
                return;
            }
            if (!(event.getInventory().getHolder() instanceof PlotInfoHolder holder)) {
                return;
            }
            guiManager.handleInfoAction(player, holder.getPlotId(), action);
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (guiManager.isCreationInventory(event.getInventory()) || guiManager.isInfoInventory(event.getInventory())) {
            guiManager.clearSession(event.getPlayer().getUniqueId());
        }
    }
}
