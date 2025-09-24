package wiki.creeper.plotfarm.storage.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

import wiki.creeper.plotfarm.model.IslandProfileRecord;
import wiki.creeper.plotfarm.storage.DatabaseManager;
import wiki.creeper.plotfarm.util.UuidUtil;

public final class MySqlIslandProfileDao implements IslandProfileDao {

    private final DatabaseManager databaseManager;
    private final Logger logger;

    public MySqlIslandProfileDao(DatabaseManager databaseManager, Logger logger) {
        this.databaseManager = databaseManager;
        this.logger = logger;
    }

    @Override
    public Optional<IslandProfileRecord> findById(UUID islandId) {
        String sql = "SELECT * FROM pf_island_profile WHERE island_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBytes(1, UuidUtil.toBytes(islandId));
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    Timestamp ts = resultSet.getTimestamp("last_updated");
                    return Optional.of(new IslandProfileRecord(
                            islandId,
                            resultSet.getInt("plot_slots"),
                            ts != null ? ts.toInstant() : Instant.now()
                    ));
                }
            }
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to fetch island profile " + islandId, exception);
        }
        return Optional.empty();
    }

    @Override
    public void save(IslandProfileRecord record) {
        String sql = "REPLACE INTO pf_island_profile (island_id, plot_slots, last_updated) VALUES (?, ?, ?)";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBytes(1, UuidUtil.toBytes(record.islandId()));
            statement.setInt(2, record.plotSlots());
            statement.setTimestamp(3, Timestamp.from(record.lastUpdated()));
            statement.executeUpdate();
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to save island profile " + record.islandId(), exception);
        }
    }

    @Override
    public void updateSlots(UUID islandId, int plotSlots) {
        String sql = "UPDATE pf_island_profile SET plot_slots = ?, last_updated = CURRENT_TIMESTAMP WHERE island_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, plotSlots);
            statement.setBytes(2, UuidUtil.toBytes(islandId));
            statement.executeUpdate();
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to update plot slots for island " + islandId, exception);
        }
    }
}
