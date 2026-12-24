package com.hmdp.controller;


import com.hmdp.dto.Result;
import com.hmdp.service.IVoucherOrderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.annotation.Resource;

/**
 * <p>
 * 前端控制器
 * </p>
 */
@RestController
@RequestMapping("/voucher-order")
public class VoucherOrderController {

    @Resource
    private IVoucherOrderService voucherOrderService;

    @PostMapping("/seckill/{id}")
    public Result seckillVoucher(@PathVariable("id") Long voucherId) {
        return voucherOrderService.seckillVoucher(voucherId);
    }

    /** 普通券购买 */
    @PostMapping("/buy/{id}")
    public Result buyVoucher(@PathVariable("id") Long voucherId) {
        return voucherOrderService.buyVoucher(voucherId);
    }

    /** 我的券包 */
    @GetMapping("/my")
    public Result myOrders(@RequestParam(value = "current", defaultValue = "1") Integer current,
                           @RequestParam(value = "pageSize", defaultValue = "10") Integer pageSize,
                           @RequestParam(value = "status", required = false) Integer status) {
        return voucherOrderService.queryMyOrders(current, pageSize, status);
    }

    @GetMapping("/{id}")
    public Result orderDetail(@PathVariable("id") Long id) {
        return voucherOrderService.getOrderDetail(id);
    }

    /** 核销（演示：用户本人确认使用） */
    @PostMapping("/{id}/use")
    public Result useOrder(@PathVariable("id") Long id) {
        return voucherOrderService.useOrder(id);
    }

    /** 取消未支付订单 / 已支付订单退款 */
    @PostMapping("/{id}/cancel")
    public Result cancelOrder(@PathVariable("id") Long id) {
        return voucherOrderService.cancelOrder(id);
    }
}
