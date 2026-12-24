package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 商户评价：一笔已核销订单只能评价一次
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("tb_shop_review")
public class ShopReview implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long shopId;

    private Long userId;

    private Long orderId;

    /** 总体评分 1~5 */
    private Integer score;

    private Integer tasteScore;

    private Integer envScore;

    private Integer serviceScore;

    private String content;

    private String images;

    /** 0 正常 1 隐藏 */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
