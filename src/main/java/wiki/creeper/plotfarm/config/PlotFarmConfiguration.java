package wiki.creeper.plotfarm.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import wiki.creeper.plotfarm.crop.CropType;

public final class PlotFarmConfiguration {

    private final ServerSettings serverSettings;
    private final PlotSettings plotSettings;
    private final List<RadiusTier> radiusTiers;
    private final List<EfficiencyTier> efficiencyTiers;
    private final double defaultCapPerHour;
    private final Map<CropType, Double> capOverrides;
    private final Map<CropType, CropConfiguration> crops;
    private final FarmWorldSettings farmWorldSettings;

    private PlotFarmConfiguration(
            ServerSettings serverSettings,
            PlotSettings plotSettings,
            List<RadiusTier> radiusTiers,
            List<EfficiencyTier> efficiencyTiers,
            double defaultCapPerHour,
            Map<CropType, Double> capOverrides,
            Map<CropType, CropConfiguration> crops,
            FarmWorldSettings farmWorldSettings
    ) {
        this.serverSettings = serverSettings;
        this.plotSettings = plotSettings;
        this.radiusTiers = List.copyOf(radiusTiers);
        this.efficiencyTiers = List.copyOf(efficiencyTiers);
        this.defaultCapPerHour = defaultCapPerHour;
        this.capOverrides = Map.copyOf(capOverrides);
        this.crops = Map.copyOf(crops);
        this.farmWorldSettings = farmWorldSettings;
    }

    public ServerSettings server() {
        return serverSettings;
    }

    public PlotSettings plots() {
        return plotSettings;
    }

    public List<RadiusTier> radiusTiers() {
        return radiusTiers;
    }

    public List<EfficiencyTier> efficiencyTiers() {
        return efficiencyTiers;
    }

    public int radiusForTier(int tier) {
        for (RadiusTier radiusTier : radiusTiers) {
            if (radiusTier.tier() == tier) {
                return radiusTier.radius();
            }
        }
        return radiusTiers.isEmpty() ? 6 : radiusTiers.get(0).radius();
    }

    public double efficiencyMultiplierForTier(int tier) {
        for (EfficiencyTier efficiencyTier : efficiencyTiers) {
            if (efficiencyTier.tier() == tier) {
                return efficiencyTier.multiplier();
            }
        }
        return 1.0D;
    }

    public double baseEfficiencyMultiplier() {
        return efficiencyTiers.stream()
                .mapToDouble(EfficiencyTier::multiplier)
                .min()
                .orElse(1.0D);
    }

    public double capPerHour(CropType cropType) {
        return capOverrides.getOrDefault(cropType, defaultCapPerHour);
    }

    public Map<CropType, CropConfiguration> crops() {
        return crops;
    }

    public CropConfiguration cropOrThrow(CropType crop) {
        CropConfiguration configuration = crops.get(crop);
        if (configuration == null) {
            throw new IllegalStateException("Missing crop configuration for " + crop.name());
        }
        return configuration;
    }

    public FarmWorldSettings farmWorld() {
        return farmWorldSettings;
    }

    public static PlotFarmConfiguration fromConfig(FileConfiguration configuration) {
        ServerSettings serverSettings = parseServerSettings(configuration.getConfigurationSection("server"));
        PlotSettings plotSettings = parsePlotSettings(configuration.getConfigurationSection("plots"));
        List<RadiusTier> radiusTiers = parseRadiusTiers(configuration.getMapList("radius_tiers"));
        List<EfficiencyTier> efficiencyTiers = parseEfficiencyTiers(configuration.getMapList("efficiency_tiers"));
        FarmWorldSettings farmWorldSettings = parseFarmWorld(configuration.getConfigurationSection("farm_world"));

        ConfigurationSection capsSection = configuration.getConfigurationSection("caps_per_hour");
        double defaultCap = capsSection != null ? capsSection.getDouble("default", 50_000D) : 50_000D;
        Map<CropType, Double> capOverrides = new EnumMap<>(CropType.class);
        if (capsSection != null) {
            for (String key : capsSection.getKeys(false)) {
                if ("default".equalsIgnoreCase(key)) {
                    continue;
                }
                CropType.fromString(key).ifPresent(crop -> capOverrides.put(crop, capsSection.getDouble(key)));
            }
        }

        Map<CropType, CropConfiguration> crops = parseCropConfigurations(
                configuration.getConfigurationSection("crops"),
                defaultCap,
                capOverrides
        );

        return new PlotFarmConfiguration(
                serverSettings,
                plotSettings,
                radiusTiers,
                efficiencyTiers,
                defaultCap,
                capOverrides,
                crops,
                farmWorldSettings
        );
    }

