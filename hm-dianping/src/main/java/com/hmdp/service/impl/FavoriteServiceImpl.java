package com.hmdp.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Blog;
import com.hmdp.entity.Favorite;
import com.hmdp.entity.Shop;
import com.hmdp.mapper.FavoriteMapper;
import com.hmdp.service.IBlogService;
import com.hmdp.service.IFavoriteService;
import com.hmdp.service.IShopService;
import com.hmdp.utils.UserHolder;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class FavoriteServiceImpl extends ServiceImpl<FavoriteMapper, Favorite> implements IFavoriteService {

    private static final int TYPE_SHOP = 1;
    private static final int TYPE_BLOG = 2;

    @Resource
    private IShopService shopService;

    @Resource
    private IBlogService blogService;

    @Override
    public Result toggle(Integer targetType, Long targetId) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            return Result.fail("请先登录");
        }
        if (!validType(targetType) || targetId == null) {
            return Result.fail("参数错误");
        }
        if (!targetExists(targetType, targetId)) {
            return Result.fail("收藏目标不存在");
        }
        Long userId = user.getId();
        Long exists = lambdaQuery().eq(Favorite::getUserId, userId)
                .eq(Favorite::getTargetType, targetType)
                .eq(Favorite::getTargetId, targetId)
                .count();
        if (exists != null && exists > 0) {
            lambdaUpdate().eq(Favorite::getUserId, userId)
                    .eq(Favorite::getTargetType, targetType)
                    .eq(Favorite::getTargetId, targetId)
                    .remove();
            return Result.ok(false);
        }
        try {
            save(new Favorite().setUserId(userId).setTargetType(targetType).setTargetId(targetId));
        } catch (DuplicateKeyException e) {
            // 并发重复收藏：唯一索引兜底，视为已收藏
        }
        return Result.ok(true);
    }

    @Override
    public Result isFavorite(Integer targetType, Long targetId) {
        UserDTO user = UserHolder.getUser();
        if (user == null || !validType(targetType) || targetId == null) {
            return Result.ok(false);
        }
        Long count = lambdaQuery().eq(Favorite::getUserId, user.getId())
                .eq(Favorite::getTargetType, targetType)
                .eq(Favorite::getTargetId, targetId)
                .count();
        return Result.ok(count != null && count > 0);
    }

    @Override
    public Result list(Integer targetType, Integer current, Integer pageSize) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            return Result.fail("请先登录");
        }
        int type = targetType == null ? TYPE_SHOP : targetType;
        int page = current == null || current < 1 ? 1 : current;
        int size = pageSize == null ? 20 : Math.max(1, Math.min(pageSize, 50));
        int offset = (page - 1) * size;
        if (type == TYPE_SHOP) {
            List<Shop> shops = getBaseMapper().selectFavoriteShops(user.getId(), offset, size);
            return Result.ok(shops);
        }
        if (type == TYPE_BLOG) {
            List<Blog> blogs = getBaseMapper().selectFavoriteBlogs(user.getId(), offset, size);
            blogService.enrichBlogs(blogs);
            return Result.ok(blogs);
        }
        return Result.fail("参数错误");
    }

    private boolean validType(Integer type) {
        return type != null && (type == TYPE_SHOP || type == TYPE_BLOG);
    }

    private boolean targetExists(Integer type, Long id) {
        if (type == TYPE_SHOP) {
            return shopService.getById(id) != null;
        }
        return blogService.getById(id) != null;
    }
}
