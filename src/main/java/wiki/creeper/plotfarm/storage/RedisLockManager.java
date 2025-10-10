package wiki.creeper.plotfarm.storage;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

import io.lettuce.core.ScriptOutputType;
import io.lettuce.core.SetArgs;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;

public final class RedisLockManager {

    private static final String RELEASE_LUA =
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end";

    private final RedisManager redisManager;
    private final Logger logger;

    public RedisLockManager(RedisManager redisManager, Logger logger) {
        this.redisManager = redisManager;
        this.logger = logger;
    }

    public Optional<RedisLockToken> tryAcquire(String key, Duration ttl) {
        if (!redisManager.isEnabled()) {
            return Optional.of(new RedisLockToken(key, "no-redis", ttl.toMillis(), false));
        }
        Optional<StatefulRedisConnection<String, String>> optional = redisManager.borrow();
        if (optional.isEmpty()) {
            return Optional.empty();
        }
        try (StatefulRedisConnection<String, String> connection = optional.get()) {
            RedisCommands<String, String> commands = connection.sync();
            String value = UUID.randomUUID().toString();
            SetArgs args = SetArgs.Builder.nx().px(ttl.toMillis());
            String ok = commands.set(key, value, args);
            if ("OK".equalsIgnoreCase(ok)) {
                return Optional.of(new RedisLockToken(key, value, ttl.toMillis(), true));
            }
        } catch (Exception exception) {
            logger.log(Level.WARNING, "Failed to acquire redis lock for key " + key, exception);
        }
        return Optional.empty();
    }

    public void release(RedisLockToken token) {
        if (token == null || !token.usingRedis()) {
            return;
        }
        Optional<StatefulRedisConnection<String, String>> optional = redisManager.borrow();
        if (optional.isEmpty()) {
            return;
        }
        try (StatefulRedisConnection<String, String> connection = optional.get()) {
            RedisCommands<String, String> commands = connection.sync();
            commands.eval(RELEASE_LUA, ScriptOutputType.INTEGER, new String[]{token.key()}, new String[]{token.value()});
        } catch (Exception exception) {
            logger.log(Level.WARNING, "Failed to release redis lock for key " + token.key(), exception);
        }
    }

    public record RedisLockToken(String key, String value, long ttlMs, boolean usingRedis) {
    }
}
