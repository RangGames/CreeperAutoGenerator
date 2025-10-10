package wiki.creeper.plotfarm.storage.cache;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;

import wiki.creeper.plotfarm.crop.CropType;
import wiki.creeper.plotfarm.model.PlotRecord;
import wiki.creeper.plotfarm.storage.RedisManager;

public final class RedisPlotCache {

    private final RedisManager redisManager;
    private final Logger logger;
    private final int ttlSeconds;

    public RedisPlotCache(RedisManager redisManager, Logger logger, int ttlSeconds) {
        this.redisManager = redisManager;
        this.logger = logger;
        this.ttlSeconds = ttlSeconds;
    }

    public Optional<PlotRecord> get(UUID plotId) {
        if (!redisManager.isEnabled()) {
            return Optional.empty();
        }
        Optional<StatefulRedisConnection<String, String>> optional = redisManager.borrow();
        if (optional.isEmpty()) {
            return Optional.empty();
        }
        try (StatefulRedisConnection<String, String> connection = optional.get()) {
            RedisCommands<String, String> commands = connection.sync();
            String value = commands.get(key(plotId));
            if (value == null || value.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(deserialize(value));
        } catch (Exception exception) {
            logger.log(Level.FINEST, "Failed to read plot cache", exception);
            return Optional.empty();
        }
    }

    public void put(PlotRecord record) {
        if (!redisManager.isEnabled()) {
            return;
        }
        Optional<StatefulRedisConnection<String, String>> optional = redisManager.borrow();
        if (optional.isEmpty()) {
            return;
        }
        try (StatefulRedisConnection<String, String> connection = optional.get()) {
            RedisCommands<String, String> commands = connection.sync();
            commands.setex(key(record.plotId()), ttlSeconds, serialize(record));
        } catch (Exception exception) {
            logger.log(Level.FINEST, "Failed to write plot cache", exception);
        }
    }

    public void invalidate(UUID plotId) {
        if (!redisManager.isEnabled()) {
            return;
        }
        Optional<StatefulRedisConnection<String, String>> optional = redisManager.borrow();
        if (optional.isEmpty()) {
            return;
        }
        try (StatefulRedisConnection<String, String> connection = optional.get()) {
            RedisCommands<String, String> commands = connection.sync();
            commands.del(key(plotId));
        } catch (Exception exception) {
            logger.log(Level.FINEST, "Failed to invalidate plot cache", exception);
        }
    }

    private String key(UUID plotId) {
        return "pf:plotcache:" + plotId;
    }

    private String serialize(PlotRecord record) {
        String farmWorld = record.farmWorld() != null ? record.farmWorld() : "";
        String farmX = record.farmX() != null ? String.valueOf(record.farmX()) : "";
        String farmY = record.farmY() != null ? String.valueOf(record.farmY()) : "";
        String farmZ = record.farmZ() != null ? String.valueOf(record.farmZ()) : "";
        return record.plotId() + "|" +
                record.islandId() + "|" +
                record.ownerUuid() + "|" +
                record.cropType().name() + "|" +
                record.tier() + "|" +
                record.radius() + "|" +
                record.efficiencyMultiplier() + "|" +
                record.capacityPerHour() + "|" +
                record.tilesWeight() + "|" +
                record.alphaUsed() + "|" +
                record.world() + "|" +
                record.x() + "|" +
                record.y() + "|" +
                record.z() + "|" +
                farmWorld + "|" +
                farmX + "|" +
                farmY + "|" +
                farmZ + "|" +
                record.homeServer() + "|" +
                record.intervalMinutes() + "|" +
                record.remainder() + "|" +
                record.nextAt() + "|" +
                (record.active() ? 1 : 0) + "|" +
                record.createdAt().toEpochMilli();
    }

    private PlotRecord deserialize(String value) {
        String[] parts = value.split("\\|", -1);
        if (parts.length < 20) {
            throw new IllegalArgumentException("Invalid plot cache payload length: " + parts.length);
        }
        UUID plotId = UUID.fromString(parts[0]);
        UUID islandId = UUID.fromString(parts[1]);
        UUID ownerId = UUID.fromString(parts[2]);
        CropType cropType = CropType.fromString(parts[3]).orElse(CropType.WHEAT);
        int tier = Integer.parseInt(parts[4]);
        int radius = Integer.parseInt(parts[5]);
        double efficiency = Double.parseDouble(parts[6]);
        double capacity = Double.parseDouble(parts[7]);
        double tilesWeight = Double.parseDouble(parts[8]);
        double alpha = Double.parseDouble(parts[9]);
        String world = parts[10];
        int x = Integer.parseInt(parts[11]);
        int y = Integer.parseInt(parts[12]);
        int z = Integer.parseInt(parts[13]);
        int index = 14;
        String farmWorld = parts.length > index ? parts[index] : "";
        index++;
        String farmX = parts.length > index ? parts[index] : "";
        index++;
        String farmY = parts.length > index ? parts[index] : "";
        index++;
        String farmZ = parts.length > index ? parts[index] : "";
        index++;
        String homeServer = parts.length > index ? parts[index] : "";
        index++;
        int interval = parts.length > index ? Integer.parseInt(parts[index]) : 5;
        index++;
        double remainder = parts.length > index ? Double.parseDouble(parts[index]) : 0D;
        index++;
        long nextAt = parts.length > index ? Long.parseLong(parts[index]) : 0L;
        index++;
        boolean active = parts.length > index && "1".equals(parts[index]);
        index++;
        long created = parts.length > index ? Long.parseLong(parts[index]) : System.currentTimeMillis();
        Integer farmXi = farmX.isBlank() ? null : Integer.valueOf(farmX);
        Integer farmYi = farmY.isBlank() ? null : Integer.valueOf(farmY);
        Integer farmZi = farmZ.isBlank() ? null : Integer.valueOf(farmZ);
        String farmWorldValue = farmWorld.isBlank() ? null : farmWorld;
        return PlotRecord.builder()
                .plotId(plotId)
                .islandId(islandId)
                .ownerUuid(ownerId)
                .cropType(cropType)
                .tier(tier)
                .radius(radius)
                .efficiencyMultiplier(efficiency)
                .capacityPerHour(capacity)
                .tilesWeight(tilesWeight)
                .alphaUsed(alpha)
                .world(world)
                .coordinates(x, y, z)
                .farmLocation(farmWorldValue, farmXi, farmYi, farmZi)
                .homeServer(homeServer)
                .intervalMinutes(interval)
                .remainder(remainder)
                .nextAt(nextAt)
                .active(active)
                .createdAt(Instant.ofEpochMilli(created))
                .build();
    }
}

