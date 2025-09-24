package wiki.creeper.plotfarm.storage;

import java.io.Closeable;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

import redis.clients.jedis.DefaultJedisClientConfig;
import redis.clients.jedis.HostAndPort;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.exceptions.JedisException;

import wiki.creeper.plotfarm.config.RedisSettings;

public final class RedisManager implements Closeable {
    private final Logger logger;
    private final RedisSettings settings;
    private boolean enabled;

    public RedisManager(RedisSettings settings, Logger logger) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.logger = logger;
    }

    public void initialize() {
        if (!settings.enabled()) {
            logger.info("Redis disabled in configuration; continuing without cache/locking.");
            return;
        }
        try (Jedis jedis = createClient()) {
            jedis.ping();
            enabled = true;
        } catch (JedisException ex) {
            logger.log(Level.SEVERE, "Failed to connect to Redis", ex);
            throw new IllegalStateException("Redis connection failed", ex);
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Optional<Jedis> borrow() {
        if (!enabled) {
            return Optional.empty();
        }
        try {
            return Optional.of(createClient());
        } catch (Exception exception) {
            logger.log(Level.FINEST, "Failed to open redis connection", exception);
            return Optional.empty();
        }
    }

    private Jedis createClient() {
        DefaultJedisClientConfig.Builder builder = DefaultJedisClientConfig.builder()
                .connectionTimeoutMillis(settings.timeout())
                .socketTimeoutMillis(settings.timeout())
                .database(settings.database())
                .ssl(settings.ssl());
        if (settings.username() != null && !settings.username().isEmpty()) {
            builder.user(settings.username());
        }
        if (settings.password() != null && !settings.password().isEmpty()) {
            builder.password(settings.password());
        }
        DefaultJedisClientConfig config = builder.build();
        return new Jedis(new HostAndPort(settings.host(), settings.port()), config);
    }

    @Override
    public void close() {
        // Nothing to close; connections are per-borrow.
        enabled = false;
    }
}
