package wiki.creeper.plotfarm.storage.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

import wiki.creeper.plotfarm.storage.DatabaseManager;
import wiki.creeper.plotfarm.util.UuidUtil;

public final class MySqlPayoutDao implements PayoutDao {

    private final DatabaseManager databaseManager;
    private final Logger logger;

    public MySqlPayoutDao(DatabaseManager databaseManager, Logger logger) {
        this.databaseManager = databaseManager;
        this.logger = logger;
    }

    @Override
    public void insertIgnore(UUID plotId, long periodStart, int itemsGiven) {
        String sql = "INSERT IGNORE INTO pf_payout (plot_id, period_start, items_given) VALUES (?, ?, ?)";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBytes(1, UuidUtil.toBytes(plotId));
            statement.setLong(2, periodStart);
            statement.setInt(3, itemsGiven);
            statement.executeUpdate();
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to insert payout log", exception);
        }
    }
}
