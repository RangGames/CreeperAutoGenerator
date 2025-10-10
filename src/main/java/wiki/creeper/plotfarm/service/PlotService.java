package wiki.creeper.plotfarm.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import com.bgsoftware.superiorskyblock.api.island.Island;

import wiki.creeper.plotfarm.api.PlotFarmAPI;
import wiki.creeper.plotfarm.api.PlotManager;
import wiki.creeper.plotfarm.api.PlotSnapshot;
import wiki.creeper.plotfarm.config.PlotFarmConfiguration;
import wiki.creeper.plotfarm.config.PlotFarmConfiguration.CropConfiguration;
import wiki.creeper.plotfarm.config.PlotFarmConfiguration.EfficiencyTier;
import wiki.creeper.plotfarm.config.PlotFarmConfiguration.PlotSettings;
import wiki.creeper.plotfarm.config.PlotFarmConfiguration.RadiusTier;
import wiki.creeper.plotfarm.crop.CropType;
import wiki.creeper.plotfarm.message.PlotMessages;
import wiki.creeper.plotfarm.model.IslandProfileRecord;
import wiki.creeper.plotfarm.model.PlotRecord;
import wiki.creeper.plotfarm.model.ScanSnapshotRecord;
import wiki.creeper.plotfarm.scan.PlotScanner;
import wiki.creeper.plotfarm.scan.ScanResult;
import wiki.creeper.plotfarm.scheduler.SchedulerClock;
import wiki.creeper.plotfarm.storage.RedisLockManager;
import wiki.creeper.plotfarm.storage.RedisLockManager.RedisLockToken;
import wiki.creeper.plotfarm.storage.dao.IslandProfileDao;
import wiki.creeper.plotfarm.storage.dao.PayoutDao;
import wiki.creeper.plotfarm.storage.dao.PlotDao;
import wiki.creeper.plotfarm.storage.cache.RedisPlotCache;
import wiki.creeper.plotfarm.storage.dao.ScanSnapshotDao;
import wiki.creeper.plotfarm.ssb.SuperiorSkyblockBridge;
import wiki.creeper.plotfarm.util.EconomyBridge;
import wiki.creeper.plotfarm.util.PlotItemFactory;
import wiki.creeper.plotfarm.util.PlotKeys;
import wiki.creeper.plotfarm.util.UuidUtil;
import wiki.creeper.plotfarm.world.PlotWorldManager;

public final class PlotService implements PlotManager {

    private final PlotFarmConfiguration configuration;
    private final PlotDao plotDao;
    private final IslandProfileDao islandProfileDao;
    private final ScanSnapshotDao scanSnapshotDao;
    private final PayoutDao payoutDao;
    private final RedisLockManager lockManager;
    private final PlotScanner plotScanner;
    private final SchedulerClock clock;
    private final Logger logger;
    private final PlotMessages messages;
    private final EconomyBridge economy;
    private final RedisPlotCache plotCache;
    private final PlotWorldManager worldManager;

    private final Map<UUID, PlotRecord> activeFarmPlots = new ConcurrentHashMap<>();
    private final Map<UUID, Set<UUID>> plotsByIsland = new ConcurrentHashMap<>();
    private final AtomicBoolean activeCacheLoaded = new AtomicBoolean(false);
    private final AtomicBoolean areaResumeScheduled = new AtomicBoolean(false);

    private final Map<UUID, Long> rescanCooldowns = new HashMap<>();
    private final Queue<UUID> automaticRescanQueue = new ConcurrentLinkedQueue<>();
    private final Set<UUID> automaticRescanSet = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Location> farmReturnPoints = new ConcurrentHashMap<>();

    public PlotService(
            PlotFarmConfiguration configuration,
            PlotDao plotDao,
            IslandProfileDao islandProfileDao,
            ScanSnapshotDao scanSnapshotDao,
            PayoutDao payoutDao,
            RedisLockManager lockManager,
            PlotScanner plotScanner,
            PlotWorldManager worldManager,
            SchedulerClock clock,
            Logger logger,
            PlotMessages messages,
            EconomyBridge economy,
            RedisPlotCache plotCache
    ) {
        this.configuration = configuration;
        this.plotDao = plotDao;
        this.islandProfileDao = islandProfileDao;
        this.scanSnapshotDao = scanSnapshotDao;
        this.payoutDao = payoutDao;
        this.lockManager = lockManager;
        this.plotScanner = plotScanner;
        this.worldManager = worldManager;
        this.clock = clock;
        this.logger = logger;
        this.messages = messages;
        this.economy = economy;
        this.plotCache = plotCache;
        loadActivePlots();
    }

