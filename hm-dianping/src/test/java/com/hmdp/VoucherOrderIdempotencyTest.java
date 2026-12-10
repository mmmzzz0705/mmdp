package com.hmdp;

import com.hmdp.entity.SeckillVoucher;
import com.hmdp.entity.User;
import com.hmdp.entity.Voucher;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IUserService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.service.IVoucherService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import jakarta.annotation.Resource;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 异步下单链路的幂等回归：同一用户重复消费同一张券的消息，数据库只保留一单且只扣一次库存。
 */
@SpringBootTest
class VoucherOrderIdempotencyTest {

    @Resource
    private IUserService userService;

    @Resource
    private IVoucherService voucherService;

    @Resource
    private ISeckillVoucherService seckillVoucherService;

    @Resource
    private IVoucherOrderService voucherOrderService;

    @Test
    void duplicateStreamMessageCreatesOnlyOneOrder() {
        User user = new User().setNickName("test-" + UUID.randomUUID().toString().substring(0, 8));
        userService.save(user);

        Voucher voucher = new Voucher()
                .setShopId(1L)
                .setTitle("幂等测试秒杀券")
                .setPayValue(1L)
                .setActualValue(100L)
                .setType(1)
                .setStatus(1);
        voucherService.save(voucher);

        SeckillVoucher seckill = new SeckillVoucher()
                .setVoucherId(voucher.getId())
                .setStock(5)
                .setBeginTime(LocalDateTime.now().minusDays(1))
                .setEndTime(LocalDateTime.now().plusDays(1));
        seckillVoucherService.save(seckill);

        try {
            long baseId = System.nanoTime();
            VoucherOrder first = new VoucherOrder()
                    .setId(baseId)
                    .setUserId(user.getId())
                    .setVoucherId(voucher.getId());
            VoucherOrder duplicate = new VoucherOrder()
                    .setId(baseId + 1)
                    .setUserId(user.getId())
                    .setVoucherId(voucher.getId());

            voucherOrderService.createVoucherOrder(first);
            voucherOrderService.createVoucherOrder(duplicate);

            Long count = voucherOrderService.lambdaQuery()
                    .eq(VoucherOrder::getUserId, user.getId())
                    .eq(VoucherOrder::getVoucherId, voucher.getId())
                    .count();
            assertEquals(1L, count, "重复消息只能落一单");

            SeckillVoucher after = seckillVoucherService.getById(voucher.getId());
            assertEquals(4, after.getStock(), "库存只能扣一次");
        } finally {
            voucherOrderService.lambdaUpdate()
                    .eq(VoucherOrder::getUserId, user.getId())
                    .eq(VoucherOrder::getVoucherId, voucher.getId())
                    .remove();
            seckillVoucherService.removeById(voucher.getId());
            voucherService.removeById(voucher.getId());
            userService.removeById(user.getId());
        }
    }
}
