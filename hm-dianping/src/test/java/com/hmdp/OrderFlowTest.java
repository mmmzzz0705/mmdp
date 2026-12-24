package com.hmdp;

import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.dto.VoucherOrderVO;
import com.hmdp.entity.SeckillVoucher;
import com.hmdp.entity.User;
import com.hmdp.entity.Voucher;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IUserService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.service.IVoucherService;
import com.hmdp.utils.UserHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import jakarta.annotation.Resource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 券包闭环回归：普通券购买 -> 我的券包可见 -> 核销 -> 不可重复核销；秒杀券退款回补库存；越权访问被拒。
 */
@SpringBootTest
class OrderFlowTest {

    @Resource
    private IVoucherOrderService orderService;

    @Resource
    private IVoucherService voucherService;

    @Resource
    private ISeckillVoucherService seckillVoucherService;

    @Resource
    private IUserService userService;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    private User userA;
    private User userB;
    private Voucher normalVoucher;
    private Voucher seckillVoucher;
    private String stockKey;

    @AfterEach
    void cleanup() {
        UserHolder.removeUser();
        for (User u : new User[]{userA, userB}) {
            if (u != null) {
                orderService.lambdaUpdate().eq(VoucherOrder::getUserId, u.getId()).remove();
                userService.removeById(u.getId());
            }
        }
        for (Voucher v : new Voucher[]{normalVoucher, seckillVoucher}) {
            if (v != null) {
                orderService.lambdaUpdate().eq(VoucherOrder::getVoucherId, v.getId()).remove();
                seckillVoucherService.removeById(v.getId());
                voucherService.removeById(v.getId());
            }
        }
        if (stockKey != null) {
            stringRedisTemplate.delete(stockKey);
        }
    }

    private User newUser(String prefix) {
        User u = new User().setNickName(prefix + "-" + UUID.randomUUID().toString().substring(0, 6)).setRole(0);
        userService.save(u);
        return u;
    }

    private void loginAs(User u) {
        UserDTO dto = new UserDTO();
        dto.setId(u.getId());
        dto.setNickName(u.getNickName());
        dto.setRole(u.getRole());
        UserHolder.saveUser(dto);
    }

    @Test
    @SuppressWarnings("unchecked")
    void buyUseAndOwnership() {
        userA = newUser("orderA");
        userB = newUser("orderB");
        normalVoucher = new Voucher().setShopId(1L).setTitle("普通测试券")
                .setPayValue(100L).setActualValue(200L).setType(0).setStatus(1);
        voucherService.save(normalVoucher);

        loginAs(userA);
        Result bought = orderService.buyVoucher(normalVoucher.getId());
        assertTrue(Boolean.TRUE.equals(bought.getSuccess()), String.valueOf(bought.getErrorMsg()));
        Long orderId = Long.valueOf(String.valueOf(bought.getData()));
        assertNotNull(orderId);

        // 同一张券不能重复购买
        assertFalse(Boolean.TRUE.equals(orderService.buyVoucher(normalVoucher.getId()).getSuccess()));

        List<VoucherOrderVO> mine = (List<VoucherOrderVO>) orderService.queryMyOrders(1, 10, null).getData();
        assertEquals(1, mine.size());
        assertEquals(2, mine.get(0).getStatus(), "购买后应为已支付/待使用");
        assertNotNull(mine.get(0).getRedeemCode());
        assertEquals("普通测试券", mine.get(0).getTitle());

        // 他人不能查看/核销
        loginAs(userB);
        assertFalse(Boolean.TRUE.equals(orderService.getOrderDetail(orderId).getSuccess()));
        assertFalse(Boolean.TRUE.equals(orderService.useOrder(orderId).getSuccess()));

        // 本人核销
        loginAs(userA);
        assertTrue(Boolean.TRUE.equals(orderService.useOrder(orderId).getSuccess()));
        assertFalse(Boolean.TRUE.equals(orderService.useOrder(orderId).getSuccess()), "已核销不可重复核销");
        assertFalse(Boolean.TRUE.equals(orderService.cancelOrder(orderId).getSuccess()), "已核销不可退款");
        assertEquals(3, orderService.getById(orderId).getStatus());
    }

    @Test
    void refundSeckillVoucherRestoresStock() {
        userA = newUser("refundA");
        seckillVoucher = new Voucher().setShopId(1L).setTitle("秒杀测试券")
                .setPayValue(100L).setActualValue(500L).setType(1).setStatus(1);
        voucherService.save(seckillVoucher);
        seckillVoucherService.save(new SeckillVoucher()
                .setVoucherId(seckillVoucher.getId()).setStock(5)
                .setBeginTime(LocalDateTime.now().minusDays(1)).setEndTime(LocalDateTime.now().plusDays(1)));
        stockKey = "seckill:stock:" + seckillVoucher.getId();
        stringRedisTemplate.opsForValue().set(stockKey, "5");

        long orderId = System.nanoTime();
        orderService.save(new VoucherOrder().setId(orderId).setUserId(userA.getId())
                .setVoucherId(seckillVoucher.getId()).setStatus(2).setPayType(1)
                .setPayTime(LocalDateTime.now()).setRedeemCode("12345678"));

        loginAs(userA);
        assertTrue(Boolean.TRUE.equals(orderService.cancelOrder(orderId).getSuccess()));
        assertEquals(6, orderService.getById(orderId).getStatus(), "已支付订单取消应进入已退款");
        assertEquals(6, seckillVoucherService.getById(seckillVoucher.getId()).getStock(), "DB 库存应回补");
        assertEquals("6", stringRedisTemplate.opsForValue().get(stockKey), "Redis 库存应回补");
    }
}