    private static ServerSettings parseServerSettings(ConfigurationSection section) {
        if (section == null) {
            return new ServerSettings("server-1");
        }
        return new ServerSettings(section.getString("id", "server-1"));
    }

    private static PlotSettings parsePlotSettings(ConfigurationSection section) {
        if (section == null) {
            return new PlotSettings(5, 24, 30, 8, 0.92D, 2, Collections.emptyMap());
        }
        Map<String, Integer> perIslandLimit = new HashMap<>();
        ConfigurationSection limitSection = section.getConfigurationSection("per_island_limit_by_rank");
        if (limitSection != null) {
            for (String key : limitSection.getKeys(false)) {
                perIslandLimit.put(key.toLowerCase(Locale.ROOT), limitSection.getInt(key));
            }
        }
        return new PlotSettings(
                section.getInt("base_interval_minutes", 5),
                section.getInt("offline_cap_hours", 24),
                section.getInt("rescan_cooldown_minutes", 30),
                section.getInt("min_spacing_blocks", 8),
                section.getDouble("alpha", 0.92D),
                section.getInt("auto_rescan_per_tick", 2),
                perIslandLimit
        );
    }

    private static FarmWorldSettings parseFarmWorld(ConfigurationSection section) {
        if (section == null) {
            return new FarmWorldSettings(
                    "plotfarm_world",
                    64,
                    128,
                    4,
                    true,
                    "GRASS_BLOCK",
                    "WHITE_CONCRETE",
                    "WHITE_CONCRETE",
                    10,
                    FarmLayoutMode.LEGACY,
                    "schematics/plotfarm.schem",
                    0,
                    -1,
                    0,
                    64
            );
        }
        String worldName = section.getString("name", "plotfarm_world");
        int platformY = section.getInt("platform_y", 64);
        int spacing = Math.max(32, section.getInt("spacing", 128));
        int padding = Math.max(2, section.getInt("padding", 4));
        boolean useFence = section.getBoolean("use_fence", true);
        String floorMaterial = section.getString("floor_material", "GRASS_BLOCK");
        String wallMaterial = section.getString("wall_material", "WHITE_CONCRETE");
        String ceilingMaterial = section.getString("ceiling_material", wallMaterial);
        int interiorHeight = Math.max(3, section.getInt("interior_height", 10));
        FarmLayoutMode layoutMode = FarmLayoutMode.fromString(section.getString("layout_mode", "legacy"));
        String schematicFile = section.getString("schematic_file", "schematics/plotfarm.schem");
        ConfigurationSection offsetSection = section.getConfigurationSection("schematic_offset");
        int offsetX = 0;
        int offsetY = -1;
        int offsetZ = 0;
        if (offsetSection != null) {
            offsetX = offsetSection.getInt("x", offsetX);
            offsetY = offsetSection.getInt("y", offsetY);
            offsetZ = offsetSection.getInt("z", offsetZ);
        }
        int gridWidth = Math.max(8, section.getInt("grid_width", 64));
        return new FarmWorldSettings(
                worldName,
                platformY,
                spacing,
                padding,
                useFence,
                floorMaterial,
                wallMaterial,
                ceilingMaterial,
                interiorHeight,
                layoutMode,
                schematicFile,
                offsetX,
                offsetY,
                offsetZ,
                gridWidth
        );
    }

    private static List<RadiusTier> parseRadiusTiers(List<Map<?, ?>> rawList) {
        if (rawList == null) {
            return List.of();
        }
        List<RadiusTier> list = new ArrayList<>();
        for (Map<?, ?> map : rawList) {
            int tier = readInt(map, "tier", list.size() + 1);
            int radius = readInt(map, "radius", 6 + list.size() * 2);
            long cost = readLong(map, "cost", 5_000L * (long) (list.size() + 1));
            list.add(new RadiusTier(tier, radius, cost));
        }
        return list;
    }

    private static List<EfficiencyTier> parseEfficiencyTiers(List<Map<?, ?>> rawList) {
        if (rawList == null) {
            return List.of();
        }
        List<EfficiencyTier> list = new ArrayList<>();
        for (Map<?, ?> map : rawList) {
            int tier = readInt(map, "tier", list.size());
            double multiplier = readDouble(map, "mult", 1.0D + list.size() * 0.1D);
            long cost = readLong(map, "cost", 10_000L * (long) (list.size() + 1));
            list.add(new EfficiencyTier(tier, multiplier, cost));
        }
        return list;
    }

