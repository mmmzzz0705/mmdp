package com.hmdp.service;

import com.hmdp.dto.Result;
import com.hmdp.entity.VoucherOrder;
import com.baomidou.mybatisplus.spring.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 */
public interface IVoucherOrderService extends IService<VoucherOrder> {

    Result seckillVoucher(Long voucherId);

    void createVoucherOrder(VoucherOrder voucherOrder);

    /** 购买普通券（非秒杀券） */
    Result buyVoucher(Long voucherId);

    /** 我的券包（分页，可按状态筛选） */
    Result queryMyOrders(Integer current, Integer pageSize, Integer status);

    /** 订单详情（仅本人或管理员） */
    Result getOrderDetail(Long id);

    /** 核销订单（本人模拟商家核销） */
    Result useOrder(Long id);

    /** 取消/退款订单（未使用前），秒杀券退回库存 */
    Result cancelOrder(Long id);
}
