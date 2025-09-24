package wiki.creeper.plotfarm.storage.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

import wiki.creeper.plotfarm.model.ScanSnapshotRecord;
import wiki.creeper.plotfarm.storage.DatabaseManager;
import wiki.creeper.plotfarm.util.UuidUtil;

public final class MySqlScanSnapshotDao implements ScanSnapshotDao {

    private final DatabaseManager databaseManager;
    private final Logger logger;

    public MySqlScanSnapshotDao(DatabaseManager databaseManager, Logger logger) {
        this.databaseManager = databaseManager;
        this.logger = logger;
    }

    @Override
    public void save(ScanSnapshotRecord snapshot) {
        String sql = "INSERT INTO pf_scan_snapshot (plot_id, tiles, tiles_weight, effective_tiles, capacity_per_hour, scanner, created_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBytes(1, UuidUtil.toBytes(snapshot.plotId()));
            statement.setInt(2, snapshot.tiles());
            statement.setDouble(3, snapshot.tilesWeight());
            statement.setDouble(4, snapshot.effectiveTiles());
            statement.setDouble(5, snapshot.capacityPerHour());
            statement.setString(6, snapshot.scanner());
            statement.setTimestamp(7, Timestamp.from(snapshot.createdAt()));
            statement.executeUpdate();
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to insert scan snapshot", exception);
        }
    }

    @Override
    public int countRecent(UUID plotId, int limit) {
        String sql = "SELECT COUNT(*) FROM (SELECT 1 FROM pf_scan_snapshot WHERE plot_id = ? ORDER BY created_at DESC LIMIT ?) t";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBytes(1, UuidUtil.toBytes(plotId));
            statement.setInt(2, limit);
            try (var resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return resultSet.getInt(1);
                }
            }
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to count snapshots", exception);
        }
        return 0;
    }
}
