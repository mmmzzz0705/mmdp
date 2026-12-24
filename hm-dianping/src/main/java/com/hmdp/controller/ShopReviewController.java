package com.hmdp.controller;

import com.hmdp.dto.Result;
import com.hmdp.dto.ReviewFormDTO;
import com.hmdp.service.IShopReviewService;
import com.hmdp.utils.UserHolder;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商户评价：列表/统计游客可读，发表评价需登录且绑定已核销订单
 */
@RestController
@RequestMapping("/review")
public class ShopReviewController {

    @Resource
    private IShopReviewService shopReviewService;

    @PostMapping
    public Result save(@RequestBody ReviewFormDTO form) {
        return shopReviewService.saveReview(form, UserHolder.getUser());
    }

    @GetMapping("/list")
    public Result list(@RequestParam("shopId") Long shopId,
                       @RequestParam(value = "current", defaultValue = "1") Integer current,
                       @RequestParam(value = "pageSize", defaultValue = "10") Integer pageSize) {
        return shopReviewService.queryByShop(shopId, current, pageSize);
    }

    @GetMapping("/stats/{shopId}")
    public Result stats(@PathVariable("shopId") Long shopId) {
        return shopReviewService.queryStats(shopId);
    }
}
