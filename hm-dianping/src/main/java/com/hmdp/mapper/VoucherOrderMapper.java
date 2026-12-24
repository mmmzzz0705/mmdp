package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.dto.VoucherOrderVO;
import com.hmdp.entity.VoucherOrder;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * <p>
 * Mapper 接口
 * </p>
 */
public interface VoucherOrderMapper extends BaseMapper<VoucherOrder> {

    /**
     * 我的券包：订单 + 券 + 商户 + 是否已评价
     */
    @Select("<script>"
            + "SELECT o.id, o.user_id, o.voucher_id, o.pay_type, o.status, o.create_time, o.pay_time, "
            + "o.use_time, o.refund_time, o.redeem_code, "
            + "v.title, v.sub_title, v.shop_id, v.pay_value, v.actual_value, v.type, "
            + "sv.begin_time, sv.end_time, s.name AS shop_name, s.images AS shop_images, "
            + "(SELECT COUNT(*) FROM tb_shop_review r WHERE r.order_id = o.id) AS reviewed "
            + "FROM tb_voucher_order o "
            + "JOIN tb_voucher v ON o.voucher_id = v.id "
            + "LEFT JOIN tb_seckill_voucher sv ON v.id = sv.voucher_id "
            + "LEFT JOIN tb_shop s ON v.shop_id = s.id "
            + "WHERE o.user_id = #{userId} "
            + "<if test='status != null'> AND o.status = #{status} </if>"
            + "ORDER BY o.create_time DESC, o.id DESC "
            + "LIMIT #{offset}, #{size}"
            + "</script>")
    List<VoucherOrderVO> selectMyOrders(@Param("userId") Long userId,
                                        @Param("status") Integer status,
                                        @Param("offset") int offset,
                                        @Param("size") int size);

    @Select("SELECT o.id, o.user_id, o.voucher_id, o.pay_type, o.status, o.create_time, o.pay_time, "
            + "o.use_time, o.refund_time, o.redeem_code, "
            + "v.title, v.sub_title, v.shop_id, v.pay_value, v.actual_value, v.type, "
            + "sv.begin_time, sv.end_time, s.name AS shop_name, s.images AS shop_images, "
            + "(SELECT COUNT(*) FROM tb_shop_review r WHERE r.order_id = o.id) AS reviewed "
            + "FROM tb_voucher_order o "
            + "JOIN tb_voucher v ON o.voucher_id = v.id "
            + "LEFT JOIN tb_seckill_voucher sv ON v.id = sv.voucher_id "
            + "LEFT JOIN tb_shop s ON v.shop_id = s.id "
            + "WHERE o.id = #{id}")
    VoucherOrderVO selectOrderVOById(@Param("id") Long id);
}
