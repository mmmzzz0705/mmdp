package com.hmdp.utils;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static com.hmdp.utils.RedisConstants.*;

/**
 * 缓存工具：穿透（空值）、击穿（互斥锁 / 逻辑过期）三种策略。
 * 锁带 owner 标识并用 Lua 校验后释放，避免误删他人锁；重试有上限，不递归。
 */
@Slf4j
@Component
public class CacheClient {

    private final StringRedisTemplate stringRedisTemplate;

    public CacheClient(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    private static final ExecutorService CACHE_REBUILD_EXECUTOR = Executors.newFixedThreadPool(10);
    private static final int MAX_MUTEX_RETRY = 10;
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT;

    static {
        UNLOCK_SCRIPT = new DefaultRedisScript<>();
        UNLOCK_SCRIPT.setLocation(new ClassPathResource("unlock.lua"));
        UNLOCK_SCRIPT.setResultType(Long.class);
    }

    public void set(String key, Object value, Long time, TimeUnit unit) {
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(value), time, unit);
    }

    public void setWithLogicalExpire(String key, Object value, Long time, TimeUnit unit) {
        RedisData redisData = new RedisData();
        redisData.setData(value);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(unit.toSeconds(time)));
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(redisData), time, unit);
    }

    /** 缓存穿透：空值占位，key 全程使用 keyPrefix + id */
    public <R, ID> R queryWithPassThrough(String keyPrefix, ID id, Class<R> type,
                                          Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        String key = keyPrefix + id;
        String json = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isNotBlank(json)) {
            return JSONUtil.toBean(json, type);
        }
        if (json != null) {
            return null;
        }
        R r = dbFallback.apply(id);
        if (r == null) {
            stringRedisTemplate.opsForValue().set(key, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
            return null;
        }
        this.set(key, r, time, unit);
        return r;
    }

    /** 缓存击穿（互斥锁）：缓存缺失时加锁回源，只有持锁线程才释放锁 */
    public <R, ID> R queryWithMutex(String keyPrefix, ID id, Class<R> type,
                                    Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        String key = keyPrefix + id;
        String json = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isNotBlank(json)) {
            return JSONUtil.toBean(json, type);
        }
        if (json != null) {
            return null;
        }
        String lockKey = LOCK_SHOP_KEY + id;
        for (int i = 0; i < MAX_MUTEX_RETRY; i++) {
            String owner = tryLock(lockKey);
            if (owner == null) {
                sleepQuietly(50);
                continue;
            }
            try {
                // 双重检查，避免等待期间其他线程已重建
                String cached = stringRedisTemplate.opsForValue().get(key);
                if (StrUtil.isNotBlank(cached)) {
                    return JSONUtil.toBean(cached, type);
                }
                if (cached != null) {
                    return null;
                }
                R r = dbFallback.apply(id);
                if (r == null) {
                    stringRedisTemplate.opsForValue().set(key, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
                    return null;
                }
                this.set(key, r, time, unit);
                return r;
            } finally {
                unLock(lockKey, owner);
            }
        }
        log.warn("缓存锁竞争超时，直接回源：{}", key);
        return dbFallback.apply(id);
    }

    /**
     * 缓存击穿（逻辑过期）：未预热或缓存被删时回源重建，
     * 避免"删缓存后详情页永久 404"；重建查不到数据时不写脏缓存。
     */
    public <R, ID> R queryWithLogicalExpire(String keyPrefix, ID id, Class<R> type,
                                            Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        String key = keyPrefix + id;
        String json = stringRedisTemplate.opsForValue().get(key);
        if (json == null) {
            return loadWithLogicalExpire(key, id, type, dbFallback, time, unit);
        }
        if (StrUtil.isBlank(json)) {
            return null;
        }
        RedisData redisData = JSONUtil.toBean(json, RedisData.class);
        if (redisData == null || redisData.getData() == null || redisData.getExpireTime() == null) {
            stringRedisTemplate.delete(key);
            return loadWithLogicalExpire(key, id, type, dbFallback, time, unit);
        }
        R r = JSONUtil.toBean((JSONObject) redisData.getData(), type);
        if (redisData.getExpireTime().isAfter(LocalDateTime.now())) {
            return r;
        }
        // 已过期：获取锁的线程异步重建，其余线程先返回旧值
        String lockKey = LOCK_SHOP_KEY + id;
        String owner = tryLock(lockKey);
        if (owner != null) {
            CACHE_REBUILD_EXECUTOR.submit(() -> {
                try {
                    R fresh = dbFallback.apply(id);
                    if (fresh == null) {
                        stringRedisTemplate.delete(key);
                    } else {
                        this.setWithLogicalExpire(key, fresh, time, unit);
                    }
                } catch (Exception e) {
                    log.error("缓存重建失败：{}", key, e);
                } finally {
                    unLock(lockKey, owner);
                }
            });
        }
        return r;
    }

    private <R, ID> R loadWithLogicalExpire(String key, ID id, Class<R> type,
                                            Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        String lockKey = LOCK_SHOP_KEY + id;
        for (int i = 0; i < MAX_MUTEX_RETRY; i++) {
            String owner = tryLock(lockKey);
            if (owner == null) {
                sleepQuietly(50);
                continue;
            }
            try {
                String cached = stringRedisTemplate.opsForValue().get(key);
                if (cached != null) {
                    if (StrUtil.isBlank(cached)) {
                        return null;
                    }
                    RedisData data = JSONUtil.toBean(cached, RedisData.class);
                    if (data != null && data.getData() != null && data.getExpireTime() != null) {
                        return JSONUtil.toBean((JSONObject) data.getData(), type);
                    }
                }
                R r = dbFallback.apply(id);
                if (r == null) {
                    stringRedisTemplate.opsForValue().set(key, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
                    return null;
                }
                this.setWithLogicalExpire(key, r, time, unit);
                return r;
            } finally {
                unLock(lockKey, owner);
            }
        }
        log.warn("逻辑过期缓存锁竞争超时，直接回源：{}", key);
        return dbFallback.apply(id);
    }

    /** 返回 owner 表示持锁成功，null 表示未拿到锁 */
    private String tryLock(String key) {
        String owner = UUID.randomUUID().toString();
        Boolean success = stringRedisTemplate.opsForValue()
                .setIfAbsent(key, owner, LOCK_SHOP_TTL, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(success) ? owner : null;
    }

    private void unLock(String key, String owner) {
        stringRedisTemplate.execute(UNLOCK_SCRIPT, Collections.singletonList(key), owner);
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
