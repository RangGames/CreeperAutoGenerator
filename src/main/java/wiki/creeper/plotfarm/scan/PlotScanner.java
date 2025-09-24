package wiki.creeper.plotfarm.scan;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;

import org.bukkit.block.BlockFace;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.block.data.Waterlogged;

import wiki.creeper.plotfarm.config.PlotFarmConfiguration;
import wiki.creeper.plotfarm.config.PlotFarmConfiguration.CropConfiguration;
import wiki.creeper.plotfarm.config.PlotFarmConfiguration.CropMultipliers;
import wiki.creeper.plotfarm.config.PlotFarmConfiguration.CropRules;
import wiki.creeper.plotfarm.crop.CropType;

public final class PlotScanner {

    private static final EnumSet<Material> WATER_MATERIALS = EnumSet.of(
            Material.WATER,
            Material.KELP,
            Material.KELP_PLANT,
            Material.SEAGRASS,
            Material.TALL_SEAGRASS,
            Material.BUBBLE_COLUMN
    );

    private final PlotFarmConfiguration configuration;

    public PlotScanner(PlotFarmConfiguration configuration) {
        this.configuration = configuration;
    }

    public ScanResult scan(Location center, int radius, CropType cropType, double efficiencyMultiplier) {
        CropConfiguration cropConfiguration = configuration.cropOrThrow(cropType);
        double alpha = configuration.plots().alpha();
        World world = center.getWorld();
        if (world == null) {
            throw new IllegalStateException("World not loaded for center location");
        }
        int baseX = center.getBlockX();
        // Platform floor sits one block below the teleport Y-level.
        int baseY = center.getBlockY() - 1;
        int baseZ = center.getBlockZ();

        int tiles = 0;
        double weightSum = 0.0D;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                Block baseBlock = world.getBlockAt(baseX + dx, baseY, baseZ + dz);
                double weight = evaluateTile(baseBlock, cropType, cropConfiguration);
                if (weight <= 0.0D) {
                    continue;
                }
                tiles++;
                weightSum += weight;
            }
        }

        double effectiveTiles = Math.pow(weightSum, alpha);
        double capacityPerHour = effectiveTiles * cropConfiguration.basePerTilePerHour() * efficiencyMultiplier;
        capacityPerHour = Math.min(capacityPerHour, configuration.capPerHour(cropType));

        return new ScanResult(tiles, weightSum, effectiveTiles, capacityPerHour);
    }

    private double evaluateTile(Block baseBlock, CropType cropType, CropConfiguration configuration) {
        CropRules rules = configuration.rules();
        CropMultipliers multipliers = configuration.multipliers();
        double weight = 1.0D;

        switch (cropType) {
            case WHEAT, POTATO, CARROT, BEETROOT -> {
                if (!isFarmlandTile(baseBlock, configuration)) {
                    return 0.0D;
                }
                if (rules.requireWaterWithin().isPresent()) {
                    int distance = rules.requireWaterWithin().orElse(4);
                    if (!hasWaterWithin(baseBlock, distance)) {
                        weight *= multipliers.hydrationMissing();
                    }
                }
                weight *= evaluateLightMultiplier(baseBlock, rules, multipliers);
            }
            case NETHER_WART -> {
                if (baseBlock.getType() != Material.SOUL_SAND) {
                    return 0.0D;
                }
                if (!isAirAbove(baseBlock, rules.minAirAbove().orElse(1))) {
                    return 0.0D;
                }
            }
            case SUGAR_CANE -> {
                if (!isValidSugarCaneBase(baseBlock)) {
                    return 0.0D;
                }
                if (!hasWaterAdjacent(baseBlock)) {
                    return 0.0D;
                }
                int airAbove = countContinuousAir(baseBlock.getRelative(BlockFace.UP), 3);
                int capped = Math.min(airAbove, multipliers.extraHeightMax());
                if (capped > 0) {
                    weight *= 1.0D + multipliers.extraHeightBonus() * capped;
                }
            }
            case CACTUS -> {
                if (baseBlock.getType() != Material.SAND && baseBlock.getType() != Material.RED_SAND) {
                    return 0.0D;
                }
                if (!isAirAbove(baseBlock, rules.minAirAbove().orElse(2))) {
                    return 0.0D;
                }
                if (rules.noSolidNeighbors() && hasSolidNeighbor(baseBlock)) {
                    return 0.0D;
                }
            }
            case MELON, PUMPKIN -> {
                if (!isFarmlandTile(baseBlock, configuration)) {
                    return 0.0D;
                }
                int available = countAvailableFruitSpots(baseBlock);
                if (available == 0) {
                    return 0.0D;
                }
                weight *= (available / 4.0D);
            }
            case COCOA -> {
                if (!isValidCocoaFace(baseBlock)) {
                    return 0.0D;
                }
                weight *= countCocoaFaces(baseBlock) / 4.0D;
            }
            case BAMBOO -> {
                if (!isValidBambooBase(baseBlock)) {
                    return 0.0D;
                }
                int airAbove = countContinuousAir(baseBlock.getRelative(BlockFace.UP), 5);
                weight *= 1.0D + 0.05D * Math.min(airAbove, 3);
            }
            default -> {
                return 0.0D;
            }
        }

        weight *= applyBiomeBonus(baseBlock, multipliers.biomeBonus());
        return Math.max(0.0D, weight);
    }

    private boolean isFarmlandTile(Block baseBlock, CropConfiguration configuration) {
        if (baseBlock.getType() != Material.FARMLAND) {
            return false;
        }
        if (!isAirAbove(baseBlock, configuration.rules().minAirAbove().orElse(1))) {
            return false;
        }
        return true;
    }

    private double evaluateLightMultiplier(Block baseBlock, CropRules rules, CropMultipliers multipliers) {
        if (rules.minLight().isEmpty()) {
            return 1.0D;
        }
        Block head = baseBlock.getRelative(BlockFace.UP);
        int light = head.getLightLevel();
        if (light >= rules.minLight().orElse(9)) {
            return 1.0D;
        }
        if (light >= 7) {
            return multipliers.lightSevenEight();
        }
        return multipliers.lightBelowSeven();
    }

    private boolean hasWaterWithin(Block baseBlock, int distance) {
        if (distance <= 0) {
            return false;
        }
        for (int dx = -distance; dx <= distance; dx++) {
            for (int dz = -distance; dz <= distance; dz++) {
                Block relative = baseBlock.getRelative(dx, 0, dz);
                if (isWater(relative)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hasWaterAdjacent(Block baseBlock) {
        for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
            if (isWater(baseBlock.getRelative(face))) {
                return true;
            }
        }
        return false;
    }

    private boolean isWater(Block block) {
        Material type = block.getType();
        if (type == Material.WATER) {
            return true;
        }
        if (type == Material.BUBBLE_COLUMN) {
            return true;
        }
        if (block.getBlockData() instanceof Waterlogged waterlogged) {
            return waterlogged.isWaterlogged();
        }
        return WATER_MATERIALS.contains(type);
    }

    private boolean isAirAbove(Block baseBlock, int required) {
        for (int i = 1; i <= required; i++) {
            if (!baseBlock.getRelative(BlockFace.UP, i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private int countContinuousAir(Block start, int max) {
        int count = 0;
        for (int i = 0; i < max; i++) {
            Block block = start.getRelative(BlockFace.UP, i);
            if (block.isEmpty()) {
                count++;
            } else {
                break;
            }
        }
        return count;
    }

    private boolean isValidSugarCaneBase(Block baseBlock) {
        Material type = baseBlock.getType();
        return switch (type) {
            case GRASS_BLOCK, DIRT, COARSE_DIRT, PODZOL, SAND, RED_SAND, FARMLAND, MUD, MUDDY_MANGROVE_ROOTS, MYCELIUM -> true;
            default -> false;
        };
    }

    private boolean hasSolidNeighbor(Block baseBlock) {
        for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
            if (baseBlock.getRelative(face).getType().isSolid()) {
                return true;
            }
        }
        return false;
    }

    private int countAvailableFruitSpots(Block farmland) {
        int available = 0;
        for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
            Block candidate = farmland.getRelative(face);
            if (candidate.isEmpty() || candidate.getType() == Material.AIR) {
                available++;
            }
        }
        return available;
    }

    private boolean isValidCocoaFace(Block block) {
        Material type = block.getType();
        return type == Material.JUNGLE_LOG || type == Material.STRIPPED_JUNGLE_LOG;
    }

    private double countCocoaFaces(Block log) {
        double faces = 0;
        for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
            Block side = log.getRelative(face);
            if (side.getType() == Material.AIR) {
                faces += 1;
            }
        }
        return faces;
    }

    private boolean isValidBambooBase(Block block) {
        Material type = block.getType();
        return switch (type) {
            case GRASS_BLOCK, DIRT, COARSE_DIRT, PODZOL, MUD, SOUL_SAND, MOSS_BLOCK -> true;
            default -> false;
        };
    }

    private double applyBiomeBonus(Block block, Map<String, Double> biomeBonus) {
        if (biomeBonus.isEmpty()) {
            return 1.0D;
        }
        Biome biome = block.getBiome();
        Double bonus = biomeBonus.get(biome.name().toUpperCase(Locale.ROOT));
        if (bonus == null) {
            return 1.0D;
        }
        return bonus;
    }
}
