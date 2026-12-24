package com.hmdp.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.hmdp.dto.Result;
import com.hmdp.entity.Favorite;

public interface IFavoriteService extends IService<Favorite> {

    /** 切换收藏状态，返回最新是否已收藏 */
    Result toggle(Integer targetType, Long targetId);

    Result isFavorite(Integer targetType, Long targetId);

    Result list(Integer targetType, Integer current, Integer pageSize);
}
