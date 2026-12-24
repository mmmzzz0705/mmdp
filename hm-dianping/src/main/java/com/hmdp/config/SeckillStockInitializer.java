package com.hmdp.config;

import com.hmdp.entity.SeckillVoucher;
import com.hmdp.entity.Voucher;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.RedisConstants.SECKILL_STOCK_KEY;

/**
 * 启动时把 DB 中在售秒杀券的库存同步到 Redis（SET NX，不覆盖已有值）。
 * 解决新环境/容器首次导入 SQL 后 Redis 没有 seckill:stock:* key，Lua 一律判定售罄的问题。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeckillStockInitializer implements ApplicationRunner {

    private final IVoucherService voucherService;
    private final ISeckillVoucherService seckillVoucherService;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public void run(ApplicationArguments args) {
        var vouchers = voucherService.lambdaQuery()
                .eq(Voucher::getType, 1)
                .eq(Voucher::getStatus, 1)
                .list();
        int initialized = 0;
        for (Voucher voucher : vouchers) {
            SeckillVoucher seckill = seckillVoucherService.getById(voucher.getId());
            if (seckill == null || seckill.getStock() == null) {
                continue;
            }
            String key = SECKILL_STOCK_KEY + voucher.getId();
            long ttlSeconds = ttlSeconds(seckill.getEndTime());
            Boolean ok = stringRedisTemplate.opsForValue()
                    .setIfAbsent(key, seckill.getStock().toString(), ttlSeconds, TimeUnit.SECONDS);
            if (Boolean.TRUE.equals(ok)) {
                initialized++;
            }
        }
        if (initialized > 0) {
            log.info("秒杀库存初始化完成，新写入 {} 个 key", initialized);
        }
    }

    private long ttlSeconds(LocalDateTime endTime) {
        if (endTime == null) {
            return 30L * 24 * 3600;
        }
        long seconds = Duration.between(LocalDateTime.now(), endTime).plusDays(7).getSeconds();
        return Math.max(3600, seconds);
    }
}
