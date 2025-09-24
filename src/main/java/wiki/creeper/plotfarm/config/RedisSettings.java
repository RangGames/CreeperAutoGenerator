package wiki.creeper.plotfarm.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

public final class RedisSettings {
    private final boolean enabled;
    private final String host;
    private final int port;
    private final String username;
    private final String password;
    private final int database;
    private final boolean ssl;
    private final int timeout;

    private RedisSettings(
            boolean enabled,
            String host,
            int port,
            String username,
            String password,
            int database,
            boolean ssl,
            int timeout
    ) {
        this.enabled = enabled;
        this.host = host;
        this.port = port;
        this.username = username;
        this.password = password;
        this.database = database;
        this.ssl = ssl;
        this.timeout = timeout;
    }

    public static RedisSettings fromConfig(FileConfiguration configuration) {
        ConfigurationSection section = configuration.getConfigurationSection("redis");
        if (section == null) {
            return disabled();
        }
        boolean enabled = section.getBoolean("enabled", true);
        if (!enabled) {
            return disabled();
        }
        return new RedisSettings(
                true,
                section.getString("host", "127.0.0.1"),
                section.getInt("port", 6379),
                section.getString("username", null),
                section.getString("password", null),
                section.getInt("database", 0),
                section.getBoolean("ssl", false),
                section.getInt("timeout", 2000)
        );
    }

    public static RedisSettings disabled() {
        return new RedisSettings(false, "", 0, null, null, 0, false, 0);
    }

    public boolean enabled() {
        return enabled;
    }

    public String host() {
        return host;
    }

    public int port() {
        return port;
    }

    public String username() {
        return username;
    }

    public String password() {
        return password;
    }

    public int database() {
        return database;
    }

    public boolean ssl() {
        return ssl;
    }

    public int timeout() {
        return timeout;
    }
}
