package wiki.creeper.plotfarm.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.WorldCreator;
import net.kyori.adventure.util.TriState;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;

import wiki.creeper.plotfarm.config.PlotFarmConfiguration;
import wiki.creeper.plotfarm.model.PlotRecord;
import wiki.creeper.plotfarm.storage.dao.PlotDao;

public final class PlotWorldManager {

    private static final int BLOCKS_PER_TICK = 512;

    private final Plugin plugin;
    private final PlotDao plotDao;
    private final Logger logger;
    private final PlotFarmConfiguration.FarmWorldSettings settings;
    private final Material floorMaterial;
    private final Material wallMaterial;
    private final int interiorHeight;
    private World world;
    private final Map<UUID, WorldBorder> playerBorders = new ConcurrentHashMap<>();
    private final Set<UUID> preparingPlots = ConcurrentHashMap.newKeySet();
    private final Set<UUID> cleaningPlots = ConcurrentHashMap.newKeySet();

    public PlotWorldManager(Plugin plugin, PlotDao plotDao, PlotFarmConfiguration.FarmWorldSettings settings, Logger logger) {
        this.plugin = plugin;
        this.plotDao = plotDao;
        this.settings = settings;
        this.logger = logger;
        Material floorParsed = Material.matchMaterial(settings.floorMaterial().toUpperCase(Locale.ROOT));
        Material wallParsed = Material.matchMaterial(settings.wallMaterial().toUpperCase(Locale.ROOT));
        this.floorMaterial = floorParsed != null ? floorParsed : Material.GRASS_BLOCK;
        this.wallMaterial = wallParsed != null ? wallParsed : Material.WHITE_CONCRETE;
        this.interiorHeight = Math.max(3, settings.interiorHeight());
    }

    public void initialize() {
        String worldName = settings.worldName();
        World existing = Bukkit.getWorld(worldName);
        if (existing == null) {
            WorldCreator creator = new WorldCreator(worldName);
            creator.environment(World.Environment.NORMAL);
            creator.generator(new VoidChunkGenerator());
            creator.generateStructures(false);
            creator.keepSpawnLoaded(TriState.FALSE);
            world = creator.createWorld();
            if (world != null) {
                world.setGameRuleValue("doDaylightCycle", "false");
                world.setGameRuleValue("doWeatherCycle", "false");
                world.setAutoSave(true);
                world.setTime(6000L);
            } else {
                logger.warning("Failed to create farm world: " + worldName);
            }
        } else {
            world = existing;
        }
    }

    public FarmLocation ensureLocation(PlotRecord plot) {
        if (plot.farmWorld() != null && plot.farmX() != null && plot.farmY() != null && plot.farmZ() != null) {
            return new FarmLocation(plot.farmWorld(), plot.farmX(), plot.farmY(), plot.farmZ());
        }
        FarmLocation location = computeLocation(plot.plotId(), plot.radius());
        plotDao.updateFarmLocation(plot.plotId(), location.worldName(), location.x(), location.y(), location.z());
        return location;
    }

    public FarmLocation computeLocation(UUID plotId, int radius) {
        ensureWorldLoaded();
        long hash = plotId.getMostSignificantBits() ^ plotId.getLeastSignificantBits();
        int spacing = Math.max(settings.spacing(), (radius + settings.padding()) * 2 + 16);
        int rawX = (int) (hash & 0xFFFF) - 32768;
        int rawZ = (int) ((hash >>> 16) & 0xFFFF) - 32768;
        int x = rawX * spacing;
        int z = rawZ * spacing;
        return new FarmLocation(settings.worldName(), x, settings.platformY(), z);
    }

    public void prepareArea(PlotRecord plot) {
        if (!preparingPlots.add(plot.plotId())) {
            return;
        }
        FarmLocation location = ensureLocation(plot);
        World farmWorld = ensureWorldLoaded();
        farmWorld.getChunkAt(location.x() >> 4, location.z() >> 4).load(true);
        int half = buildRadius(plot);
        int minX = location.x() - half;
        int maxX = location.x() + half;
        int minZ = location.z() - half;
        int maxZ = location.z() + half;
        int baseY = location.y();
        int floorY = baseY - 1;
        int roofY = baseY + interiorHeight;

        // Ensure immediate spawn platform to avoid falling while the task runs.
        Block centerFloor = farmWorld.getBlockAt(location.x(), floorY, location.z());
        if (centerFloor.getType().isAir()) {
            centerFloor.setType(floorMaterial, false);
        }
        farmWorld.getBlockAt(location.x(), baseY, location.z()).setType(Material.AIR, false);
        farmWorld.getBlockAt(location.x(), baseY + 1, location.z()).setType(Material.AIR, false);

        new AreaPreparationTask(plot.plotId(), farmWorld, minX, maxX, minZ, maxZ, floorY, baseY, roofY, location.x(), minZ).runTaskTimer(plugin, 0L, 1L);
    }