    private static Map<CropType, CropConfiguration> parseCropConfigurations(
            ConfigurationSection section,
            double defaultCap,
            Map<CropType, Double> capOverrides
    ) {
        Map<CropType, CropConfiguration> map = new EnumMap<>(CropType.class);
        if (section == null) {
            return map;
        }
        for (String key : section.getKeys(false)) {
            Optional<CropType> typeOptional = CropType.fromString(key);
            if (typeOptional.isEmpty()) {
                continue;
            }
            CropType type = typeOptional.get();
            ConfigurationSection cropSection = section.getConfigurationSection(key);
            if (cropSection == null) {
                continue;
            }
            double basePerHour = cropSection.getDouble("base_per_tile_per_hour", 0D);
            CropRules rules = CropRules.fromSection(cropSection.getConfigurationSection("rules"));
            CropMultipliers multipliers = CropMultipliers.fromSection(cropSection.getConfigurationSection("mult"));
            double cap = capOverrides.getOrDefault(type, defaultCap);
            map.put(type, new CropConfiguration(type, basePerHour, cap, rules, multipliers));
        }
        return map;
    }

    private static int readInt(Map<?, ?> map, String key, int def) {
        Object obj = map.get(key);
        if (obj instanceof Number number) {
            return number.intValue();
        }
        if (obj instanceof String str) {
            try {
                return Integer.parseInt(str);
            } catch (NumberFormatException ignored) {
            }
        }
        return def;
    }

    private static long readLong(Map<?, ?> map, String key, long def) {
        Object obj = map.get(key);
        if (obj instanceof Number number) {
            return number.longValue();
        }
        if (obj instanceof String str) {
            try {
                return Long.parseLong(str.replace("_", ""));
            } catch (NumberFormatException ignored) {
            }
        }
        return def;
    }

    private static double readDouble(Map<?, ?> map, String key, double def) {
        Object obj = map.get(key);
        if (obj instanceof Number number) {
            return number.doubleValue();
        }
        if (obj instanceof String str) {
            try {
                return Double.parseDouble(str);
            } catch (NumberFormatException ignored) {
            }
        }
        return def;
    }

    public record ServerSettings(String id) {
    }

    public record PlotSettings(
            int baseIntervalMinutes,
            int offlineCapHours,
            int rescanCooldownMinutes,
            int minSpacingBlocks,
            double alpha,
            int autoRescanPerTick,
            Map<String, Integer> perIslandLimit
    ) {
        public int limitForRank(String rankKey, int defaultValue) {
            if (perIslandLimit == null || perIslandLimit.isEmpty()) {
                return defaultValue;
            }
            if (rankKey == null) {
                return perIslandLimit.getOrDefault("default", defaultValue);
            }
            return perIslandLimit.getOrDefault(rankKey.toLowerCase(Locale.ROOT),
                    perIslandLimit.getOrDefault("default", defaultValue));
        }
    }

    public record RadiusTier(int tier, int radius, long cost) {
    }

    public record EfficiencyTier(int tier, double multiplier, long cost) {
    }

    public record CropConfiguration(
            CropType cropType,
            double basePerTilePerHour,
            double capPerHour,
            CropRules rules,
            CropMultipliers multipliers
    ) {
    }

    public enum FarmLayoutMode {
        LEGACY,
        SCHEMATIC;

        public static FarmLayoutMode fromString(String value) {
            if (value == null) {
                return LEGACY;
            }
            try {
                return FarmLayoutMode.valueOf(value.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return LEGACY;
            }
        }

        public boolean useSchematic() {
            return this == SCHEMATIC;
        }
    }

    public record FarmWorldSettings(
            String worldName,
            int platformY,
            int spacing,
            int padding,
            boolean useFence,
            String floorMaterial,
            String wallMaterial,
            String ceilingMaterial,
            int interiorHeight,
            FarmLayoutMode layoutMode,
            String schematicFile,
            int schematicOffsetX,
            int schematicOffsetY,
            int schematicOffsetZ,
            int gridWidth
    ) {
        public boolean useSchematic() {
            return layoutMode.useSchematic();
        }
    }

