package com.hmdp.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 券包/订单视图：订单 + 优惠券 + 商户信息
 */
@Data
public class VoucherOrderVO {
    /** 订单号超出 JS Number 安全整数范围，序列化为字符串避免前端精度丢失 */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;
    private Long userId;
    private Long voucherId;
    private Integer payType;
    /** 1 未支付 2 已支付 3 已核销 4 已取消 5 退款中 6 已退款 */
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime payTime;
    private LocalDateTime useTime;
    private LocalDateTime refundTime;
    private String redeemCode;

    private String title;
    private String subTitle;
    private Long shopId;
    private String shopName;
    private String shopImages;
    private Long payValue;
    private Long actualValue;
    private Integer type;
    private LocalDateTime beginTime;
    private LocalDateTime endTime;
    /** 是否已评价（0/1） */
    private Integer reviewed;
}