    public void cleanupArea(PlotRecord plot) {
        if (plot.farmWorld() == null || plot.farmX() == null || plot.farmY() == null || plot.farmZ() == null) {
            return;
        }
        if (!cleaningPlots.add(plot.plotId())) {
            return;
        }
        World farmWorld = ensureWorldLoaded();
        int half = buildRadius(plot);
        int minX = plot.farmX() - half;
        int maxX = plot.farmX() + half;
        int minZ = plot.farmZ() - half;
        int maxZ = plot.farmZ() + half;
        int floorY = plot.farmY() - 1;
        int baseY = plot.farmY();
        int roofY = baseY + interiorHeight;

        new AreaCleanupTask(plot.plotId(), farmWorld, minX, maxX, minZ, maxZ, floorY, baseY, roofY).runTaskTimer(plugin, 0L, 1L);
    }

    public Location getFarmLocation(PlotRecord plot) {
        FarmLocation location = ensureLocation(plot);
        World farmWorld = ensureWorldLoaded();
        return new Location(farmWorld, location.x() + 0.5, location.y() + 1.0, location.z() + 0.5);
    }

    public void teleportToFarm(Player player, PlotRecord plot) {
        prepareArea(plot);
        Location destination = getFarmLocation(plot);
        destination.getChunk().load(true);
        player.teleport(destination);
        player.setFallDistance(0F);
        applyWorldBorder(player, plot);
    }

    public int buildRadius(PlotRecord plot) {
        return plot.radius() + settings.padding();
    }

    public List<Player> playersWithinPlot(PlotRecord plot) {
        if (plot.farmWorld() == null || plot.farmX() == null || plot.farmY() == null || plot.farmZ() == null) {
            return Collections.emptyList();
        }
        World farmWorld = ensureWorldLoaded();
        if (!farmWorld.getName().equalsIgnoreCase(plot.farmWorld())) {
            return Collections.emptyList();
        }
        int half = buildRadius(plot);
        int minY = plot.farmY();
        int maxY = plot.farmY() + interiorHeight;
        List<Player> players = new ArrayList<>();
        for (Player player : farmWorld.getPlayers()) {
            Location location = player.getLocation();
            if (Math.abs(location.getBlockX() - plot.farmX()) <= half
                    && Math.abs(location.getBlockZ() - plot.farmZ()) <= half
                    && location.getBlockY() >= minY && location.getBlockY() <= maxY) {
                players.add(player);
            }
        }
        return players;
    }

    public void clearWorldBorder(Player player) {
        UUID playerId = player.getUniqueId();
        WorldBorder border = playerBorders.remove(playerId);
        if (border != null) {
            World currentWorld = player.getWorld();
            WorldBorder worldBorder = currentWorld.getWorldBorder();
            player.setWorldBorder(worldBorder);
        }
    }

    private World ensureWorldLoaded() {
        if (world == null) {
            initialize();
        }
        if (world == null) {
            throw new IllegalStateException("Farm world not available");
        }
        return world;
    }

    private void applyWorldBorder(Player player, PlotRecord plot) {
        World farmWorld = ensureWorldLoaded();
        WorldBorder border = playerBorders.compute(player.getUniqueId(), (uuid, existing) -> existing != null ? existing : Bukkit.createWorldBorder());
        border.setCenter(new Location(farmWorld, plot.farmX() + 0.5D, plot.farmY(), plot.farmZ() + 0.5D));
        int half = buildRadius(plot);
        double size = Math.max(1.0D, half * 2.0D + 1.0D);
        border.setSize(size);
        border.setWarningDistance(1);
        border.setWarningTime(0);
        border.setDamageBuffer(size);
        border.setDamageAmount(0.0D);
        player.setWorldBorder(border);
    }

    public World farmWorld() {
        return ensureWorldLoaded();
    }

    public record FarmLocation(String worldName, int x, int y, int z) {
    }

    private final class AreaPreparationTask extends BukkitRunnable {

        private final UUID plotId;
        private final World farmWorld;
        private final int minX;
        private final int maxX;
        private final int minZ;
        private final int maxZ;
        private final int floorY;
        private final int baseY;
        private final int roofY;
        private final int doorwayX;
        private final int doorwayZ;

        private int stage = 0;
        private int currentX;
        private int currentZ;
        private int currentY;

        private AreaPreparationTask(UUID plotId, World farmWorld, int minX, int maxX, int minZ, int maxZ,
                                    int floorY, int baseY, int roofY, int doorwayX, int doorwayZ) {
            this.plotId = plotId;
            this.farmWorld = farmWorld;
            this.minX = minX;
            this.maxX = maxX;
            this.minZ = minZ;
            this.maxZ = maxZ;
            this.floorY = floorY;
            this.baseY = baseY;
            this.roofY = roofY;
            this.doorwayX = doorwayX;
            this.doorwayZ = doorwayZ;
            this.currentX = minX;
            this.currentZ = minZ;
            this.currentY = baseY;
        }