    public void loadActivePlots() {
        List<PlotRecord> toResume = Collections.emptyList();
        if (activeCacheLoaded.get()) {
            if (areaResumeScheduled.compareAndSet(false, true)) {
                toResume = new ArrayList<>(activeFarmPlots.values());
            }
        } else {
            synchronized (activeFarmPlots) {
                if (!activeCacheLoaded.get()) {
                    activeFarmPlots.clear();
                    plotsByIsland.clear();
                    List<PlotRecord> all = plotDao.findAll();
                    for (PlotRecord record : all) {
                        if (record.active()) {
                            cachePlot(record);
                        }
                    }
                    activeCacheLoaded.set(true);
                    if (areaResumeScheduled.compareAndSet(false, true)) {
                        toResume = new ArrayList<>(activeFarmPlots.values());
                    }
                } else if (areaResumeScheduled.compareAndSet(false, true)) {
                    toResume = new ArrayList<>(activeFarmPlots.values());
                }
            }
        }
        if (!toResume.isEmpty()) {
            worldManager.resumeActivePlots(toResume);
        }
    }

    public PlotRecord createPlot(UUID plotId, Island island, UUID ownerUuid, CropType cropType, Location center, int radius, double efficiencyMultiplier, int tier) {
        if (plotDao.findById(plotId).isPresent()) {
            throw new PlotCreationException(messages.get("plot_exists"));
        }
        if (island == null) {
            throw new PlotCreationException(messages.get("invalid_world"));
        }
        ensureIslandProfile(island);
        int limit = resolveIslandSlotLimit(island);
        int active = plotDao.countActiveByIsland(island.getUniqueId());
        if (active >= limit) {
            throw new PlotCreationException(messages.format("plot_limit", "current", String.valueOf(active), "limit", String.valueOf(limit)));
        }
        World world = center.getWorld();
        if (world == null) {
            throw new PlotCreationException(messages.get("invalid_world"));
        }
        validateSpacing(island.getUniqueId(), center, radius, plotId);
        CropConfiguration cropConfiguration = configuration.cropOrThrow(cropType);
        PlotWorldManager.FarmLocation farmLocation = worldManager.computeLocation(plotId, radius);
        Location farmCenter = new Location(worldManager.farmWorld(), farmLocation.x(), farmLocation.y(), farmLocation.z());
        ScanResult scan = plotScanner.scan(farmCenter, radius, cropType, efficiencyMultiplier);
        PlotSettings settings = configuration.plots();
        long nextAt = clock.currentTimeMillis() + settings.baseIntervalMinutes() * 60_000L;
        PlotRecord record = PlotRecord.builder()
                .plotId(plotId)
                .islandId(island.getUniqueId())
                .ownerUuid(ownerUuid)
                .cropType(cropType)
                .tier(tier)
                .radius(radius)
                .efficiencyMultiplier(efficiencyMultiplier)
                .capacityPerHour(Math.min(scan.capacityPerHour(), cropConfiguration.capPerHour()))
                .tilesWeight(scan.tilesWeight())
                .alphaUsed(settings.alpha())
                .world(world.getName())
                .coordinates(center.getBlockX(), center.getBlockY(), center.getBlockZ())
                .farmLocation(farmLocation.worldName(), farmLocation.x(), farmLocation.y(), farmLocation.z())
                .homeServer(configuration.server().id())
                .intervalMinutes(settings.baseIntervalMinutes())
                .remainder(0.0D)
                .nextAt(nextAt)
                .active(true)
                .createdAt(Instant.ofEpochMilli(clock.currentTimeMillis()))
                .build();
        try {
            plotDao.save(record);
            worldManager.releaseReservation(plotId);
            recordSnapshot(record, scan, ownerUuid);
            plotCache.put(record);
            cachePlot(record);
            worldManager.prepareArea(record);
            return record;
        } catch (PlotCreationException exception) {
            rollbackPlotCreation(record);
            throw exception;
        } catch (Exception exception) {
            rollbackPlotCreation(record);
            logger.log(Level.WARNING, "Failed to finalize plot creation for " + plotId, exception);
            String message = exception.getMessage() != null ? exception.getMessage() : messages.get("invalid_world");
            throw new PlotCreationException(message);
        }
    }

