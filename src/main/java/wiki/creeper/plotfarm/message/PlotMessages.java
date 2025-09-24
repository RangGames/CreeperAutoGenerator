package wiki.creeper.plotfarm.message;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;

import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class PlotMessages {

    private final Map<String, String> defaults = new HashMap<>();
    private final Map<String, String> cache = new HashMap<>();

    public PlotMessages(JavaPlugin plugin) {
        populateDefaults();
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        FileConfiguration configuration = YamlConfiguration.loadConfiguration(file);
        for (Map.Entry<String, String> entry : defaults.entrySet()) {
            if (!configuration.contains(entry.getKey())) {
                configuration.set(entry.getKey(), entry.getValue());
            }
        }
        try {
            configuration.save(file);
        } catch (IOException exception) {
            plugin.getLogger().log(Level.WARNING, "Failed to save messages.yml", exception);
        }
        for (String key : configuration.getKeys(false)) {
            String value = configuration.getString(key, defaults.getOrDefault(key, key));
            cache.put(normalize(key), ChatColor.translateAlternateColorCodes('&', value));
        }
    }

    public String get(String key) {
        return cache.getOrDefault(normalize(key), ChatColor.RED + "Missing message: " + key);
    }

    public String format(String key, Object... replacements) {
        String message = get(key);
        for (int i = 0; i < replacements.length; i += 2) {
            String placeholder = String.valueOf(replacements[i]);
            String value = String.valueOf(replacements[i + 1]);
            message = message.replace('%' + placeholder + '%', value);
        }
        return message;
    }

    private void populateDefaults() {
        defaults.put("created", "&aPlot created! Crop: &e%crop%");
        defaults.put("rescan_ok", "&aRescan complete: &e%per_hour%/h");
        defaults.put("rescan_cd", "&cRescan available in %seconds%s");
        defaults.put("no_slot", "&cNo available plot slots. Upgrade your island!");
        defaults.put("no_island", "&cYou are not part of an island.");
        defaults.put("payout", "&a[Plot] %crop% x%amount% delivered (interval %interval%m)");
        defaults.put("paused", "&ePlot paused due to missing environment.");
        defaults.put("no_permission", "&cYou do not have permission for that plot.");
        defaults.put("invalid_crop", "&cUnsupported crop type.");
        defaults.put("plot_not_found", "&cPlot not found.");
        defaults.put("plot_removed", "&ePlot removed.");
        defaults.put("plot_exists", "&cThis plot core is already registered.");
        defaults.put("no_plots", "&eNo plots registered.");
        defaults.put("chest_blocked", "&cThe block above must be clear to place the plot chest.");
        defaults.put("unknown_command", "&cUnknown subcommand.");
        defaults.put("insufficient_funds", "&cYou need %amount% coins to perform this upgrade.");
        defaults.put("upgrade_max", "&cPlot is already at maximum %type% tier.");
        defaults.put("upgrade_success", "&aUpgraded %type% to %value%.");
        defaults.put("create_gui_title", "Select Crop");
        defaults.put("create_gui_no_slot", "&cYou cannot create more plots.");
        defaults.put("create_given", "&aPlot core added to your inventory.");
        defaults.put("spacing_violation", "&cAnother plot is too close (minimum %spacing% blocks).");
        defaults.put("invalid_world", "&cWorld is not loaded; try again later.");
        defaults.put("plot_limit", "&cIsland plot limit reached (%current%/%limit%).");
        defaults.put("upgrade_type_radius", "radius");
        defaults.put("upgrade_type_efficiency", "efficiency");
        defaults.put("plot_info_header", "&6Plot %plotId%");
        defaults.put("plot_info_body", "&eCrop: &f%crop% &7| &eSize: &f%size% &7| &eEfficiency: &f%efficiency% &7| &eCapacity/h: &f%capacity%");
        defaults.put("plot_info_schedule", "&eInterval: &f%interval%m &7| &eNext payout in: &f%time%s");
        defaults.put("plot_list_header", "&6Plots &7(&f%current%&7/&f%limit%&7)");
        defaults.put("info_gui_title", "Plot Manager");
        defaults.put("info_stats_title", "Plot Statistics");
        defaults.put("info_stats_crop", "Crop: %crop%");
        defaults.put("info_stats_radius", "Size: %size% blocks");
        defaults.put("info_stats_efficiency", "Efficiency: %efficiency%");
        defaults.put("info_stats_capacity", "Capacity/h: %capacity%");
        defaults.put("info_stats_location", "Location: %x%, %y%, %z% (%world%)");
        defaults.put("info_stats_farm_location", "Farm: %world% @ %x%, %y%, %z%");
        defaults.put("info_next_payout_title", "Next Payout");
        defaults.put("info_next_payout_time", "In %seconds%s");
        defaults.put("info_next_payout_interval", "Interval: %interval%m");
        defaults.put("info_button_rescan", "Rescan Plot");
        defaults.put("info_button_rescan_lore", "Refresh capacity based on the current environment.");
        defaults.put("info_button_enter", "Enter Plot Farm");
        defaults.put("info_button_enter_lore", "Teleport to the farming instance linked to this plot.");
        defaults.put("enter_success", "&aTeleporting to your plot farm...");
        defaults.put("return_success", "&aReturned from the plot farm.");
        defaults.put("return_unavailable", "&cThere is no return point saved for you.");
        defaults.put("outside_plot_area", "&cYou cannot modify blocks outside your plot region.");
        defaults.put("farm_height_limit", "&cYou cannot place blocks above Y=%height% inside the farm.");
        defaults.put("info_button_upgrade_radius", "Upgrade Radius");
        defaults.put("info_button_upgrade_radius_lore", "Increase scanning radius if a tier is available.");
        defaults.put("info_button_upgrade_efficiency", "Upgrade Efficiency");
        defaults.put("info_button_upgrade_efficiency_lore", "Boost payout efficiency for this plot.");
        defaults.put("info_button_remove", "Remove Plot");
        defaults.put("info_button_remove_lore", "Remove this plot and drop its core.");
        defaults.put("info_section_overview", "&6Overview");
        defaults.put("info_section_actions", "&6Actions");
        defaults.put("info_farm_location_title", "&aFarm Location");
        defaults.put("info_farm_location_world", "&7World: &f%world%");
        defaults.put("info_farm_location_coords", "&7Coords: &fX %x% &7Y %y% &7Z %z%");
        defaults.put("info_farm_location_unknown", "&7Location not initialized.");
    }

    private String normalize(String key) {
        return key.toLowerCase(Locale.ROOT);
    }
}
