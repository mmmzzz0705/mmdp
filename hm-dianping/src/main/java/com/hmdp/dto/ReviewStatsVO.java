package com.hmdp.dto;

import lombok.Data;

import java.util.List;

/**
 * 商户评价统计
 */
@Data
public class ReviewStatsVO {
    private Long count;
    private Double avgScore;
    private Double tasteAvg;
    private Double envAvg;
    private Double serviceAvg;
    /** 1~5 星各自数量，下标 0 对应 1 星 */
    private List<Long> distribution;
}