    public void removePlot(PlotRecord plot, boolean dropCore) {
        PlotSnapshot snapshot = snapshotOf(plot);
        rescanCooldowns.remove(plot.plotId());
        automaticRescanSet.remove(plot.plotId());
        for (org.bukkit.entity.Player player : worldManager.playersWithinPlot(plot)) {
            returnFromFarm(player, false);
            player.sendMessage(messages.get("plot_removed"));
        }
        plotDao.setActive(plot.plotId(), false);
        plotDao.delete(plot.plotId());
        plotCache.invalidate(plot.plotId());
        removeCachedPlot(plot);
        worldManager.cleanupArea(plot);
        World world = Bukkit.getWorld(plot.world());
        if (world == null) {
            PlotFarmAPI.firePlotRemove(snapshot, dropCore);
            return;
        }
        Block coreBlock = world.getBlockAt(plot.x(), plot.y(), plot.z());
        Block upperBlock = world.getBlockAt(plot.x(), plot.y() + 1, plot.z());
        clearContainer(coreBlock, plot.plotId());
        clearContainer(upperBlock, plot.plotId());
        if (dropCore) {
            Location location = new Location(world, plot.x() + 0.5, plot.y() + 0.5, plot.z() + 0.5);
            world.dropItem(location, PlotItemFactory.createPlotCore(plot.plotId(), null, plot.cropType(), plot.radius(), plot.tier(), plot.efficiencyMultiplier()));
            coreBlock.setType(Material.AIR, false);
        } else if (matchesPlotTile(coreBlock.getState(), plot.plotId())) {
            coreBlock.setType(Material.AIR, false);
        }
        PlotFarmAPI.firePlotRemove(snapshot, dropCore);
    }

    public Optional<PlotRecord> getPlot(UUID plotId) {
        loadActivePlots();
        PlotRecord activeRecord = activeFarmPlots.get(plotId);
        if (activeRecord != null) {
            return Optional.of(activeRecord);
        }
        Optional<PlotRecord> cached = plotCache.get(plotId);
        if (cached.isPresent()) {
            PlotRecord record = cached.get();
            if (record.active()) {
                cachePlot(record);
            } else {
                removeCachedPlot(record);
            }
            return cached;
        }
        Optional<PlotRecord> record = plotDao.findById(plotId);
        record.ifPresent(found -> {
            plotCache.put(found);
            if (found.active()) {
                cachePlot(found);
            } else {
                removeCachedPlot(found);
            }
        });
        return record;
    }

    public List<PlotRecord> listPlots(UUID islandId) {
        loadActivePlots();
        List<PlotRecord> plots = plotDao.findByIsland(islandId);
        plots.forEach(plot -> {
            plotCache.put(plot);
            if (plot.active()) {
                cachePlot(plot);
            } else {
                removeCachedPlot(plot);
            }
        });
        return plots;
    }

    public ScanResult rescanPlot(UUID plotId, UUID requester) {
        return rescanPlot(plotId, requester, false);
    }

    private ScanResult rescanPlot(UUID plotId, UUID requester, boolean ignoreCooldown) {
        long now = clock.currentTimeMillis();
        if (!ignoreCooldown) {
            long cooldownMs = configuration.plots().rescanCooldownMinutes() * 60_000L;
            Long availableAt = rescanCooldowns.get(plotId);
            if (availableAt != null && availableAt > now) {
                long seconds = (availableAt - now) / 1000L;
                throw new PlotCreationException(messages.format("rescan_cd", "seconds", String.valueOf(seconds)));
            }
            rescanCooldowns.put(plotId, now + cooldownMs);
        }
        plotCache.invalidate(plotId);
        PlotRecord plot = plotDao.findById(plotId)
                .orElseThrow(() -> new PlotCreationException(messages.get("plot_not_found")));
        ScanResult result = performScan(plot, requester);
        return result;
    }

    public ScanResult upgradeRadius(PlotRecord plot, UUID actor) {
        RadiusTier nextTier = findNextRadiusTier(plot.tier());
        if (nextTier == null) {
            throw new PlotCreationException(messages.format("upgrade_max", "type", messages.get("upgrade_type_radius")));
        }
        withdrawIfNeeded(actor, nextTier.cost());
        plotDao.updateRadiusTier(plot.plotId(), nextTier.tier(), nextTier.radius());
        plotCache.invalidate(plot.plotId());
        PlotRecord refreshed = plotDao.findById(plot.plotId()).orElseThrow();
        ScanResult result = rescanPlot(refreshed.plotId(), actor, true);
        return result;
    }

