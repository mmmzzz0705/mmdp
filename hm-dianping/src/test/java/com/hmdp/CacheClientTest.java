package com.hmdp;

import cn.hutool.json.JSONUtil;
import com.hmdp.entity.Shop;
import com.hmdp.utils.CacheClient;
import com.hmdp.utils.RedisData;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import jakarta.annotation.Resource;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static com.hmdp.utils.RedisConstants.CACHE_SHOP_KEY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 缓存三件套回归：穿透缓存空值、逻辑过期命中不查库、过期后异步重建。
 */
@SpringBootTest
class CacheClientTest {

    @Resource
    private CacheClient cacheClient;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Test
    void passThroughCachesNullAndAvoidsSecondDbHit() {
        String id = "test-" + UUID.randomUUID();
        String key = CACHE_SHOP_KEY + id;
        stringRedisTemplate.delete(key);
        AtomicInteger dbCalls = new AtomicInteger();

        assertNull(cacheClient.queryWithPassThrough(CACHE_SHOP_KEY, id, Shop.class,
                k -> {
                    dbCalls.incrementAndGet();
                    return null;
                }, 1L, TimeUnit.MINUTES));
        assertNull(cacheClient.queryWithPassThrough(CACHE_SHOP_KEY, id, Shop.class,
                k -> {
                    dbCalls.incrementAndGet();
                    return null;
                }, 1L, TimeUnit.MINUTES));

        assertEquals(1, dbCalls.get(), "数据库只应被调用一次");
        assertEquals("", stringRedisTemplate.opsForValue().get(key), "空值应写入 Redis 防穿透");
        stringRedisTemplate.delete(key);
    }

    @Test
    void logicalExpireRebuildsInBackground() throws InterruptedException {
        String id = "test-" + UUID.randomUUID();
        String key = CACHE_SHOP_KEY + id;
        Shop oldShop = new Shop();
        oldShop.setId(999L);
        oldShop.setName("旧店铺");
        cacheClient.setWithLogicalExpire(key, oldShop, 30L, TimeUnit.MINUTES);

        AtomicInteger dbCalls = new AtomicInteger();
        Shop fresh = cacheClient.queryWithLogicalExpire(CACHE_SHOP_KEY, id, Shop.class,
                k -> {
                    dbCalls.incrementAndGet();
                    Shop s = new Shop();
                    s.setId(999L);
                    s.setName("重建后");
                    return s;
                }, 30L, TimeUnit.MINUTES);
        assertEquals("旧店铺", fresh.getName());
        assertEquals(0, dbCalls.get(), "逻辑未过期时不应查库");

        RedisData expired = new RedisData();
        expired.setData(oldShop);
        expired.setExpireTime(LocalDateTime.now().minusMinutes(1));
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(expired), 30, TimeUnit.MINUTES);

        Shop stale = cacheClient.queryWithLogicalExpire(CACHE_SHOP_KEY, id, Shop.class,
                k -> {
                    dbCalls.incrementAndGet();
                    Shop s = new Shop();
                    s.setId(999L);
                    s.setName("重建后");
                    return s;
                }, 30L, TimeUnit.MINUTES);
        assertEquals("旧店铺", stale.getName(), "过期时先返回旧值，不阻塞请求");

        for (int i = 0; i < 60; i++) {
            String cached = stringRedisTemplate.opsForValue().get(key);
            if (cached != null && cached.contains("重建后")) {
                break;
            }
            Thread.sleep(50);
        }
        assertEquals(1, dbCalls.get(), "应触发一次后台重建");

        Shop rebuilt = cacheClient.queryWithLogicalExpire(CACHE_SHOP_KEY, id, Shop.class,
                k -> null, 30L, TimeUnit.MINUTES);
        assertEquals("重建后", rebuilt.getName(), "重建后缓存应刷新");
        stringRedisTemplate.delete(key);
    }

    @Test
    void logicalExpireMissFallsBackToDb() {
        String id = "test-" + UUID.randomUUID();
        String key = CACHE_SHOP_KEY + id;
        stringRedisTemplate.delete(key);

        Shop fromDb = new Shop();
        fromDb.setId(1001L);
        fromDb.setName("回源店铺");
        Shop result = cacheClient.queryWithLogicalExpire(CACHE_SHOP_KEY, id, Shop.class,
                k -> fromDb, 30L, TimeUnit.MINUTES);

        assertNotNull(result, "缓存缺失时必须回源，不能让详情页误报店铺不存在");
        assertEquals("回源店铺", result.getName());
        assertNotNull(stringRedisTemplate.opsForValue().get(key), "回源后应重建逻辑过期缓存");
        stringRedisTemplate.delete(key);
    }
}
