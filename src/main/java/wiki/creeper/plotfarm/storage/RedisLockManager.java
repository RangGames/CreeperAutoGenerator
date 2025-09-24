package wiki.creeper.plotfarm.storage;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

import redis.clients.jedis.Jedis;
import redis.clients.jedis.params.SetParams;

public final class RedisLockManager {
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
        Optional<Jedis> optional = redisManager.borrow();
        if (optional.isEmpty()) {
            return Optional.empty();
        }
        try (Jedis jedis = optional.get()) {
            String value = UUID.randomUUID().toString();
            SetParams params = new SetParams();
            params.nx();
            params.px(ttl.toMillis());
            String ok = jedis.set(key, value, params);
            if ("OK".equalsIgnoreCase(ok)) {
                return Optional.of(new RedisLockToken(key, value, ttl.toMillis(), true));
            }
        } catch (Exception exception) {
            logger.log(Level.WARNING, "Failed to acquire redis lock for key " + key, exception);
        }
        return Optional.empty();
    }

    public void release(RedisLockToken token) {
        if (token == null || token.usingRedis() == false) {
            return;
        }
        Optional<Jedis> optional = redisManager.borrow();
        if (optional.isEmpty()) {
            return;
        }
        try (Jedis jedis = optional.get()) {
            String lua = "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end";
            jedis.eval(lua, 1, token.key(), token.value());
        } catch (Exception exception) {
            logger.log(Level.WARNING, "Failed to release redis lock for key " + token.key(), exception);
        }
    }

    public record RedisLockToken(String key, String value, long ttlMs, boolean usingRedis) {
    }
}