    public ScanResult upgradeEfficiency(PlotRecord plot, UUID actor) {
        EfficiencyTier nextTier = findNextEfficiencyTier(plot.efficiencyMultiplier());
        if (nextTier == null) {
            throw new PlotCreationException(messages.format("upgrade_max", "type", messages.get("upgrade_type_efficiency")));
        }
        withdrawIfNeeded(actor, nextTier.cost());
        plotDao.updateEfficiency(plot.plotId(), nextTier.multiplier());
        plotCache.invalidate(plot.plotId());
        PlotRecord refreshed = plotDao.findById(plot.plotId()).orElseThrow();
        ScanResult result = rescanPlot(refreshed.plotId(), actor, true);
        return result;
    }

    public void processDuePlots(long nowMillis, String serverId) {
        List<PlotRecord> due = plotDao.findDue(serverId, nowMillis, 256);
        if (due.isEmpty()) {
            return;
        }
        for (PlotRecord plot : due) {
            if (plot.active()) {
                cachePlot(plot);
            }
            Optional<RedisLockToken> lock = lockManager.tryAcquire("pf:lock:plot:" + plot.plotId(), Duration.ofSeconds(30));
            if (lock.isEmpty()) {
                continue;
            }
            try {
                processSinglePlot(plot, nowMillis);
            } catch (Exception exception) {
                logger.log(Level.WARNING, "Failed processing plot " + plot.plotId(), exception);
            } finally {
                lockManager.release(lock.get());
            }
        }
    }

    public void processEnvironmentQueue() {
        int maxPerTick = Math.max(0, configuration.plots().autoRescanPerTick());
        if (maxPerTick <= 0) {
            return;
        }
        int processed = 0;
        while (processed < maxPerTick) {
            UUID plotId = automaticRescanQueue.poll();
            if (plotId == null) {
                break;
            }
            automaticRescanSet.remove(plotId);
            try {
                rescanPlot(plotId, null, true);
            } catch (PlotCreationException ignored) {
                // 메시지로 이미 전달되므로 무시
            } catch (Exception exception) {
                logger.log(Level.FINE, "Automatic environment rescan failed for plot " + plotId, exception);
            }
            processed++;
        }
    }

    public boolean canCreateMorePlots(Island island) {
        ensureIslandProfile(island);
        int limit = resolveIslandSlotLimit(island);
        int active = plotDao.countActiveByIsland(island.getUniqueId());
        return active < limit;
    }

    public int getActivePlotCount(Island island) {
        return (int) plotDao.findByIsland(island.getUniqueId()).stream()
                .filter(PlotRecord::active)
                .count();
    }

    public int getSlotLimit(Island island) {
        ensureIslandProfile(island);
        return resolveIslandSlotLimit(island);
    }

    public void deactivateIslandPlots(UUID islandId) {
        List<PlotRecord> plots = plotDao.findByIsland(islandId);
        plotDao.setActiveByIsland(islandId, false);
        plots.forEach(record -> {
            plotCache.invalidate(record.plotId());
            rescanCooldowns.remove(record.plotId());
            automaticRescanSet.remove(record.plotId());
            removeCachedPlot(record);
        });
    }

    public void handleIslandMembershipChange(Island island) {
        if (island == null) {
            return;
        }
        ensureIslandProfile(island);
        List<PlotRecord> plots = plotDao.findByIsland(island.getUniqueId());
        plots.forEach(plot -> {
            plotCache.put(plot);
            if (plot.active()) {
                cachePlot(plot);
            } else {
                removeCachedPlot(plot);
            }
        });
    }

    public void teleportToFarm(org.bukkit.entity.Player player, PlotRecord plot) {
        if (plot == null) {
            return;
        }
        PlotWorldManager.FarmLocation location = worldManager.ensureLocation(plot);
        plotDao.updateFarmLocation(plot.plotId(), location.worldName(), location.x(), location.y(), location.z());
        PlotRecord updated = plot.withFarmLocation(location.worldName(), location.x(), location.y(), location.z());
        plotCache.put(updated);
        cachePlot(updated);
        Location fromLocation = player.getLocation().clone();
        farmReturnPoints.put(player.getUniqueId(), fromLocation);
        worldManager.teleportToFarm(player, updated);
        PlotFarmAPI.firePlotEnterFarm(snapshotOf(updated), player.getUniqueId(), fromLocation, player.getLocation().clone());
    }

    public boolean returnFromFarm(org.bukkit.entity.Player player) {
        return returnFromFarm(player, true);
    }

