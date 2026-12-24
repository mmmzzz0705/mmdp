package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.dto.ReviewStatsVO;
import com.hmdp.dto.ReviewVO;
import com.hmdp.entity.ShopReview;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface ShopReviewMapper extends BaseMapper<ShopReview> {

    @Select("SELECT r.id, r.shop_id, r.user_id, r.order_id, r.score, r.taste_score, r.env_score, "
            + "r.service_score, r.content, r.images, r.create_time, u.nick_name AS nickname, u.icon "
            + "FROM tb_shop_review r LEFT JOIN tb_user u ON r.user_id = u.id "
            + "WHERE r.shop_id = #{shopId} AND r.status = 0 "
            + "ORDER BY r.create_time DESC, r.id DESC LIMIT #{offset}, #{size}")
    List<ReviewVO> selectByShop(@Param("shopId") Long shopId,
                                @Param("offset") int offset,
                                @Param("size") int size);

    @Select("SELECT COUNT(*) AS count, COALESCE(ROUND(AVG(score), 2), 0) AS avgScore, "
            + "COALESCE(ROUND(AVG(taste_score), 2), 0) AS tasteAvg, "
            + "COALESCE(ROUND(AVG(env_score), 2), 0) AS envAvg, "
            + "COALESCE(ROUND(AVG(service_score), 2), 0) AS serviceAvg "
            + "FROM tb_shop_review WHERE shop_id = #{shopId} AND status = 0")
    ReviewStatsVO selectStats(@Param("shopId") Long shopId);

    @Select("SELECT score, COUNT(*) AS cnt FROM tb_shop_review "
            + "WHERE shop_id = #{shopId} AND status = 0 GROUP BY score")
    List<Map<String, Object>> selectDistribution(@Param("shopId") Long shopId);
}
