package com.hmdp.dto;

import lombok.Data;

/**
 * 发表评价表单
 */
@Data
public class ReviewFormDTO {
    private Long shopId;
    private Long orderId;
    private Integer score;
    private Integer tasteScore;
    private Integer envScore;
    private Integer serviceScore;
    private String content;
    private String images;
}
