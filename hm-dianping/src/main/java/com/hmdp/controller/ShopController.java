package com.hmdp.controller;


import com.hmdp.dto.Result;
import com.hmdp.entity.Shop;
import com.hmdp.service.IShopService;
import org.springframework.web.bind.annotation.*;

import jakarta.annotation.Resource;

/**
 * <p>
 * 前端控制器
 * </p>
 *
 */
@RestController
@RequestMapping("/shop")
public class ShopController {

    @Resource
    public IShopService shopService;

    /**
     * 根据id查询商铺信息
     * @param id 商铺id
     * @return 商铺详情数据
     */
    @GetMapping("/{id}")
    public Result queryShopById(@PathVariable("id") Long id) {
        return shopService.queryById(id);
    }

    /**
     * 新增商铺信息
     * @param shop 商铺数据
     * @return 商铺id
     */
    @PostMapping
    public Result saveShop(@RequestBody Shop shop) {
        return shopService.addShop(shop);
    }

    /**
     * 更新商铺信息
     * @param shop 商铺数据
     * @return 无
     */
    @PutMapping
    public Result updateShop(@RequestBody Shop shop) {
        // 统一走带缓存重建的更新路径，避免两条写路径行为不一致
        return shopService.update(shop);
    }

    /**
     * 根据商铺类型分页查询商铺信息
     * @param typeId 商铺类型
     * @param current 页码
     * @return 商铺列表
     */
    @GetMapping("/of/type")
    public Result queryShopByType(
            @RequestParam("typeId") Integer typeId,
            @RequestParam(value = "current", defaultValue = "1") Integer current,
            @RequestParam(value = "x",required = false) Double x,
            @RequestParam(value = "y",required = false) Double y
    ) {
        return shopService.queryShopByType(typeId, current, x, y);
    }

    /**
     * 根据商铺名称关键字分页查询商铺信息
     * @param name 商铺名称关键字
     * @param current 页码
     * @return 商铺列表
     */
    /**
     * 地图按地点检索附近商户：x/y 为 GCJ-02 坐标，radius 单位米（100~50000）
     */
    @GetMapping("/nearby")
    public Result queryNearby(
            @RequestParam("x") Double x,
            @RequestParam("y") Double y,
            @RequestParam(value = "radius", required = false) Double radius,
            @RequestParam(value = "typeId", required = false) Long typeId,
            @RequestParam(value = "current", defaultValue = "1") Integer current,
            @RequestParam(value = "pageSize", required = false) Integer pageSize
    ) {
        return shopService.queryNearby(x, y, radius, typeId, current, pageSize);
    }

    @GetMapping("/of/name")
    public Result queryShopByName(
            @RequestParam(value = "name", required = false) String name,
            @RequestParam(value = "current", defaultValue = "1") Integer current,
            @RequestParam(value = "typeId", required = false) Long typeId,
            @RequestParam(value = "sort", required = false) String sort,
            @RequestParam(value = "pageSize", required = false) Integer pageSize
    ) {
        return shopService.searchShops(name, typeId, sort, current, pageSize);
    }

    /** 搜索接口别名（与 /shop/of/name 等价） */
    @GetMapping("/search")
    public Result search(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "current", defaultValue = "1") Integer current,
            @RequestParam(value = "typeId", required = false) Long typeId,
            @RequestParam(value = "sort", required = false) String sort,
            @RequestParam(value = "pageSize", required = false) Integer pageSize
    ) {
        return shopService.searchShops(keyword, typeId, sort, current, pageSize);
    }

    /** 商户热榜 */
    @GetMapping("/rank")
    public Result rank(@RequestParam(value = "typeId", required = false) Long typeId,
                       @RequestParam(value = "limit", defaultValue = "10") Integer limit) {
        return shopService.queryRank(typeId, limit);
    }
}
