package com.hmdp.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.hmdp.dto.Result;
import com.hmdp.dto.ReviewFormDTO;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.ShopReview;

public interface IShopReviewService extends IService<ShopReview> {

    /** 发表评价：仅本人已核销订单可评，一笔订单只能评一次 */
    Result saveReview(ReviewFormDTO form, UserDTO user);

    Result queryByShop(Long shopId, Integer current, Integer pageSize);

    Result queryStats(Long shopId);
}
