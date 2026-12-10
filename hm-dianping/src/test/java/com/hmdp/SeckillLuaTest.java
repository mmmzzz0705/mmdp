package com.hmdp;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import jakarta.annotation.Resource;
import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.RedisConstants.SECKILL_STOCK_KEY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 秒杀 Lua 脚本：原子扣库存 + 一人一单。
 * 用测试专用 stream key，避免污染业务消费队列。
 */
@SpringBootTest
class SeckillLuaTest {

    private static final String STREAM_KEY = "stream.orders.test";
    private static final DefaultRedisScript<Long> SCRIPT;

    static {
        SCRIPT = new DefaultRedisScript<>();
        SCRIPT.setLocation(new ClassPathResource("seckill-test.lua"));
        SCRIPT.setResultType(Long.class);
    }

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    private String voucherId;
    private String stockKey;
    private String orderKey;

    @BeforeEach
    void setUp() {
        voucherId = "t" + UUID.randomUUID().toString().replace("-", "");
        stockKey = SECKILL_STOCK_KEY + voucherId;
        orderKey = "seckill:order:" + voucherId;
        stringRedisTemplate.delete(Arrays.asList(stockKey, orderKey, STREAM_KEY));
        stringRedisTemplate.opsForValue().set(stockKey, "10");
    }

    @AfterEach
    void tearDown() {
        stringRedisTemplate.delete(Arrays.asList(stockKey, orderKey, STREAM_KEY));
    }

    private Long seckill(String userId) {
        return stringRedisTemplate.execute(SCRIPT, Collections.emptyList(),
                voucherId, userId, "order-" + userId);
    }

    @Test
    void concurrentSeckillNeverOversells() throws InterruptedException {
        int threads = 30;
        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        ConcurrentLinkedQueue<Long> results = new ConcurrentLinkedQueue<>();

        for (int i = 0; i < threads; i++) {
            final String userId = "u" + i;
            pool.submit(() -> {
                try {
                    start.await();
                    results.add(seckill(userId));
                } catch (Exception e) {
                    results.add(-1L);
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        assertTrue(done.await(20, TimeUnit.SECONDS), "并发请求应全部完成");
        pool.shutdownNow();

        assertEquals(10, Collections.frequency(results, 0L), "只允许 10 人抢到");
        assertEquals(20, Collections.frequency(results, 1L), "其余应返回库存不足");
        assertEquals(0, Collections.frequency(results, 2L));
        assertEquals("0", stringRedisTemplate.opsForValue().get(stockKey), "库存不能为负");
        assertEquals(10L, stringRedisTemplate.opsForSet().size(orderKey), "下单用户集合应为 10");
    }

    @Test
    void hundredConcurrentRequestsNeverOversell() throws InterruptedException {
        // 覆盖 @BeforeEach 的 10，压测 100 并发抢 20 件
        stringRedisTemplate.opsForValue().set(stockKey, "20");
        int threads = 100;
        ExecutorService pool = Executors.newFixedThreadPool(20);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        ConcurrentLinkedQueue<Long> results = new ConcurrentLinkedQueue<>();

        long begin = System.nanoTime();
        for (int i = 0; i < threads; i++) {
            final String userId = "burst-" + i;
            pool.submit(() -> {
                try {
                    start.await();
                    results.add(seckill(userId));
                } catch (Exception e) {
                    results.add(-1L);
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        assertTrue(done.await(30, TimeUnit.SECONDS));
        pool.shutdownNow();
        long elapsedMs = (System.nanoTime() - begin) / 1_000_000;

        assertEquals(20, Collections.frequency(results, 0L), "只能 20 人抢到");
        assertEquals(80, Collections.frequency(results, 1L), "其余 80 人应库存不足");
        assertEquals(0, Collections.frequency(results, -1L), "不应有请求异常");
        assertEquals("0", stringRedisTemplate.opsForValue().get(stockKey));
        assertEquals(20L, stringRedisTemplate.opsForSet().size(orderKey));
        System.out.println("[压测] 100 并发 / 库存 20 / 成功 20 / 超卖 0 / 耗时 " + elapsedMs + " ms");
    }

    @Test
    void sameUserCannotSeckillTwice() {
        assertEquals(Long.valueOf(0L), seckill("same-user"));
        assertEquals(Long.valueOf(2L), seckill("same-user"), "重复下单应返回 2");
        assertEquals("9", stringRedisTemplate.opsForValue().get(stockKey), "重复下单不能再扣库存");
    }
}
