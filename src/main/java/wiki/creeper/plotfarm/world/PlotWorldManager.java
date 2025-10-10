package wiki.creeper.plotfarm.world;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;

import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.bukkit.WorldEditPlugin;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormat;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardReader;
import com.sk89q.worldedit.function.operation.Operation;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.session.ClipboardHolder;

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
    private final Material ceilingMaterial;
    private final int interiorHeight;
    private final boolean schematicRequested;
    private final WorldEditPlugin worldEditPlugin;
    private final String schematicFile;
    private final int schematicOffsetX;
    private final int schematicOffsetY;
    private final int schematicOffsetZ;
    private final int gridWidth;
    private World world;
    private final Map<UUID, WorldBorder> playerBorders = new ConcurrentHashMap<>();
    private final Set<UUID> preparingPlots = ConcurrentHashMap.newKeySet();
    private final Set<UUID> cleaningPlots = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> locationReservations = new ConcurrentHashMap<>();
    private final Set<Long> reservedLocationKeys = ConcurrentHashMap.newKeySet();
    private volatile Clipboard clipboard;
    private volatile boolean clipboardLoadAttempted;

    public PlotWorldManager(Plugin plugin, PlotDao plotDao, PlotFarmConfiguration.FarmWorldSettings settings, Logger logger) {
        this.plugin = plugin;
        this.plotDao = plotDao;
        this.settings = settings;
        this.logger = logger;
        Material floorParsed = Material.matchMaterial(settings.floorMaterial().toUpperCase(Locale.ROOT));
        Material wallParsed = Material.matchMaterial(settings.wallMaterial().toUpperCase(Locale.ROOT));
        Material ceilingParsed = Material.matchMaterial(settings.ceilingMaterial().toUpperCase(Locale.ROOT));
        this.floorMaterial = floorParsed != null ? floorParsed : Material.GRASS_BLOCK;
        this.wallMaterial = wallParsed != null ? wallParsed : Material.WHITE_CONCRETE;
        this.ceilingMaterial = ceilingParsed != null ? ceilingParsed : this.wallMaterial;
        this.interiorHeight = Math.max(3, settings.interiorHeight());
        this.schematicRequested = settings.useSchematic();
        Plugin maybeWorldEdit = plugin.getServer().getPluginManager().getPlugin("WorldEdit");
        this.worldEditPlugin = maybeWorldEdit instanceof WorldEditPlugin we ? we : null;
        if (schematicRequested && worldEditPlugin == null) {
            logger.warning("WorldEdit 플러그인을 찾을 수 없어 schematic 배치를 사용할 수 없습니다. 기본 블록 빌더로 대체합니다.");
        }
        this.schematicFile = settings.schematicFile();
        this.schematicOffsetX = settings.schematicOffsetX();
        this.schematicOffsetY = settings.schematicOffsetY();
        this.schematicOffsetZ = settings.schematicOffsetZ();
        this.gridWidth = Math.max(8, settings.gridWidth());
    }

    public void initialize() {
        String worldName = settings.worldName();
        World existing = Bukkit.getWorld(worldName);
        if (existing == null) {
            WorldCreator creator = new WorldCreator(worldName);
            creator.environment(World.Environment.NORMAL);
            creator.generator(new VoidChunkGenerator());
            creator.generateStructures(false);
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
        if (schematicModeActive()) {
            plugin.getDataFolder().mkdirs();
            loadClipboardTemplate();
        }
    }

    public FarmLocation ensureLocation(PlotRecord plot) {
        if (plot.farmWorld() != null && plot.farmX() != null && plot.farmY() != null && plot.farmZ() != null) {
            return new FarmLocation(plot.farmWorld(), plot.farmX(), plot.farmY(), plot.farmZ());
        }
        FarmLocation location = computeLocation(plot.plotId(), plot.radius());
        try {
            plotDao.updateFarmLocation(plot.plotId(), location.worldName(), location.x(), location.y(), location.z());
        } finally {
            releaseReservation(plot.plotId());
        }
        return location;
    }

    public FarmLocation computeLocation(UUID plotId, int radius) {
        ensureWorldLoaded();
        int spacing = Math.max(settings.spacing(), (radius + settings.padding()) * 2 + 16);
        long cells = Math.max(1L, (long) gridWidth * (long) gridWidth);
        long hash = plotId.getMostSignificantBits() ^ plotId.getLeastSignificantBits();
        int baseIndex = (int) Math.floorMod(hash, cells);
        long step = Math.max(1L, Math.abs(hash | 1L));
        List<PlotRecord> existingPlots = plotDao.findAll();
        for (int attempt = 0; attempt < cells; attempt++) {
            int index = (int) ((baseIndex + attempt * step) % cells);
            int xIndex = index % gridWidth;
            int zIndex = index / gridWidth;
            int centerOffset = gridWidth / 2;
            int x = (xIndex - centerOffset) * spacing;
            int z = (zIndex - centerOffset) * spacing;
            if (tryReserveFarmLocation(plotId, x, z, existingPlots)) {
                return new FarmLocation(settings.worldName(), x, settings.platformY(), z);
            }
        }
        throw new IllegalStateException("No free farm location available in grid");
    }

    private boolean tryReserveFarmLocation(UUID plotId, int x, int z, List<PlotRecord> existingPlots) {
        long key = encodeLocationKey(x, z);
        if (reservedLocationKeys.contains(key)) {
            return false;
        }
        if (isFarmLocationOccupiedInDatabase(x, z, plotId, existingPlots)) {
            return false;
        }
        if (reservedLocationKeys.add(key)) {
            locationReservations.put(plotId, key);
            return true;
        }
        return false;
    }

    private boolean isFarmLocationOccupied(int x, int z) {
        long key = encodeLocationKey(x, z);
        if (reservedLocationKeys.contains(key)) {
            return true;
        }
        return isFarmLocationOccupiedInDatabase(x, z, null, plotDao.findAll());
    }

    private boolean isFarmLocationOccupiedInDatabase(int x, int z, UUID excludePlotId, List<PlotRecord> plots) {
        for (PlotRecord plot : plots) {
            if (plot.plotId() != null && plot.plotId().equals(excludePlotId)) {
                continue;
            }
            if (plot.farmWorld() == null || !settings.worldName().equalsIgnoreCase(plot.farmWorld())) {
                continue;
            }
            if (plot.farmX() != null && plot.farmZ() != null && plot.farmX() == x && plot.farmZ() == z) {
                return true;
            }
        }
        return false;
    }

    private long encodeLocationKey(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }

    public void releaseReservation(UUID plotId) {
        Long key = locationReservations.remove(plotId);
        if (key != null) {
            reservedLocationKeys.remove(key);
        }
    }

    public void prepareArea(PlotRecord plot) {
        if (!preparingPlots.add(plot.plotId())) {
            return;
        }
        try {
            FarmLocation location = ensureLocation(plot);
            World farmWorld = ensureWorldLoaded();
            int half = buildRadius(plot);
            int minX = location.x() - half;
            int maxX = location.x() + half;
            int minZ = location.z() - half;
            int maxZ = location.z() + half;
            int baseY = location.y();
            int floorY = baseY - 1;
            int roofY = baseY + interiorHeight;

            loadChunks(farmWorld, minX, maxX, minZ, maxZ);

            if (schematicModeActive()) {
                loadClipboardTemplate();
                if (clipboard != null) {
                    try {
                        placeSchematicArea(plot, location, farmWorld);
                        preparingPlots.remove(plot.plotId());
                        return;
                    } catch (RuntimeException exception) {
                        clipboard = null;
                        logger.log(Level.WARNING, "스키매틱 배치에 실패하여 기본 블록 빌더를 사용합니다.", exception);
                    }
                }
            }

            // Ensure immediate spawn platform to avoid falling while the task runs.
            Block centerFloor = farmWorld.getBlockAt(location.x(), floorY, location.z());
            if (centerFloor.getType().isAir()) {
                centerFloor.setType(floorMaterial, false);
            }
            farmWorld.getBlockAt(location.x(), baseY, location.z()).setType(Material.AIR, false);
            farmWorld.getBlockAt(location.x(), baseY + 1, location.z()).setType(Material.AIR, false);

            new AreaPreparationTask(plot.plotId(), farmWorld, minX, maxX, minZ, maxZ, floorY, baseY, roofY, location.x(), minZ)
                    .runTaskTimer(plugin, 0L, 1L);
        } catch (Exception exception) {
            preparingPlots.remove(plot.plotId());
            logger.log(Level.WARNING, "Failed to prepare farm area for plot " + plot.plotId(), exception);
        }
    }

    public void resumeActivePlots(Collection<PlotRecord> plots) {
        if (plots == null || plots.isEmpty()) {
            return;
        }
        int delay = 0;
        for (PlotRecord plot : plots) {
            final int scheduledDelay = delay;
            new BukkitRunnable() {
                @Override
                public void run() {
                    prepareArea(plot);
                }
            }.runTaskLater(plugin, scheduledDelay);
            delay = Math.min(delay + 10, 200);
        }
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

    private boolean schematicModeActive() {
        return schematicRequested && worldEditPlugin != null;
    }

    private void loadClipboardTemplate() {
        if (clipboardLoadAttempted) {
            return;
        }
        clipboardLoadAttempted = true;
        if (!schematicModeActive()) {
            return;
        }
        File file = new File(plugin.getDataFolder(), schematicFile);
        if (!file.exists()) {
            logger.warning("농장 스키매틱 파일을 찾을 수 없습니다: " + file.getPath() + ". 기본 블록 빌더를 사용합니다.");
            return;
        }
        ClipboardFormat format = ClipboardFormats.findByFile(file);
        if (format == null) {
            logger.warning("지원되지 않는 스키매틱 형식입니다: " + file.getPath() + ". 기본 블록 빌더를 사용합니다.");
            return;
        }
        try (FileInputStream inputStream = new FileInputStream(file);
             ClipboardReader reader = format.getReader(inputStream)) {
            clipboard = reader.read();
        } catch (IOException exception) {
            logger.log(Level.WARNING, "스키매틱을 읽는 동안 오류가 발생했습니다. 기본 블록 빌더를 사용합니다.", exception);
        }
    }

    private void loadChunks(World world, int minX, int maxX, int minZ, int maxZ) {
        int minChunkX = minX >> 4;
        int maxChunkX = maxX >> 4;
        int minChunkZ = minZ >> 4;
        int maxChunkZ = maxZ >> 4;
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                world.getChunkAt(chunkX, chunkZ).load(true);
            }
        }
    }

    private void placeSchematicArea(PlotRecord plot, FarmLocation location, World farmWorld) {
        Clipboard localClipboard = clipboard;
        if (localClipboard == null) {
            return;
        }
        BlockVector3 target = BlockVector3.at(
                location.x() + schematicOffsetX,
                location.y() + schematicOffsetY,
                location.z() + schematicOffsetZ
        );
        try (EditSession editSession = WorldEdit.getInstance()
                .newEditSessionBuilder()
                .world(BukkitAdapter.adapt(farmWorld))
                .build()) {
            ClipboardHolder holder = new ClipboardHolder(localClipboard);
            Operation operation = holder.createPaste(editSession)
                    .to(target)
                    .ignoreAirBlocks(false)
                    .build();
            Operations.complete(operation);
        } catch (WorldEditException exception) {
            throw new IllegalStateException("Failed to paste farm schematic for plot " + plot.plotId(), exception);
        }
        Block floor = farmWorld.getBlockAt(location.x(), location.y() - 1, location.z());
        if (floor.getType().isAir()) {
            floor.setType(floorMaterial, false);
        }
        farmWorld.getBlockAt(location.x(), location.y(), location.z()).setType(Material.AIR, false);
        farmWorld.getBlockAt(location.x(), location.y() + 1, location.z()).setType(Material.AIR, false);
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
            try {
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
                            currentX = minX;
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
                        if (currentX > maxX) {
                            stage = 4;
                            currentX = minX;
                            currentZ = minZ;
                            continue;
                        }
                        Block roof = farmWorld.getBlockAt(currentX, roofY, currentZ);
                        if (roof.getType().isAir()) {
                            roof.setType(ceilingMaterial, false);
                        }
                        processed++;
                        currentZ++;
                        if (currentZ > maxZ) {
                            currentZ = minZ;
                            currentX++;
                        }
                    }
                    case 4 -> {
                        for (int y = baseY; y < Math.min(roofY, baseY + 2); y++) {
                            farmWorld.getBlockAt(doorwayX, y, doorwayZ).setType(Material.AIR, false);
                        }
                        stage = 5;
                    }
                    default -> {
                        preparingPlots.remove(plotId);
                        cancel();
                        return;
                    }
                }
            }
            } catch (Exception exception) {
                preparingPlots.remove(plotId);
                logger.log(Level.WARNING, "Failed while preparing farm area for plot " + plotId, exception);
                cancel();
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
