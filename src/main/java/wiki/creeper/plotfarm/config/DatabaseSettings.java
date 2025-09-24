package wiki.creeper.plotfarm.config;

import java.util.Objects;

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

    private DatabaseSettings(
            String host,
            int port,
            String database,
            String username,
            String password,
            boolean useSsl,
            int maxPoolSize
    ) {
        this.host = host;
        this.port = port;
        this.database = database;
        this.username = username;
        this.password = password;
        this.useSsl = useSsl;
        this.maxPoolSize = maxPoolSize;
    }

    public static DatabaseSettings fromConfig(FileConfiguration configuration) {
        ConfigurationSection section = configuration.getConfigurationSection("mysql");
        if (section == null) {
            throw new IllegalStateException("mysql section missing in config.yml");
        }
        return new DatabaseSettings(
                section.getString("host", "127.0.0.1"),
                section.getInt("port", 3306),
                section.getString("database", "plotfarm"),
                section.getString("username", "root"),
                section.getString("password", ""),
                section.getBoolean("use_ssl", false),
                Math.max(2, section.getInt("max_pool_size", 10))
        );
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
                '}';
    }
}