    public boolean returnFromFarm(org.bukkit.entity.Player player, boolean notify) {
        UUID playerId = player.getUniqueId();
        Location destination = farmReturnPoints.remove(playerId);
        if (destination == null) {
            if (!player.getWorld().getName().equalsIgnoreCase(configuration.farmWorld().worldName())) {
                return false;
            }
            Location bed = player.getBedSpawnLocation();
            if (bed != null) {
                destination = bed.clone();
            } else if (!Bukkit.getWorlds().isEmpty()) {
                destination = Bukkit.getWorlds().get(0).getSpawnLocation();
            } else {
                return false;
            }
        }
        if (destination.getWorld() == null) {
            if (!Bukkit.getWorlds().isEmpty()) {
                destination.setWorld(Bukkit.getWorlds().get(0));
            } else {
                return false;
            }
        }
        Location fromLocation = player.getLocation().clone();
        PlotSnapshot snapshot = findPlotByFarmLocation(fromLocation)
                .map(this::snapshotOf)
                .orElse(null);
        player.teleport(destination);
        player.setFallDistance(0F);
        worldManager.clearWorldBorder(player);
        if (notify) {
            player.sendMessage(messages.get("return_success"));
        }
        if (snapshot != null) {
            PlotFarmAPI.firePlotLeaveFarm(snapshot, playerId, fromLocation, destination.clone());
        }
        return true;
    }

    public Optional<PlotRecord> findPlotByFarmLocation(Location location) {
        if (location == null || location.getWorld() == null) {
            return Optional.empty();
        }
        if (!location.getWorld().getName().equalsIgnoreCase(configuration.farmWorld().worldName())) {
            return Optional.empty();
        }
        loadActivePlots();
        int blockX = location.getBlockX();
        int blockY = location.getBlockY();
        int blockZ = location.getBlockZ();
        for (PlotRecord plot : activeFarmPlots.values()) {
            if (!plot.active()) {
                continue;
            }
            if (plot.farmWorld() == null || plot.farmX() == null || plot.farmY() == null || plot.farmZ() == null) {
                continue;
            }
            if (!location.getWorld().getName().equalsIgnoreCase(plot.farmWorld())) {
                continue;
            }
            int half = worldManager.buildRadius(plot);
            int minY = plot.farmY();
            int maxY = plot.farmY() + configuration.farmWorld().interiorHeight();
            if (Math.abs(blockX - plot.farmX()) <= half
                    && Math.abs(blockZ - plot.farmZ()) <= half
                    && blockY >= minY && blockY <= maxY) {
                plotCache.put(plot);
                return Optional.of(plot);
            }
        }
        return Optional.empty();
    }

    public void requestEnvironmentRescan(Location location) {
        if (location == null) {
            return;
        }
        World world = location.getWorld();
        if (world == null) {
            return;
        }
        String farmWorldName = configuration.farmWorld().worldName();
        if (world.getName().equalsIgnoreCase(farmWorldName)) {
            findPlotByFarmLocation(location).ifPresent(plot -> {
                if (automaticRescanSet.add(plot.plotId())) {
                    automaticRescanQueue.offer(plot.plotId());
                }
            });
            return;
        }
        Island island = SuperiorSkyblockBridge.getIslandAt(location);
        if (island == null) {
            return;
        }
        loadActivePlots();
        Set<UUID> plotIds = plotsByIsland.get(island.getUniqueId());
        if (plotIds == null || plotIds.isEmpty()) {
            List<PlotRecord> plots = plotDao.findByIsland(island.getUniqueId());
            for (PlotRecord plot : plots) {
                plotCache.put(plot);
                if (plot.active()) {
                    cachePlot(plot);
                } else {
                    removeCachedPlot(plot);
                }
            }
            plotIds = plotsByIsland.get(island.getUniqueId());
            if (plotIds == null || plotIds.isEmpty()) {
                return;
            }
        }
        int blockX = location.getBlockX();
        int blockZ = location.getBlockZ();
        for (UUID plotId : plotIds) {
            PlotRecord plot = activeFarmPlots.get(plotId);
            if (plot == null || !plot.active()) {
                continue;
            }
            if (!plot.world().equals(world.getName())) {
                continue;
            }
            int dx = blockX - plot.x();
            int dz = blockZ - plot.z();
            if (Math.abs(dx) > plot.radius() || Math.abs(dz) > plot.radius()) {
                continue;
            }
            if ((dx * dx) + (dz * dz) > plot.radius() * plot.radius()) {
                continue;
            }
            if (automaticRescanSet.add(plot.plotId())) {
                automaticRescanQueue.offer(plot.plotId());
            }
        }
    }

