package wiki.creeper.plotfarm.util;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.java.JavaPlugin;

public final class PlotKeys {
    public static NamespacedKey PLOT_ID;
    public static NamespacedKey ISLAND_ID;
    public static NamespacedKey CROP_TYPE;
    public static NamespacedKey TIER;
    public static NamespacedKey RADIUS;
    public static NamespacedKey GENERATOR_FLAG;
    public static NamespacedKey GUI_ACTION;
    public static NamespacedKey GUI_PAYLOAD;
    public static NamespacedKey EFFICIENCY_MULTIPLIER;

    private PlotKeys() {
    }

    public static void init(JavaPlugin plugin) {
        PLOT_ID = new NamespacedKey(plugin, "plot-id");
        ISLAND_ID = new NamespacedKey(plugin, "island-id");
        CROP_TYPE = new NamespacedKey(plugin, "crop-type");
        TIER = new NamespacedKey(plugin, "tier");
        RADIUS = new NamespacedKey(plugin, "radius");
        GENERATOR_FLAG = new NamespacedKey(plugin, "generator");
        GUI_ACTION = new NamespacedKey(plugin, "gui-action");
        GUI_PAYLOAD = new NamespacedKey(plugin, "gui-payload");
        EFFICIENCY_MULTIPLIER = new NamespacedKey(plugin, "efficiency-multiplier");
    }
}
