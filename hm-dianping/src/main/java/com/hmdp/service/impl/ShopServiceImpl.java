package com.hmdp.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.entity.Shop;
import com.hmdp.mapper.ShopMapper;
import com.hmdp.service.IShopService;
import com.hmdp.utils.CacheClient;
import com.hmdp.utils.SystemConstants;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.RedisConstants.*;

/**
 * <p>
 * 服务实现类
 * </p>
 */

@Service
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private CacheClient cacheClient;

    @Override
    //通过id查询商铺信息
    public Result queryById(Long id) {
        //解决缓存穿透-------->
        //Shop shop = cacheClient.queryWithPassThrough(CACHE_SHOP_KEY, id, Shop.class, this::getById, CACHE_SHOP_TTL, TimeUnit.MINUTES);

        //（互斥锁）解决缓存击穿---------->
        //Shop shop = cacheClient.queryWithMutex(CACHE_SHOP_KEY, id, Shop.class, this::getById, CACHE_SHOP_TTL, TimeUnit.MINUTES);

        //(设置逻辑过期时间)解决缓存击穿---------->
        Shop shop = cacheClient.queryWithLogicalExpire(CACHE_SHOP_KEY, id, Shop.class, this::getById, CACHE_SHOP_TTL, TimeUnit.MINUTES);

        //判断返回值是否为空
        if (shop == null) {
            return Result.fail("店铺不存在");
        }
        //返回
        return Result.ok(shop);
    }

    @Override
    @Transactional
    public Result addShop(Shop shop) {
        shop.setId(null);
        save(shop);
        // 新店铺直接写入逻辑过期缓存，避免详情页首次访问走回源
        cacheClient.setWithLogicalExpire(CACHE_SHOP_KEY + shop.getId(), shop, CACHE_SHOP_TTL, TimeUnit.MINUTES);
        return Result.ok(shop.getId());
    }

    @Override
    @Transactional
    //更新店铺信息
    public Result update(Shop shop) {
        Long id = shop.getId();
        if (id == null) {
            return Result.fail("店铺id 不能为空");
        }
        if (getById(id) == null) {
            return Result.fail("店铺不存在");
        }
        //1.更新数据库
        updateById(shop);
        //2.用库里的最新数据重建逻辑过期缓存。只删缓存会让 queryWithLogicalExpire 返回 null，
        //  在缓存尚未预热时尤其容易让详情页误报"店铺不存在"。
        Shop fresh = getById(id);
        String key = CACHE_SHOP_KEY + id;
        if (fresh == null) {
            stringRedisTemplate.delete(key);
        } else {
            cacheClient.setWithLogicalExpire(key, fresh, CACHE_SHOP_TTL, TimeUnit.MINUTES);
        }
        return Result.ok();
    }

    @Override
    public Result queryShopByType(Integer typeId, Integer current, Double x, Double y) {
        //1.判断是否需要根据坐标查询
        if (x == null || y == null) {
            Page<Shop> page = query()
                    .eq("type_id", typeId)
                    .page(new Page<>(current, SystemConstants.DEFAULT_PAGE_SIZE));
            // 返回数据
            return Result.ok(page.getRecords());
        }
        //2.计算分页参数
        int from = (current - 1) * SystemConstants.DEFAULT_PAGE_SIZE;
        int end = current * SystemConstants.DEFAULT_PAGE_SIZE;
        //3.查询Redis
        String key = SHOP_GEO_KEY + typeId;
        GeoResults<RedisGeoCommands.GeoLocation<String>> results = stringRedisTemplate.opsForGeo().search(
                key,
                GeoReference.fromCoordinate(x, y),
                new Distance(5000),
                RedisGeoCommands.GeoSearchCommandArgs.newGeoSearchArgs().includeDistance().limit(end)
        );
        //4.解析出id
        if (results == null) {
            return Result.ok(Collections.emptyList());
        }
        List<GeoResult<RedisGeoCommands.GeoLocation<String>>> list = results.getContent();
        if (list.size() <= from) {
            //没有下一页，返回空
            return Result.ok(Collections.emptyList());
        }
        //4.1截取from-end 部分
        ArrayList<Long> ids = new ArrayList<>(list.size());
        HashMap<String, Distance> distanceMap = new HashMap<>(list.size());
        list.stream().skip(from).forEach(result -> {
            //4.2获取店铺id
            String shopIdStr = result.getContent().getName();
            ids.add(Long.valueOf(shopIdStr));
            //4.3获取距离
            Distance distance = result.getDistance();
            distanceMap.put(shopIdStr, distance);
        });
        //5.根据id查询shop
        String idStr = StrUtil.join(",", ids);
        List<Shop> shops = query().in("id", ids).last("ORDER BY FIELD(id," + idStr + ")").list();
        for (Shop shop : shops) {
            shop.setDistance(distanceMap.get(shop.getId().toString()).getValue());
        }
        //6.返回
        return Result.ok(shops);
    }

    @Override
    public Result queryNearby(Double x, Double y, Double radius, Long typeId, Integer current, Integer pageSize) {
        if (x == null || y == null) {
            return Result.fail("缺少坐标参数");
        }
        double radiusMeters = radius == null ? 10000D : Math.max(100D, Math.min(radius, 50000D));
        int page = current == null || current < 1 ? 1 : current;
        int size = pageSize == null ? 5 : Math.max(1, Math.min(pageSize, 50));

        // 指定分类时直接查该分类的 GEO 集合，避免"先取 200 条再内存过滤"导致密集区域漏店
        String geoKey = typeId == null ? SHOP_GEO_ALL_KEY : SHOP_GEO_KEY + typeId;
        GeoResults<RedisGeoCommands.GeoLocation<String>> results = stringRedisTemplate.opsForGeo().search(
                geoKey,
                GeoReference.fromCoordinate(x, y),
                new Distance(radiusMeters),
                RedisGeoCommands.GeoSearchCommandArgs.newGeoSearchArgs().includeDistance().limit(200)
        );
        if (results == null || results.getContent().isEmpty()) {
            return Result.ok(Collections.emptyList());
        }

        ArrayList<String> orderedIds = new ArrayList<>(results.getContent().size());
        HashMap<String, Double> distanceMap = new HashMap<>(results.getContent().size());
        for (GeoResult<RedisGeoCommands.GeoLocation<String>> result : results.getContent()) {
            String id = result.getContent().getName();
            orderedIds.add(id);
            if (result.getDistance() != null) {
                distanceMap.put(id, result.getDistance().getValue());
            }
        }

        List<Long> ids = orderedIds.stream().map(id -> Long.valueOf(id)).toList();
        HashMap<Long, Shop> shopMap = new HashMap<>();
        for (Shop shop : query().in("id", ids).list()) {
            shopMap.put(shop.getId(), shop);
        }

        ArrayList<Shop> ordered = new ArrayList<>(ids.size());
        for (String id : orderedIds) {
            Shop shop = shopMap.get(Long.valueOf(id));
            if (shop == null) continue;
            if (typeId != null && !typeId.equals(shop.getTypeId())) continue;
            if (distanceMap.get(id) != null) {
                shop.setDistance(distanceMap.get(id));
            }
            ordered.add(shop);
        }

        int from = (page - 1) * size;
        if (from >= ordered.size()) {
            return Result.ok(Collections.emptyList());
        }
        return Result.ok(ordered.subList(from, Math.min(from + size, ordered.size())));
    }

    @Override
    public Result searchShops(String keyword, Long typeId, String sort, Integer current, Integer pageSize) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.length() > 50) {
            kw = kw.substring(0, 50);
        }
        final String safeKw = kw;
        int page = current == null || current < 1 ? 1 : current;
        int size = pageSize == null ? 10 : Math.max(1, Math.min(pageSize, 50));
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Shop> wrapper =
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<>();
        if (StrUtil.isNotBlank(safeKw)) {
            wrapper.and(w -> w.like(Shop::getName, safeKw)
                    .or().like(Shop::getArea, safeKw)
                    .or().like(Shop::getAddress, safeKw));
        }
        if (typeId != null && typeId > 0) {
            wrapper.eq(Shop::getTypeId, typeId);
        }
        switch (sort == null ? "" : sort) {
            case "score" -> wrapper.orderByDesc(Shop::getScore, Shop::getId);
            case "comments" -> wrapper.orderByDesc(Shop::getComments, Shop::getId);
            case "priceAsc" -> wrapper.orderByAsc(Shop::getAvgPrice, Shop::getId);
            case "priceDesc" -> wrapper.orderByDesc(Shop::getAvgPrice, Shop::getId);
            default -> wrapper.orderByDesc(Shop::getScore, Shop::getComments, Shop::getId);
        }
        Page<Shop> result = page(new Page<>(page, size), wrapper);
        return Result.ok(result.getRecords());
    }

    @Override
    public Result queryRank(Long typeId, Integer limit) {
        int size = limit == null ? 10 : Math.max(1, Math.min(limit, 50));
        // 热度分：评分 60% + 销量 25% + 评价数 15%，满分 100
        String order = "ORDER BY (IFNULL(score, 0) * 0.6 "
                + "+ LEAST(IFNULL(sold, 0), 10000) / 10000 * 25 "
                + "+ LEAST(IFNULL(comments, 0), 5000) / 5000 * 15) DESC, score DESC, id ASC "
                + "LIMIT " + size;
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Shop> wrapper =
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<>();
        if (typeId != null && typeId > 0) {
            wrapper.eq(Shop::getTypeId, typeId);
        }
        wrapper.last(order);
        return Result.ok(list(wrapper));
    }

}
