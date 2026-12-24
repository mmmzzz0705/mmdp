package com.hmdp.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.dto.ReviewFormDTO;
import com.hmdp.dto.ReviewStatsVO;
import com.hmdp.dto.ReviewVO;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.ShopReview;
import com.hmdp.entity.Voucher;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.mapper.ShopReviewMapper;
import com.hmdp.service.IShopReviewService;
import com.hmdp.service.IShopService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.service.IVoucherService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.hmdp.utils.RedisConstants.CACHE_SHOP_KEY;

/**
 * 商户评价：评价资格绑定"已核销订单"，防止刷评；写入后同步商户评分与评论数。
 */
@Slf4j
@Service
public class ShopReviewServiceImpl extends ServiceImpl<ShopReviewMapper, ShopReview> implements IShopReviewService {

    @Resource
    private IVoucherOrderService voucherOrderService;

    @Resource
    private IVoucherService voucherService;

    @Resource
    private IShopService shopService;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Override
    @Transactional
    public Result saveReview(ReviewFormDTO form, UserDTO user) {
        if (user == null || user.getId() == null) {
            return Result.fail("请先登录");
        }
        if (form == null || form.getOrderId() == null) {
            return Result.fail("缺少订单信息");
        }
        if (!validScore(form.getScore())) {
            return Result.fail("请给出 1~5 星总体评分");
        }
        if (!optionalValidScore(form.getTasteScore()) || !optionalValidScore(form.getEnvScore())
                || !optionalValidScore(form.getServiceScore())) {
            return Result.fail("分项评分需为 1~5 星");
        }
        String content = StrUtil.isBlank(form.getContent()) ? "" : form.getContent().trim();
        if (content.length() > 1000) {
            return Result.fail("评价内容不能超过 1000 字");
        }
        String images = form.getImages() == null ? "" : form.getImages().trim();
        if (images.length() > 2048) {
            return Result.fail("图片数量过多");
        }

        VoucherOrder order = voucherOrderService.getById(form.getOrderId());
        if (order == null) {
            return Result.fail("订单不存在");
        }
        if (!user.getId().equals(order.getUserId())) {
            return Result.fail("只能评价自己的订单");
        }
        if (!Integer.valueOf(3).equals(order.getStatus())) {
            return Result.fail("订单核销后才能评价");
        }
        Voucher voucher = voucherService.getById(order.getVoucherId());
        if (voucher == null || voucher.getShopId() == null) {
            return Result.fail("订单关联商户不存在");
        }
        Long shopId = voucher.getShopId();
        Long exists = lambdaQuery().eq(ShopReview::getOrderId, order.getId()).count();
        if (exists != null && exists > 0) {
            return Result.fail("该订单已评价");
        }

        ShopReview review = new ShopReview()
                .setShopId(shopId)
                .setUserId(user.getId())
                .setOrderId(order.getId())
                .setScore(form.getScore())
                .setTasteScore(form.getTasteScore())
                .setEnvScore(form.getEnvScore())
                .setServiceScore(form.getServiceScore())
                .setContent(content)
                .setImages(images)
                .setStatus(0);
        try {
            save(review);
        } catch (DuplicateKeyException e) {
            return Result.fail("该订单已评价");
        }
        refreshShopRating(shopId);
        return Result.ok(review.getId());
    }

    /** 用评价数据回写商户评分（×10 保存）与评价数，并清掉详情缓存让下次访问回源 */
    private void refreshShopRating(Long shopId) {
        ReviewStatsVO stats = getBaseMapper().selectStats(shopId);
        if (stats == null) {
            return;
        }
        int score = stats.getAvgScore() == null ? 0 : (int) Math.round(stats.getAvgScore() * 10);
        long count = stats.getCount() == null ? 0 : stats.getCount();
        shopService.lambdaUpdate()
                .set(com.hmdp.entity.Shop::getScore, score)
                .set(com.hmdp.entity.Shop::getComments, (int) count)
                .eq(com.hmdp.entity.Shop::getId, shopId)
                .update();
        stringRedisTemplate.delete(CACHE_SHOP_KEY + shopId);
    }

    @Override
    public Result queryByShop(Long shopId, Integer current, Integer pageSize) {
        if (shopId == null) {
            return Result.fail("缺少商户id");
        }
        int page = current == null || current < 1 ? 1 : current;
        int size = pageSize == null ? 10 : Math.max(1, Math.min(pageSize, 50));
        List<ReviewVO> list = getBaseMapper().selectByShop(shopId, (page - 1) * size, size);
        return Result.ok(list);
    }

    @Override
    public Result queryStats(Long shopId) {
        if (shopId == null) {
            return Result.fail("缺少商户id");
        }
        ReviewStatsVO stats = getBaseMapper().selectStats(shopId);
        if (stats == null) {
            stats = new ReviewStatsVO();
        }
        List<Long> distribution = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            distribution.add(0L);
        }
        List<Map<String, Object>> rows = getBaseMapper().selectDistribution(shopId);
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                Object score = row.get("score");
                Object cnt = row.get("cnt");
                if (score instanceof Number s && cnt instanceof Number c && s.intValue() >= 1 && s.intValue() <= 5) {
                    distribution.set(s.intValue() - 1, c.longValue());
                }
            }
        }
        stats.setDistribution(distribution);
        return Result.ok(stats);
    }

    private boolean validScore(Integer score) {
        return score != null && score >= 1 && score <= 5;
    }

    private boolean optionalValidScore(Integer score) {
        return score == null || (score >= 1 && score <= 5);
    }
}
