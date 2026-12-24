package com.hmdp;

import com.hmdp.dto.Result;
import com.hmdp.dto.ReviewFormDTO;
import com.hmdp.dto.ReviewStatsVO;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Shop;
import com.hmdp.entity.ShopReview;
import com.hmdp.entity.User;
import com.hmdp.entity.Voucher;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.service.IShopReviewService;
import com.hmdp.service.IShopService;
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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 评价闭环回归：未核销不可评 -> 核销后可评 -> 评分回写商户 -> 重复/越权被拒。
 */
@SpringBootTest
class ReviewFlowTest {

    @Resource
    private IShopReviewService reviewService;
    @Resource
    private IVoucherOrderService orderService;
    @Resource
    private IVoucherService voucherService;
    @Resource
    private IUserService userService;
    @Resource
    private IShopService shopService;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    private User userA;
    private User userB;
    private Voucher voucher;
    private Long orderId;
    private Integer originalScore;
    private Integer originalComments;

    @AfterEach
    void cleanup() {
        UserHolder.removeUser();
        if (orderId != null) {
            reviewService.lambdaUpdate().eq(ShopReview::getOrderId, orderId).remove();
            orderService.removeById(orderId);
        }
        if (voucher != null) {
            voucherService.removeById(voucher.getId());
        }
        if (userA != null) userService.removeById(userA.getId());
        if (userB != null) userService.removeById(userB.getId());
        if (originalScore != null) {
            Shop restore = new Shop();
            restore.setId(1L);
            restore.setScore(originalScore);
            restore.setComments(originalComments);
            shopService.updateById(restore);
            stringRedisTemplate.delete("cache:shop:1");
        }
    }

    private UserDTO dto(User u) {
        UserDTO d = new UserDTO();
        d.setId(u.getId());
        d.setNickName(u.getNickName());
        d.setRole(0);
        return d;
    }

    @Test
    void reviewOnlyAfterRedeemAndUpdatesShopRating() {
        Shop before = shopService.getById(1L);
        originalScore = before.getScore();
        originalComments = before.getComments();

        userA = new User().setNickName("评价A-" + UUID.randomUUID().toString().substring(0, 6)).setRole(0);
        userB = new User().setNickName("评价B-" + UUID.randomUUID().toString().substring(0, 6)).setRole(0);
        userService.save(userA);
        userService.save(userB);

        voucher = new Voucher().setShopId(1L).setTitle("评价测试券")
                .setPayValue(100L).setActualValue(200L).setType(0).setStatus(1);
        voucherService.save(voucher);

        orderId = System.nanoTime();
        orderService.save(new VoucherOrder().setId(orderId).setUserId(userA.getId())
                .setVoucherId(voucher.getId()).setStatus(2).setPayType(1)
                .setPayTime(LocalDateTime.now()).setRedeemCode("87654321"));

        ReviewFormDTO form = new ReviewFormDTO();
        form.setShopId(1L);
        form.setOrderId(orderId);
        form.setScore(4);
        form.setTasteScore(5);
        form.setEnvScore(4);
        form.setServiceScore(3);
        form.setContent("环境不错，口味在线");

        // 未核销不可评价
        assertFalse(Boolean.TRUE.equals(reviewService.saveReview(form, dto(userA)).getSuccess()));

        orderService.lambdaUpdate().set(VoucherOrder::getStatus, 3).eq(VoucherOrder::getId, orderId).update();

        // 他人不可评价
        assertFalse(Boolean.TRUE.equals(reviewService.saveReview(form, dto(userB)).getSuccess()));

        // 本人核销后可评价
        Result saved = reviewService.saveReview(form, dto(userA));
        assertTrue(Boolean.TRUE.equals(saved.getSuccess()), String.valueOf(saved.getErrorMsg()));

        ReviewStatsVO stats = (ReviewStatsVO) reviewService.queryStats(1L).getData();
        assertEquals(1L, stats.getCount());
        assertEquals(4.0, stats.getAvgScore());
        assertEquals(5.0, stats.getTasteAvg());
        assertEquals(1L, stats.getDistribution().get(3), "4 星数量应为 1");

        Shop after = shopService.getById(1L);
        assertEquals(40, after.getScore(), "评分应回写为 4.0*10");
        assertEquals(1, after.getComments(), "评价数应回写");

        // 同一订单不可重复评价
        assertFalse(Boolean.TRUE.equals(reviewService.saveReview(form, dto(userA)).getSuccess()));
    }
}