    private void processSinglePlot(PlotRecord plot, long nowMillis) {
        World world = Bukkit.getWorld(plot.world());
        if (world == null) {
            plotDao.setActive(plot.plotId(), false);
            plotCache.invalidate(plot.plotId());
            removeCachedPlot(plot);
            return;
        }
        Location core = new Location(world, plot.x(), plot.y(), plot.z());
        Block block = world.getBlockAt(core);
        if (!matchesPlotTile(block.getState(), plot.plotId())) {
            plotDao.setActive(plot.plotId(), false);
            plotCache.invalidate(plot.plotId());
            removeCachedPlot(plot);
            return;
        }
        Island island = SuperiorSkyblockBridge.getIslandAt(core);
        if (island == null) {
            plotDao.setActive(plot.plotId(), false);
            plotCache.invalidate(plot.plotId());
            removeCachedPlot(plot);
            return;
        }
        PlotSettings settings = configuration.plots();
        long periodMs = plot.intervalMinutes() * 60_000L;
        long offlineCap = settings.offlineCapHours() * 3_600_000L;
        long maxCycles = Math.max(1L, offlineCap / periodMs);
        long cycles = 1L;
        if (nowMillis > plot.nextAt()) {
            long missed = nowMillis - plot.nextAt();
            cycles = Math.min(maxCycles, Math.max(1L, missed / periodMs + 1));
        }
        double perCycle = plot.capacityPerHour() * (plot.intervalMinutes() / 60.0D);
        double exact = perCycle * cycles + plot.remainder();
        int give = (int) Math.floor(exact);
        double remainder = exact - give;
        long periodStart = plot.nextAt();
        int delivered = 0;

        if (give > 0) {
            delivered = deliverHarvest(world, plot, core, give);
            int notDelivered = give - delivered;
            if (notDelivered > 0) {
                remainder += notDelivered;
            }
            if (delivered > 0) {
                payoutDao.insertIgnore(plot.plotId(), plot.nextAt(), delivered);
                notifyOwner(plot, delivered);
            }
        }
        long nextAt = plot.nextAt() + cycles * periodMs;
        plotDao.updateAfterPayout(plot.plotId(), remainder, nextAt);
        PlotRecord scheduled = plot.withScheduling(remainder, nextAt);
        plotCache.put(scheduled);
        cachePlot(scheduled);
        if (delivered > 0) {
            PlotFarmAPI.firePlotPayout(snapshotOf(scheduled), delivered, remainder, periodStart);
        }
    }

    private int deliverHarvest(World world, PlotRecord plot, Location core, int amount) {
        Material material = plot.cropType().payoutMaterial();
        int remaining = amount;
        Container container = resolvePlotContainer(world, plot);
        if (container != null) {
            Inventory inventory = container.getInventory();
            int maxStack = material.getMaxStackSize();
            while (remaining > 0) {
                int stackSize = Math.min(remaining, maxStack);
                ItemStack stack = new ItemStack(material, stackSize);
                Map<Integer, ItemStack> leftover = inventory.addItem(stack);
                if (leftover.isEmpty()) {
                    remaining -= stackSize;
                } else {
                    ItemStack leftoverStack = leftover.values().iterator().next();
                    remaining -= (stackSize - leftoverStack.getAmount());
                    break;
                }
            }
            container.update(true, false);
        }
        if (remaining > 0) {
            dropItems(world, core, material, remaining);
            remaining = 0;
        }
        return amount - remaining;
    }

    private void dropItems(World world, Location location, Material material, int amount) {
        int maxStack = material.getMaxStackSize();
        Location dropLocation = location.clone().add(0.5, 1, 0.5);
        int remaining = amount;
        while (remaining > 0) {
            int stackSize = Math.min(remaining, maxStack);
            ItemStack stack = new ItemStack(material, stackSize);
            world.dropItemNaturally(dropLocation, stack);
            remaining -= stackSize;
        }
    }

    private void ensureIslandProfile(Island island) {
        UUID islandId = island.getUniqueId();
        if (islandProfileDao.findById(islandId).isPresent()) {
            return;
        }
        int slots = configuration.plots().limitForRank(resolveRankKey(island), 1);
        islandProfileDao.save(new IslandProfileRecord(islandId, slots, Instant.now()));
    }

