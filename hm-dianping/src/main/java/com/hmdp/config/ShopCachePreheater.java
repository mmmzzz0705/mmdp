package com.hmdp.config;

import com.hmdp.entity.Shop;
import com.hmdp.service.IShopService;
import com.hmdp.utils.CacheClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static com.hmdp.utils.RedisConstants.CACHE_SHOP_KEY;
import static com.hmdp.utils.RedisConstants.CACHE_SHOP_TTL;
import static com.hmdp.utils.RedisConstants.SHOP_GEO_ALL_KEY;
import static com.hmdp.utils.RedisConstants.SHOP_GEO_KEY;

/**
 * 启动时预热店铺缓存（逻辑过期）+ GEO 坐标。
 * 原课程需手动跑测试类/接口完成，这里改为启动自动执行，保证前端商户详情页开箱可用。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ShopCachePreheater implements ApplicationRunner {

    private final IShopService shopService;
    private final CacheClient cacheClient;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public void run(ApplicationArguments args) {
        List<Shop> shops = shopService.list();
        if (shops.isEmpty()) {
            return;
        }
        // 1. 逻辑过期缓存预热
        for (Shop shop : shops) {
            cacheClient.setWithLogicalExpire(CACHE_SHOP_KEY + shop.getId(), shop, CACHE_SHOP_TTL, TimeUnit.MINUTES);
        }
        // 2. GEO 坐标预热（按 typeId 分组写入 ZSet）
        Map<Long, List<Shop>> grouped = shops.stream().collect(Collectors.groupingBy(Shop::getTypeId));
        List<RedisGeoCommands.GeoLocation<String>> allLocations = new ArrayList<>(shops.size());
        grouped.forEach((typeId, list) -> {
            String key = SHOP_GEO_KEY + typeId;
            List<RedisGeoCommands.GeoLocation<String>> locations = new ArrayList<>(list.size());
            for (Shop shop : list) {
                locations.add(new RedisGeoCommands.GeoLocation<>(
                        shop.getId().toString(),
                        new Point(shop.getX(), shop.getY())));
            }
            stringRedisTemplate.opsForGeo().add(key, locations);
            allLocations.addAll(locations);
        });
        // 3. 全量 GEO：地图页按任意地点/半径检索，先删后写避免旧数据残留
        stringRedisTemplate.delete(SHOP_GEO_ALL_KEY);
        if (!allLocations.isEmpty()) {
            stringRedisTemplate.opsForGeo().add(SHOP_GEO_ALL_KEY, allLocations);
        }
        log.info("店铺缓存预热完成，共 {} 条", shops.size());
    }
}