        @Override
        public void run() {
            int processed = 0;
            while (processed < BLOCKS_PER_TICK) {
                switch (stage) {
                    case 0 -> {
                        if (currentX > maxX) {
                            stage = 1;
                            currentX = minX;
                            currentZ = minZ;
                            continue;
                        }
                        Block floor = farmWorld.getBlockAt(currentX, floorY, currentZ);
                        if (floor.getType().isAir()) {
                            floor.setType(floorMaterial, false);
                        }
                        processed++;
                        currentZ++;
                        if (currentZ > maxZ) {
                            currentZ = minZ;
                            currentX++;
                        }
                    }
                    case 1 -> {
                        if (currentY >= roofY) {
                            stage = 2;
                            currentY = baseY;
                            currentZ = minZ;
                            continue;
                        }
                        if (currentX > maxX) {
                            currentX = minX;
                            currentY++;
                            continue;
                        }
                        Block north = farmWorld.getBlockAt(currentX, currentY, minZ);
                        if (north.getType().isAir()) {
                            north.setType(wallMaterial, false);
                        }
                        Block south = farmWorld.getBlockAt(currentX, currentY, maxZ);
                        if (south.getType().isAir()) {
                            south.setType(wallMaterial, false);
                        }
                        processed++;
                        currentX++;
                    }
                    case 2 -> {
                        if (currentY >= roofY) {
                            stage = 3;
                            currentY = baseY;
                            currentZ = minZ;
                            continue;
                        }
                        if (currentZ > maxZ) {
                            currentZ = minZ;
                            currentY++;
                            continue;
                        }
                        Block west = farmWorld.getBlockAt(minX, currentY, currentZ);
                        if (west.getType().isAir()) {
                            west.setType(wallMaterial, false);
                        }
                        Block east = farmWorld.getBlockAt(maxX, currentY, currentZ);
                        if (east.getType().isAir()) {
                            east.setType(wallMaterial, false);
                        }
                        processed++;
                        currentZ++;
                    }
                    case 3 -> {
                        for (int y = baseY; y < Math.min(roofY, baseY + 2); y++) {
                            farmWorld.getBlockAt(doorwayX, y, doorwayZ).setType(Material.AIR, false);
                        }
                        stage = 4;
                    }
                    default -> {
                        preparingPlots.remove(plotId);
                        cancel();
                        return;
                    }
                }
            }
        }
    }

    private final class AreaCleanupTask extends BukkitRunnable {

        private final UUID plotId;
        private final World farmWorld;
        private final int minX;
        private final int maxX;
        private final int minZ;
        private final int maxZ;
        private final int floorY;
        private final int baseY;
        private final int roofY;

        private int currentX;
        private int currentZ;
        private int currentY;
        private boolean clearingFloor = true;

        private AreaCleanupTask(UUID plotId, World farmWorld, int minX, int maxX, int minZ, int maxZ,
                                int floorY, int baseY, int roofY) {
            this.plotId = plotId;
            this.farmWorld = farmWorld;
            this.minX = minX;
            this.maxX = maxX;
            this.minZ = minZ;
            this.maxZ = maxZ;
            this.floorY = floorY;
            this.baseY = baseY;
            this.roofY = roofY;
            this.currentX = minX;
            this.currentZ = minZ;
            this.currentY = baseY;
        }

        @Override
        public void run() {
            int processed = 0;
            while (processed < BLOCKS_PER_TICK) {
                if (clearingFloor) {
                    if (currentX > maxX) {
                        clearingFloor = false;
                        currentX = minX;
                        currentZ = minZ;
                        currentY = baseY;
                        continue;
                    }
                    Block floor = farmWorld.getBlockAt(currentX, floorY, currentZ);
                    floor.setType(Material.AIR, false);
                    processed++;
                    currentZ++;
                    if (currentZ > maxZ) {
                        currentZ = minZ;
                        currentX++;
                    }
                } else {
                    if (currentY > roofY) {
                        cleaningPlots.remove(plotId);
                        cancel();
                        return;
                    }
                    Block block = farmWorld.getBlockAt(currentX, currentY, currentZ);
                    block.setType(Material.AIR, false);
                    processed++;
                    currentZ++;
                    if (currentZ > maxZ) {
                        currentZ = minZ;
                        currentX++;
                        if (currentX > maxX) {
                            currentX = minX;
                            currentY++;
                        }
                    }
                }
            }
        }
    }

    private static final class VoidChunkGenerator extends ChunkGenerator {
        @Override
        public ChunkData generateChunkData(World world, java.util.Random random, int chunkX, int chunkZ, BiomeGrid biome) {
            return createChunkData(world);
        }
    }
}
