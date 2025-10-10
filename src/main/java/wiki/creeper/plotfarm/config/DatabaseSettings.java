package wiki.creeper.plotfarm.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

public final class DatabaseSettings {
    private final String host;
    private final int port;
    private final String database;
    private final String username;
    private final String password;
    private final boolean useSsl;
    private final int maxPoolSize;
    private final int maxLifetimeSeconds;
    private final int keepaliveTimeSeconds;
    private final int idleTimeoutSeconds;
    private final int connectionTimeoutMillis;
    private final int validationTimeoutMillis;

    private DatabaseSettings(
            String host,
            int port,
            String database,
            String username,
            String password,
            boolean useSsl,
            int maxPoolSize,
            int maxLifetimeSeconds,
            int keepaliveTimeSeconds,
            int idleTimeoutSeconds,
            int connectionTimeoutMillis,
            int validationTimeoutMillis
    ) {
        this.host = host;
        this.port = port;
        this.database = database;
        this.username = username;
        this.password = password;
        this.useSsl = useSsl;
        this.maxPoolSize = maxPoolSize;
        this.maxLifetimeSeconds = maxLifetimeSeconds;
        this.keepaliveTimeSeconds = keepaliveTimeSeconds;
        this.idleTimeoutSeconds = idleTimeoutSeconds;
        this.connectionTimeoutMillis = connectionTimeoutMillis;
        this.validationTimeoutMillis = validationTimeoutMillis;
    }

    public static DatabaseSettings fromConfig(FileConfiguration configuration) {
        ConfigurationSection section = configuration.getConfigurationSection("mysql");
        if (section == null) {
            throw new IllegalStateException("mysql section missing in config.yml");
        }
        int configuredLifetime = section.getInt("max_lifetime_seconds", 55);
        int sanitizedLifetime = Math.max(30, configuredLifetime);
        int sanitizedKeepalive = sanitizeKeepalive(section.getInt("keepalive_time_seconds", 30), sanitizedLifetime);
        int idleTimeout = sanitizeIdleTimeout(section.getInt("idle_timeout_seconds", 40), sanitizedLifetime);
        return new DatabaseSettings(
                section.getString("host", "127.0.0.1"),
                section.getInt("port", 3306),
                section.getString("database", "plotfarm"),
                section.getString("username", "root"),
                section.getString("password", ""),
                section.getBoolean("use_ssl", false),
                Math.max(2, section.getInt("max_pool_size", 10)),
                sanitizedLifetime,
                sanitizedKeepalive,
                idleTimeout,
                sanitizeConnectionTimeout(section.getInt("connection_timeout_millis", 10000)),
                sanitizeValidationTimeout(section.getInt("validation_timeout_millis", 5000))
        );
    }

    private static int sanitizeKeepalive(int keepaliveSeconds, int lifetimeSeconds) {
        int lifetime = Math.max(30, lifetimeSeconds);
        int keepalive = Math.max(0, keepaliveSeconds);
        if (keepalive == 0) {
            return 0;
        }
        if (keepalive >= lifetime) {
            return Math.max(0, lifetime - 5);
        }
        return keepalive;
    }

    private static int sanitizeIdleTimeout(int idleTimeoutSeconds, int lifetimeSeconds) {
        int lifetime = Math.max(30, lifetimeSeconds);
        int idleTimeout = Math.max(10, idleTimeoutSeconds);
        if (idleTimeout >= lifetime) {
            return Math.max(10, lifetime - 5);
        }
        return idleTimeout;
    }

    private static int sanitizeConnectionTimeout(int timeoutMillis) {
        return Math.max(1000, timeoutMillis);
    }

    private static int sanitizeValidationTimeout(int timeoutMillis) {
        return Math.max(1000, timeoutMillis);
    }

    public String host() {
        return host;
    }

    public int port() {
        return port;
    }

    public String database() {
        return database;
    }

    public String username() {
        return username;
    }

    public String password() {
        return password;
    }

    public boolean useSsl() {
        return useSsl;
    }

    public int maxPoolSize() {
        return maxPoolSize;
    }

    public long maxLifetimeMillis() {
        return maxLifetimeSeconds * 1000L;
    }

    public long keepaliveTimeMillis() {
        return keepaliveTimeSeconds * 1000L;
    }

    public long idleTimeoutMillis() {
        return idleTimeoutSeconds * 1000L;
    }

    public long connectionTimeoutMillis() {
        return connectionTimeoutMillis;
    }

    public long validationTimeoutMillis() {
        return validationTimeoutMillis;
    }

    public String jdbcUrl() {
        String ssl = useSsl ? "?useSSL=true&verifyServerCertificate=false" : "?useSSL=false";
        return "jdbc:mysql://" + host + ':' + port + '/' + database + ssl + "&characterEncoding=utf8&serverTimezone=UTC";
    }

    @Override
    public String toString() {
        return "DatabaseSettings{" +
                "host='" + host + '\'' +
                ", port=" + port +
                ", database='" + database + '\'' +
                ", username='" + username + '\'' +
                ", useSsl=" + useSsl +
                ", maxPoolSize=" + maxPoolSize +
                ", maxLifetimeSeconds=" + maxLifetimeSeconds +
                ", keepaliveTimeSeconds=" + keepaliveTimeSeconds +
                ", idleTimeoutSeconds=" + idleTimeoutSeconds +
                ", connectionTimeoutMillis=" + connectionTimeoutMillis +
                ", validationTimeoutMillis=" + validationTimeoutMillis +
                '}';
    }
}