    public static final class CropRules {
        private final boolean requireFarmland;
        private final boolean requireSoulSand;
        private final boolean requireSand;
        private final boolean requireWaterAdjacent;
        private final Integer requireWaterWithin;
        private final Integer minLight;
        private final Integer minAirAbove;
        private final boolean noSolidNeighbors;

        private CropRules(
                boolean requireFarmland,
                boolean requireSoulSand,
                boolean requireSand,
                boolean requireWaterAdjacent,
                Integer requireWaterWithin,
                Integer minLight,
                Integer minAirAbove,
                boolean noSolidNeighbors
        ) {
            this.requireFarmland = requireFarmland;
            this.requireSoulSand = requireSoulSand;
            this.requireSand = requireSand;
            this.requireWaterAdjacent = requireWaterAdjacent;
            this.requireWaterWithin = requireWaterWithin;
            this.minLight = minLight;
            this.minAirAbove = minAirAbove;
            this.noSolidNeighbors = noSolidNeighbors;
        }

        public static CropRules fromSection(ConfigurationSection section) {
            if (section == null) {
                return new CropRules(false, false, false, false, null, null, null, false);
            }
            return new CropRules(
                    section.getBoolean("require_farmland", false),
                    section.getBoolean("require_soul_sand", false),
                    section.getBoolean("require_sand", false),
                    section.getBoolean("require_water_adjacent", false),
                    section.contains("require_water_within") ? section.getInt("require_water_within") : null,
                    section.contains("min_light") ? section.getInt("min_light") : null,
                    section.contains("min_air_above") ? section.getInt("min_air_above") : null,
                    section.getBoolean("no_solid_neighbors", false)
            );
        }

        public boolean requireFarmland() {
            return requireFarmland;
        }

        public boolean requireSoulSand() {
            return requireSoulSand;
        }

        public boolean requireSand() {
            return requireSand;
        }

        public boolean requireWaterAdjacent() {
            return requireWaterAdjacent;
        }

        public Optional<Integer> requireWaterWithin() {
            return Optional.ofNullable(requireWaterWithin);
        }

        public Optional<Integer> minLight() {
            return Optional.ofNullable(minLight);
        }

        public Optional<Integer> minAirAbove() {
            return Optional.ofNullable(minAirAbove);
        }

        public boolean noSolidNeighbors() {
            return noSolidNeighbors;
        }
    }

    public static final class CropMultipliers {
        private final double hydrationMissing;
        private final double lightSevenEight;
        private final double lightBelowSeven;
        private final Map<String, Double> biomeBonus;
        private final double extraHeightBonus;
        private final int extraHeightMax;

        private CropMultipliers(
                double hydrationMissing,
                double lightSevenEight,
                double lightBelowSeven,
                Map<String, Double> biomeBonus,
                double extraHeightBonus,
                int extraHeightMax
        ) {
            this.hydrationMissing = hydrationMissing;
            this.lightSevenEight = lightSevenEight;
            this.lightBelowSeven = lightBelowSeven;
            this.biomeBonus = Map.copyOf(biomeBonus);
            this.extraHeightBonus = extraHeightBonus;
            this.extraHeightMax = extraHeightMax;
        }

        public static CropMultipliers fromSection(ConfigurationSection section) {
            if (section == null) {
                return new CropMultipliers(1.0D, 1.0D, 1.0D, Map.of(), 0.0D, 0);
            }
            Map<String, Double> biomeMultipliers = new HashMap<>();
            ConfigurationSection biomeSection = section.getConfigurationSection("biome_bonus");
            if (biomeSection != null) {
                for (String key : biomeSection.getKeys(false)) {
                    biomeMultipliers.put(key.toUpperCase(Locale.ROOT), biomeSection.getDouble(key));
                }
            }
            return new CropMultipliers(
                    section.getDouble("hydration_no", 1.0D),
                    section.getDouble("light_7_8", 1.0D),
                    section.getDouble("light_below_7", 1.0D),
                    biomeMultipliers,
                    section.getDouble("extra_height_air_bonus", 0.0D),
                    section.getInt("extra_height_max", 0)
            );
        }

        public double hydrationMissing() {
            return hydrationMissing;
        }

        public double lightSevenEight() {
            return lightSevenEight;
        }

        public double lightBelowSeven() {
            return lightBelowSeven;
        }

        public Map<String, Double> biomeBonus() {
            return biomeBonus;
        }

        public double extraHeightBonus() {
            return extraHeightBonus;
        }

        public int extraHeightMax() {
            return extraHeightMax;
        }
    }
}