    private int resolveIslandSlotLimit(Island island) {
        UUID islandId = island.getUniqueId();
        Optional<IslandProfileRecord> profile = islandProfileDao.findById(islandId);
        return profile.map(IslandProfileRecord::plotSlots)
                .orElse(configuration.plots().limitForRank(resolveRankKey(island), 1));
    }

    private void validateSpacing(UUID islandId, Location center, int radius, UUID newPlotId) {
        int spacing = configuration.plots().minSpacingBlocks();
        if (spacing <= 0) {
            return;
        }
        List<PlotRecord> plots = plotDao.findByIsland(islandId);
        for (PlotRecord existing : plots) {
            plotCache.put(existing);
            if (!existing.active() || existing.plotId().equals(newPlotId)) {
                continue;
            }
            double dx = center.getBlockX() - existing.x();
            double dz = center.getBlockZ() - existing.z();
            double distanceSquared = dx * dx + dz * dz;
            double minDistance = existing.radius() + spacing + radius;
            if (distanceSquared < minDistance * minDistance) {
                throw new PlotCreationException(messages.format("spacing_violation", "spacing", String.valueOf(spacing)));
            }
        }
    }

    private ScanResult performScan(PlotRecord plot, UUID actor) {
        PlotWorldManager.FarmLocation farmLocation = worldManager.ensureLocation(plot);
        worldManager.prepareArea(plot);
        World farmWorld = worldManager.farmWorld();
        Location location = new Location(farmWorld, farmLocation.x(), farmLocation.y(), farmLocation.z());
        ScanResult result = plotScanner.scan(location, plot.radius(), plot.cropType(), plot.efficiencyMultiplier());
        PlotRecord withCapacity = plot.withCapacity(result.capacityPerHour(), result.tilesWeight(), configuration.plots().alpha());
        PlotRecord updated = withCapacity.withFarmLocation(farmLocation.worldName(), farmLocation.x(), farmLocation.y(), farmLocation.z());
        plotDao.updateCapacity(updated);
        plotDao.updateFarmLocation(updated.plotId(), updated.farmWorld(), updated.farmX(), updated.farmY(), updated.farmZ());
        plotCache.put(updated);
        cachePlot(updated);
        recordSnapshot(updated, result, actor);
        PlotFarmAPI.firePlotRescan(snapshotOf(updated), actor, result);
        return result;
    }

    private void recordSnapshot(PlotRecord plot, ScanResult result, UUID actor) {
        String scanner = actor != null ? actor.toString() : "system";
        scanSnapshotDao.save(new ScanSnapshotRecord(0L, plot.plotId(), result.tiles(), result.tilesWeight(), result.effectiveTiles(), result.capacityPerHour(), scanner, Instant.now()));
    }

    private RadiusTier findNextRadiusTier(int currentTier) {
        return configuration.radiusTiers().stream()
                .filter(tier -> tier.tier() > currentTier)
                .sorted((a, b) -> Integer.compare(a.tier(), b.tier()))
                .findFirst()
                .orElse(null);
    }

    private EfficiencyTier findNextEfficiencyTier(double currentMultiplier) {
        EfficiencyTier current = configuration.efficiencyTiers().stream()
                .filter(tier -> Double.compare(tier.multiplier(), currentMultiplier) == 0)
                .findFirst()
                .orElse(null);
        int currentIndex = current == null ? 0 : current.tier();
        return configuration.efficiencyTiers().stream()
                .filter(tier -> tier.tier() > currentIndex)
                .sorted((a, b) -> Integer.compare(a.tier(), b.tier()))
                .findFirst()
                .orElse(null);
    }

    private void withdrawIfNeeded(UUID actor, long cost) {
        if (cost <= 0) {
            return;
        }
        if (actor == null) {
            return;
        }
        org.bukkit.entity.Player player = Bukkit.getPlayer(actor);
        if (player == null) {
            return;
        }
        double amount = cost;
        if (!economy.hasBalance(player, amount)) {
            throw new PlotCreationException(messages.format("insufficient_funds", "amount", String.valueOf(cost)));
        }
        if (!economy.withdraw(player, amount)) {
            throw new PlotCreationException(messages.format("insufficient_funds", "amount", String.valueOf(cost)));
        }
    }

