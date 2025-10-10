package wiki.creeper.plotfarm.storage;

import java.io.Closeable;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.ZoneOffset;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import wiki.creeper.plotfarm.config.DatabaseSettings;

public final class DatabaseManager implements Closeable {
    private final HikariDataSource dataSource;
    private final Logger logger;

    public DatabaseManager(DatabaseSettings settings, Logger logger) {
        this.logger = logger;
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(settings.jdbcUrl());
        config.setUsername(settings.username());
        config.setPassword(settings.password());
        config.setMaximumPoolSize(settings.maxPoolSize());
        config.setMinimumIdle(Math.min(2, settings.maxPoolSize()));
        config.setPoolName("PlotFarm-Hikari");
        config.addDataSourceProperty("cachePrepStmts", "true");
        config.addDataSourceProperty("prepStmtCacheSize", "250");
        config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        config.addDataSourceProperty("useServerPrepStmts", "true");
        config.addDataSourceProperty("characterEncoding", "utf8");
        config.addDataSourceProperty("serverTimezone", ZoneOffset.UTC.getId());
        config.setMaxLifetime(settings.maxLifetimeMillis());
        config.setIdleTimeout(settings.idleTimeoutMillis());
        config.setConnectionTimeout(settings.connectionTimeoutMillis());
        config.setValidationTimeout(settings.validationTimeoutMillis());
        long keepaliveTime = settings.keepaliveTimeMillis();
        if (keepaliveTime > 0L) {
            config.setKeepaliveTime(keepaliveTime);
        }
        this.dataSource = new HikariDataSource(config);
    }

    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    public void initialize() {
        try (Connection connection = getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS pf_island_profile (" +
                    "island_id      BINARY(16) PRIMARY KEY," +
                    "plot_slots     INT NOT NULL DEFAULT 1," +
                    "last_updated   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP" +
                    ") ENGINE=InnoDB;");

            statement.executeUpdate("CREATE TABLE IF NOT EXISTS pf_plot (" +
                    "plot_id        BINARY(16) PRIMARY KEY," +
                    "island_id      BINARY(16) NOT NULL," +
                    "owner_uuid     BINARY(16) NOT NULL," +
                    "crop_type      VARCHAR(32) NOT NULL," +
                    "tier           INT NOT NULL DEFAULT 1," +
                    "radius         INT NOT NULL," +
                    "efficiency_mult DECIMAL(5,2) NOT NULL DEFAULT 1.00," +
                    "capacity_per_hour DECIMAL(12,4) NOT NULL DEFAULT 0," +
                    "tiles_weight   DECIMAL(12,4) NOT NULL DEFAULT 0," +
                    "alpha_used     DECIMAL(4,2)  NOT NULL DEFAULT 0.92," +
                    "world          VARCHAR(64) NOT NULL," +
                    "x INT NOT NULL," +
                    "y INT NOT NULL," +
                    "z INT NOT NULL," +
                    "farm_world     VARCHAR(64) NULL," +
                    "farm_x         INT NULL," +
                    "farm_y         INT NULL," +
                    "farm_z         INT NULL," +
                    "home_server    VARCHAR(64) NOT NULL," +
                    "interval_minutes INT NOT NULL DEFAULT 5," +
                    "remainder      DECIMAL(10,6) NOT NULL DEFAULT 0," +
                    "next_at        BIGINT NOT NULL," +
                    "active         TINYINT(1) NOT NULL DEFAULT 1," +
                    "created_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                    "FOREIGN KEY (island_id) REFERENCES pf_island_profile(island_id)" +
                    ") ENGINE=InnoDB;");

            statement.executeUpdate("CREATE TABLE IF NOT EXISTS pf_scan_snapshot (" +
                    "id             BIGINT AUTO_INCREMENT PRIMARY KEY," +
                    "plot_id        BINARY(16) NOT NULL," +
                    "tiles          INT NOT NULL," +
                    "tiles_weight   DECIMAL(12,4) NOT NULL," +
                    "effective_tiles DECIMAL(12,4) NOT NULL," +
                    "capacity_per_hour DECIMAL(12,4) NOT NULL," +
                    "scanner        VARCHAR(36) NOT NULL," +
                    "created_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                    "INDEX (plot_id)," +
                    "FOREIGN KEY (plot_id) REFERENCES pf_plot(plot_id)" +
                    ") ENGINE=InnoDB;");

            statement.executeUpdate("CREATE TABLE IF NOT EXISTS pf_payout (" +
                    "id             BIGINT AUTO_INCREMENT PRIMARY KEY," +
                    "plot_id        BINARY(16) NOT NULL," +
                    "period_start   BIGINT NOT NULL," +
                    "items_given    INT NOT NULL," +
                    "created_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                    "UNIQUE KEY uk_plot_period (plot_id, period_start)," +
                    "INDEX (plot_id)," +
                    "FOREIGN KEY (plot_id) REFERENCES pf_plot(plot_id)" +
                    ") ENGINE=InnoDB;");

            ensurePlotScheduleIndex(statement);
            ensurePlotFarmColumns(statement);
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Failed to initialize database schema", exception);
            throw new IllegalStateException("Unable to initialize database", exception);
        }
    }

    private void ensurePlotScheduleIndex(Statement statement) throws SQLException {
        try {
            statement.executeUpdate("CREATE INDEX idx_plot_home_next ON pf_plot(home_server, next_at);");
        } catch (SQLException exception) {
            if (isDuplicateIndexError(exception)) {
                return;
            }
            throw exception;
        }
    }

    private boolean isDuplicateIndexError(SQLException exception) {
        return exception.getErrorCode() == 1061 && "42000".equals(exception.getSQLState());
    }

    private void ensurePlotFarmColumns(Statement statement) throws SQLException {
        addColumnIfMissing(statement, "ALTER TABLE pf_plot ADD COLUMN farm_world VARCHAR(64) NULL");
        addColumnIfMissing(statement, "ALTER TABLE pf_plot ADD COLUMN farm_x INT NULL");
        addColumnIfMissing(statement, "ALTER TABLE pf_plot ADD COLUMN farm_y INT NULL");
        addColumnIfMissing(statement, "ALTER TABLE pf_plot ADD COLUMN farm_z INT NULL");
    }

    private void addColumnIfMissing(Statement statement, String sql) throws SQLException {
        try {
            statement.executeUpdate(sql);
        } catch (SQLException exception) {
            if (isDuplicateColumnError(exception)) {
                return;
            }
            throw exception;
        }
    }

    private boolean isDuplicateColumnError(SQLException exception) {
        return exception.getErrorCode() == 1060 && "42S21".equals(exception.getSQLState());
    }

    @Override
    public void close() {
        dataSource.close();
    }
}
