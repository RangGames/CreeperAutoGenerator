package wiki.creeper.plotfarm.util;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import wiki.creeper.plotfarm.crop.CropType;

public final class PlotItemFactory {
    private PlotItemFactory() {
    }

    public static ItemStack createPlotCore(UUID plotId, UUID islandId, CropType cropType, int radius, int tier, double efficiencyMultiplier) {
        ItemStack itemStack = new ItemStack(Material.PURPLE_SHULKER_BOX);
        ItemMeta meta = itemStack.getItemMeta();
        meta.setDisplayName(ChatColor.GOLD + "Plot Core" + ChatColor.GRAY + " (" + cropType.name() + ")");
        List<String> lore = new ArrayList<>();
        if (islandId != null) {
            lore.add(ChatColor.YELLOW + "Island ID: " + ChatColor.WHITE + islandId);
        } else {
            lore.add(ChatColor.YELLOW + "Island ID: " + ChatColor.WHITE + "Unassigned");
        }
        lore.add(ChatColor.YELLOW + "Crop: " + ChatColor.WHITE + cropType.name());
        lore.add(ChatColor.YELLOW + "Radius: " + ChatColor.WHITE + radius);
        lore.add(ChatColor.YELLOW + "Efficiency: " + ChatColor.WHITE + String.format(java.util.Locale.ENGLISH, "%.2fx", efficiencyMultiplier));
        meta.setLore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        meta.getPersistentDataContainer().set(PlotKeys.PLOT_ID, PersistentDataType.BYTE_ARRAY, UuidUtil.toBytes(plotId));
        if (islandId != null) {
            meta.getPersistentDataContainer().set(PlotKeys.ISLAND_ID, PersistentDataType.BYTE_ARRAY, UuidUtil.toBytes(islandId));
        }
        meta.getPersistentDataContainer().set(PlotKeys.CROP_TYPE, PersistentDataType.STRING, cropType.name());
        meta.getPersistentDataContainer().set(PlotKeys.RADIUS, PersistentDataType.INTEGER, radius);
        meta.getPersistentDataContainer().set(PlotKeys.TIER, PersistentDataType.INTEGER, tier);
        meta.getPersistentDataContainer().set(PlotKeys.GENERATOR_FLAG, PersistentDataType.BYTE, (byte) 1);
        meta.getPersistentDataContainer().set(PlotKeys.EFFICIENCY_MULTIPLIER, PersistentDataType.DOUBLE, efficiencyMultiplier);
        itemStack.setItemMeta(meta);
        return itemStack;
    }
}
