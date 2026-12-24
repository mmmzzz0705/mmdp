package com.hmdp.service;

import com.hmdp.dto.Result;
import com.hmdp.entity.Shop;
import com.baomidou.mybatisplus.spring.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 */
public interface IShopService extends IService<Shop> {

    Result queryById(Long id);

    Result addShop(Shop shop);

    Result update(Shop shop);

    Result queryShopByType(Integer typeId, Integer current, Double x, Double y);

    /**
     * 按地图坐标检索附近商户（不限制分类），返回带距离的列表
     */
    Result queryNearby(Double x, Double y, Double radius, Long typeId, Integer current, Integer pageSize);

    /** 商户搜索：名称/商圈/地址模糊匹配 + 分类 + 排序 + 分页 */
    Result searchShops(String keyword, Long typeId, String sort, Integer current, Integer pageSize);

    /** 商户热榜：评分 + 销量 + 评价数加权 */
    Result queryRank(Long typeId, Integer limit);
}