    private void clearContainer(Block block, UUID plotId) {
        BlockState state = block.getState();
        if (!(state instanceof Container container)) {
            return;
        }
        if (!matchesPlotTile(state, plotId)) {
            return;
        }
        Inventory inventory = container.getInventory();
        Location drop = block.getLocation().add(0.5, 0.5, 0.5);
        for (ItemStack stack : inventory.getContents()) {
            if (stack != null && stack.getAmount() > 0) {
                block.getWorld().dropItem(drop, stack.clone());
            }
        }
        inventory.clear();
        block.setType(Material.AIR, false);
    }

    private Container resolvePlotContainer(World world, PlotRecord plot) {
        Block coreBlock = world.getBlockAt(plot.x(), plot.y(), plot.z());
        Container container = resolveContainer(coreBlock, plot.plotId());
        if (container != null) {
            return container;
        }
        Block upperBlock = world.getBlockAt(plot.x(), plot.y() + 1, plot.z());
        return resolveContainer(upperBlock, plot.plotId());
    }

    private Container resolveContainer(Block block, UUID plotId) {
        BlockState state = block.getState();
        if (!(state instanceof Container container)) {
            return null;
        }
        if (!matchesPlotTile(state, plotId)) {
            return null;
        }
        return container;
    }

    private boolean matchesPlotTile(BlockState state, UUID plotId) {
        if (!(state instanceof org.bukkit.block.TileState tileState)) {
            return false;
        }
        PersistentDataContainer pdc = tileState.getPersistentDataContainer();
        byte[] stored = pdc.get(PlotKeys.PLOT_ID, PersistentDataType.BYTE_ARRAY);
        return stored != null && UuidUtil.fromBytes(stored).equals(plotId);
    }

    private void notifyOwner(PlotRecord plot, int amount) {
        org.bukkit.entity.Player owner = Bukkit.getPlayer(plot.ownerUuid());
        if (owner == null || !owner.isOnline()) {
            return;
        }
        owner.sendMessage(messages.format("payout",
                "crop", plot.cropType().name(),
                "amount", String.valueOf(amount),
                "interval", String.valueOf(plot.intervalMinutes())));
    }

    private void rollbackPlotCreation(PlotRecord record) {
        try {
            plotDao.delete(record.plotId());
        } catch (Exception exception) {
            logger.log(Level.WARNING, "Failed to rollback plot " + record.plotId(), exception);
        }
        plotCache.invalidate(record.plotId());
        removeCachedPlot(record);
        worldManager.releaseReservation(record.plotId());
        try {
            worldManager.cleanupArea(record);
        } catch (Exception exception) {
            logger.log(Level.FINE, "Failed to cleanup farm area after rollback for plot " + record.plotId(), exception);
        }
    }

    private void cachePlot(PlotRecord record) {
        if (record == null || !record.active()) {
            return;
        }
        activeFarmPlots.put(record.plotId(), record);
        plotsByIsland.computeIfAbsent(record.islandId(), key -> ConcurrentHashMap.newKeySet()).add(record.plotId());
    }

    private void removeCachedPlot(PlotRecord record) {
        if (record == null) {
            return;
        }
        activeFarmPlots.remove(record.plotId());
        plotsByIsland.computeIfPresent(record.islandId(), (key, set) -> {
            set.remove(record.plotId());
            return set.isEmpty() ? null : set;
        });
    }

    public Location getFarmCenter(PlotRecord plot) {
        return worldManager.getFarmLocation(plot);
    }

    private PlotSnapshot snapshotOf(PlotRecord record) {
        return new PlotSnapshot(
                record.plotId(),
                record.islandId(),
                record.ownerUuid(),
                record.cropType(),
                record.tier(),
                record.radius(),
                record.efficiencyMultiplier(),
                record.capacityPerHour(),
                record.tilesWeight(),
                record.alphaUsed(),
                record.world(),
                record.x(),
                record.y(),
                record.z(),
                record.farmWorld(),
                record.farmX(),
                record.farmY(),
                record.farmZ(),
                record.homeServer(),
                record.intervalMinutes(),
                record.remainder(),
                record.nextAt(),
                record.active(),
                record.createdAt()
        );
    }

    @Override
    public Optional<PlotSnapshot> find(UUID plotId) {
        return getPlot(plotId).map(this::snapshotOf);
    }

    @Override
    public List<PlotSnapshot> listByIsland(UUID islandId) {
        return listPlots(islandId).stream()
                .map(this::snapshotOf)
                .collect(Collectors.toList());
    }

    private String resolveRankKey(Island island) {
        return SuperiorSkyblockBridge.getIslandRankKey(island)
                .map(name -> name.toLowerCase(Locale.ROOT))
                .orElse("default");
    }
}
