package wiki.creeper.plotfarm.storage;

import java.io.Closeable;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisException;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.StatefulRedisConnection;

import wiki.creeper.plotfarm.config.RedisSettings;

public final class RedisManager implements Closeable {

    private final Logger logger;
    private final RedisSettings settings;
    private RedisClient client;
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
        RedisURI.Builder uriBuilder = RedisURI.builder()
                .withHost(settings.host())
                .withPort(settings.port())
                .withDatabase(settings.database())
                .withTimeout(Duration.ofMillis(settings.timeout()));
        if (settings.ssl()) {
            uriBuilder.withSsl(true);
        }
        if (settings.username() != null && !settings.username().isEmpty()) {
            char[] password = settings.password() != null ? settings.password().toCharArray() : new char[0];
            uriBuilder.withAuthentication(settings.username(), password);
        } else if (settings.password() != null && !settings.password().isEmpty()) {
            uriBuilder.withPassword(settings.password().toCharArray());
        }
        RedisURI redisURI = uriBuilder.build();
        client = RedisClient.create(redisURI);
        try (StatefulRedisConnection<String, String> connection = client.connect()) {
            connection.sync().ping();
            enabled = true;
        } catch (RedisException exception) {
            logger.log(Level.SEVERE, "Failed to connect to Redis", exception);
            shutdownClient();
            throw new IllegalStateException("Redis connection failed", exception);
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Optional<StatefulRedisConnection<String, String>> borrow() {
        if (!enabled || client == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(client.connect());
        } catch (Exception exception) {
            logger.log(Level.FINEST, "Failed to open redis connection", exception);
            return Optional.empty();
        }
    }

    private void shutdownClient() {
        if (client != null) {
            try {
                client.shutdown();
            } catch (Exception exception) {
                logger.log(Level.FINEST, "Failed to shutdown redis client gracefully", exception);
            } finally {
                client = null;
            }
        }
    }

    @Override
    public void close() {
        enabled = false;
        shutdownClient();
    }
}
