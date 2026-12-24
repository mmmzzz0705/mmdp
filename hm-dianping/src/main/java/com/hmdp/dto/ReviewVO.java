package com.hmdp.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 评价列表视图（带评价人昵称/头像）
 */
@Data
public class ReviewVO {
    private Long id;
    private Long shopId;
    private Long userId;
    private Long orderId;
    private Integer score;
    private Integer tasteScore;
    private Integer envScore;
    private Integer serviceScore;
    private String content;
    private String images;
    private LocalDateTime createTime;
    private String nickname;
    private String icon;
}
