package wiki.creeper.plotfarm.storage.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jetbrains.annotations.NotNull;

import wiki.creeper.plotfarm.crop.CropType;
import wiki.creeper.plotfarm.model.PlotRecord;
import wiki.creeper.plotfarm.storage.DatabaseManager;
import wiki.creeper.plotfarm.util.UuidUtil;

public final class MySqlPlotDao implements PlotDao {

    private final DatabaseManager databaseManager;
    private final Logger logger;

    public MySqlPlotDao(DatabaseManager databaseManager, Logger logger) {
        this.databaseManager = databaseManager;
        this.logger = logger;
    }

    @Override
    public void save(PlotRecord plot) {
        String sql = "REPLACE INTO pf_plot (plot_id, island_id, owner_uuid, crop_type, tier, radius, efficiency_mult, " +
                "capacity_per_hour, tiles_weight, alpha_used, world, x, y, z, farm_world, farm_x, farm_y, farm_z, home_server, interval_minutes, remainder, next_at, active, created_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            bindPlot(statement, plot);
            statement.executeUpdate();
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to save plot " + plot.plotId(), exception);
            throw new IllegalStateException("Failed to save plot", exception);
        }
    }

    @Override
    public Optional<PlotRecord> findById(UUID plotId) {
        String sql = "SELECT * FROM pf_plot WHERE plot_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBytes(1, UuidUtil.toBytes(plotId));
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return Optional.of(mapPlot(resultSet));
                }
            }
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to fetch plot " + plotId, exception);
        }
        return Optional.empty();
    }

    @Override
    public List<PlotRecord> findByIsland(UUID islandId) {
        String sql = "SELECT * FROM pf_plot WHERE island_id = ?";
        List<PlotRecord> plots = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBytes(1, UuidUtil.toBytes(islandId));
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    plots.add(mapPlot(resultSet));
                }
            }
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to list plots for island " + islandId, exception);
        }
        return plots;
    }

    @Override
    public List<PlotRecord> findAll() {
        String sql = "SELECT * FROM pf_plot";
        List<PlotRecord> plots = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                plots.add(mapPlot(resultSet));
            }
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to list plots", exception);
        }
        return plots;
    }

    @Override
    public int countActiveByIsland(UUID islandId) {
        String sql = "SELECT COUNT(*) FROM pf_plot WHERE island_id = ? AND active = 1";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBytes(1, UuidUtil.toBytes(islandId));
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return resultSet.getInt(1);
                }
            }
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to count plots for island " + islandId, exception);
        }
        return 0;
    }

    @Override
    public List<PlotRecord> findDue(String homeServer, long nowMillis, int limit) {
        String sql = "SELECT * FROM pf_plot WHERE home_server = ? AND active = 1 AND next_at <= ? ORDER BY next_at ASC LIMIT ?";
        List<PlotRecord> plots = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, homeServer);
            statement.setLong(2, nowMillis);
            statement.setInt(3, limit);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    plots.add(mapPlot(resultSet));
                }
            }
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to query due plots", exception);
        }
        return plots;
    }

    @Override
    public void updateAfterPayout(UUID plotId, double remainder, long nextAt) {
        String sql = "UPDATE pf_plot SET remainder = ?, next_at = ? WHERE plot_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setDouble(1, remainder);
            statement.setLong(2, nextAt);
            statement.setBytes(3, UuidUtil.toBytes(plotId));
            statement.executeUpdate();
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to update payout fields for plot " + plotId, exception);
        }
    }

    @Override
    public void updateCapacity(PlotRecord plot) {
        String sql = "UPDATE pf_plot SET capacity_per_hour = ?, tiles_weight = ?, alpha_used = ?, tier = ?, radius = ?, efficiency_mult = ? WHERE plot_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setDouble(1, plot.capacityPerHour());
            statement.setDouble(2, plot.tilesWeight());
            statement.setDouble(3, plot.alphaUsed());
            statement.setInt(4, plot.tier());
            statement.setInt(5, plot.radius());
            statement.setDouble(6, plot.efficiencyMultiplier());
            statement.setBytes(7, UuidUtil.toBytes(plot.plotId()));
            statement.executeUpdate();
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to update capacity for plot " + plot.plotId(), exception);
        }
    }

    @Override
    public void setActive(UUID plotId, boolean active) {
        String sql = "UPDATE pf_plot SET active = ? WHERE plot_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBoolean(1, active);
            statement.setBytes(2, UuidUtil.toBytes(plotId));
            statement.executeUpdate();
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to update active flag for plot " + plotId, exception);
        }
    }

    @Override
    public void delete(UUID plotId) {
        byte[] idBytes = UuidUtil.toBytes(plotId);
        try (Connection connection = databaseManager.getConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try (PreparedStatement deleteSnapshots = connection.prepareStatement("DELETE FROM pf_scan_snapshot WHERE plot_id = ?");
                 PreparedStatement deletePayouts = connection.prepareStatement("DELETE FROM pf_payout WHERE plot_id = ?");
                 PreparedStatement deletePlot = connection.prepareStatement("DELETE FROM pf_plot WHERE plot_id = ?")) {
                deleteSnapshots.setBytes(1, idBytes);
                deleteSnapshots.executeUpdate();

                deletePayouts.setBytes(1, idBytes);
                deletePayouts.executeUpdate();

                deletePlot.setBytes(1, idBytes);
                deletePlot.executeUpdate();

                connection.commit();
            } catch (SQLException exception) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackException) {
                    logger.log(Level.SEVERE, "Failed to rollback plot deletion for " + plotId, rollbackException);
                }
                logger.log(Level.SEVERE, "Failed to delete plot " + plotId, exception);
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to delete plot " + plotId, exception);
        }
    }

    @Override
    public void updateRadiusTier(UUID plotId, int tier, int radius) {
        String sql = "UPDATE pf_plot SET tier = ?, radius = ? WHERE plot_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, tier);
            statement.setInt(2, radius);
            statement.setBytes(3, UuidUtil.toBytes(plotId));
            statement.executeUpdate();
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to update radius tier for plot " + plotId, exception);
        }
    }

    @Override
    public void updateEfficiency(UUID plotId, double multiplier) {
        String sql = "UPDATE pf_plot SET efficiency_mult = ? WHERE plot_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setDouble(1, multiplier);
            statement.setBytes(2, UuidUtil.toBytes(plotId));
            statement.executeUpdate();
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to update efficiency for plot " + plotId, exception);
        }
    }

    @Override
    public void setActiveByIsland(UUID islandId, boolean active) {
        String sql = "UPDATE pf_plot SET active = ? WHERE island_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBoolean(1, active);
            statement.setBytes(2, UuidUtil.toBytes(islandId));
            statement.executeUpdate();
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to update active flag for island " + islandId, exception);
        }
    }

    private void bindPlot(PreparedStatement statement, PlotRecord plot) throws SQLException {
        statement.setBytes(1, UuidUtil.toBytes(plot.plotId()));
        statement.setBytes(2, UuidUtil.toBytes(plot.islandId()));
        statement.setBytes(3, UuidUtil.toBytes(plot.ownerUuid()));
        statement.setString(4, plot.cropType().name());
        statement.setInt(5, plot.tier());
        statement.setInt(6, plot.radius());
        statement.setDouble(7, plot.efficiencyMultiplier());
        statement.setDouble(8, plot.capacityPerHour());
        statement.setDouble(9, plot.tilesWeight());
        statement.setDouble(10, plot.alphaUsed());
        statement.setString(11, plot.world());
        statement.setInt(12, plot.x());
        statement.setInt(13, plot.y());
        statement.setInt(14, plot.z());
        if (plot.farmWorld() != null) {
            statement.setString(15, plot.farmWorld());
        } else {
            statement.setNull(15, java.sql.Types.VARCHAR);
        }
        if (plot.farmX() != null) {
            statement.setInt(16, plot.farmX());
        } else {
            statement.setNull(16, java.sql.Types.INTEGER);
        }
        if (plot.farmY() != null) {
            statement.setInt(17, plot.farmY());
        } else {
            statement.setNull(17, java.sql.Types.INTEGER);
        }
        if (plot.farmZ() != null) {
            statement.setInt(18, plot.farmZ());
        } else {
            statement.setNull(18, java.sql.Types.INTEGER);
        }
        statement.setString(19, plot.homeServer());
        statement.setInt(20, plot.intervalMinutes());
        statement.setDouble(21, plot.remainder());
        statement.setLong(22, plot.nextAt());
        statement.setBoolean(23, plot.active());
        statement.setTimestamp(24, Timestamp.from(plot.createdAt()));
    }

    @NotNull
    private PlotRecord mapPlot(ResultSet rs) throws SQLException {
        UUID plotId = UuidUtil.fromBytes(rs.getBytes("plot_id"));
        UUID islandId = UuidUtil.fromBytes(rs.getBytes("island_id"));
        UUID ownerUuid = UuidUtil.fromBytes(rs.getBytes("owner_uuid"));
        CropType cropType = CropType.fromString(rs.getString("crop_type"))
                .orElseThrow(() -> new IllegalStateException("Unknown crop type in DB"));
        int tier = rs.getInt("tier");
        int radius = rs.getInt("radius");
        double efficiency = rs.getDouble("efficiency_mult");
        double capacity = rs.getDouble("capacity_per_hour");
        double tilesWeight = rs.getDouble("tiles_weight");
        double alphaUsed = rs.getDouble("alpha_used");
        String world = rs.getString("world");
        int x = rs.getInt("x");
        int y = rs.getInt("y");
        int z = rs.getInt("z");
        String homeServer = rs.getString("home_server");
        int interval = rs.getInt("interval_minutes");
        double remainder = rs.getDouble("remainder");
        long nextAt = rs.getLong("next_at");
        boolean active = rs.getBoolean("active");
        Timestamp createdAt = rs.getTimestamp("created_at");
        String farmWorld = rs.getString("farm_world");
        Integer farmX = (Integer) rs.getObject("farm_x");
        Integer farmY = (Integer) rs.getObject("farm_y");
        Integer farmZ = (Integer) rs.getObject("farm_z");
        return PlotRecord.builder()
                .plotId(plotId)
                .islandId(islandId)
                .ownerUuid(ownerUuid)
                .cropType(cropType)
                .tier(tier)
                .radius(radius)
                .efficiencyMultiplier(efficiency)
                .capacityPerHour(capacity)
                .tilesWeight(tilesWeight)
                .alphaUsed(alphaUsed)
                .world(world)
                .coordinates(x, y, z)
                .farmLocation(farmWorld, farmX, farmY, farmZ)
                .homeServer(homeServer)
                .intervalMinutes(interval)
                .remainder(remainder)
                .nextAt(nextAt)
                .active(active)
                .createdAt(createdAt != null ? createdAt.toInstant() : Instant.now())
                .build();
    }

    @Override
    public void updateFarmLocation(UUID plotId, String farmWorld, Integer farmX, Integer farmY, Integer farmZ) {
        String sql = "UPDATE pf_plot SET farm_world = ?, farm_x = ?, farm_y = ?, farm_z = ? WHERE plot_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            if (farmWorld != null) {
                statement.setString(1, farmWorld);
            } else {
                statement.setNull(1, java.sql.Types.VARCHAR);
            }
            if (farmX != null) {
                statement.setInt(2, farmX);
            } else {
                statement.setNull(2, java.sql.Types.INTEGER);
            }
            if (farmY != null) {
                statement.setInt(3, farmY);
            } else {
                statement.setNull(3, java.sql.Types.INTEGER);
            }
            if (farmZ != null) {
                statement.setInt(4, farmZ);
            } else {
                statement.setNull(4, java.sql.Types.INTEGER);
            }
            statement.setBytes(5, UuidUtil.toBytes(plotId));
            statement.executeUpdate();
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to update farm location for plot " + plotId, exception);
        }
    }
}
