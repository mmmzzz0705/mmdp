package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.dto.VoucherOrderVO;
import com.hmdp.entity.Voucher;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.service.IVoucherService;
import com.hmdp.utils.AdminInterceptor;
import com.hmdp.utils.RedisIdWorker;
import com.hmdp.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static com.hmdp.utils.RedisConstants.SECKILL_STOCK_KEY;

/**
 * <p>
 * 服务实现类
 * </p>
 */
@Slf4j
@Service
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder> implements IVoucherOrderService {

    @Resource
    private ISeckillVoucherService seckillVoucherService;

    @Resource
    private RedisIdWorker redisIdWorker;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private RedissonClient redissonClient;

    @Resource
    private IVoucherService voucherService;

    /** 订单状态：1 未支付 2 已支付 3 已核销 4 已取消 5 退款中 6 已退款 */
    private static final int ORDER_UNPAID = 1;
    private static final int ORDER_PAID = 2;
    private static final int ORDER_USED = 3;
    private static final int ORDER_CANCELED = 4;
    private static final int ORDER_REFUNDED = 6;

    private static final ExecutorService SECKILL_ORDER_EXECUTOR = Executors.newSingleThreadExecutor();
    /**
     * 自注入代理：消费线程不在 Spring 调用栈里，AopContext.currentProxy() 会失败；
     * 用 Spring 容器里的代理字段（而不是可变请求字段），避免请求线程与消费线程竞态。
     */
    @Lazy
    @Resource
    private IVoucherOrderService selfProxy;
    private static final DefaultRedisScript<Long> SECKILL_SCRIPT;

    static {
        SECKILL_SCRIPT = new DefaultRedisScript<>();
        SECKILL_SCRIPT.setLocation(new ClassPathResource("seckill.lua"));
        SECKILL_SCRIPT.setResultType(Long.class);
    }

    @PostConstruct
    private void init() {
        initStreamGroup();
        SECKILL_ORDER_EXECUTOR.submit(new VoucherOrderHandler());
    }

    /**
     * 确保 stream.orders 与消费组 g1 存在（等价 XGROUP CREATE stream.orders g1 0 MKSTREAM）。
     * 原课程需手动执行该命令，这里改为启动时自动初始化，避免 NOGROUP 异常导致消费线程死循环。
     */
    private void initStreamGroup() {
        try {
            stringRedisTemplate.execute((RedisCallback<Void>) connection -> {
                connection.streamCommands().xGroupCreate(
                        "stream.orders".getBytes(StandardCharsets.UTF_8),
                        "g1",
                        ReadOffset.from("0"),
                        true);
                return null;
            });
            log.info("Redis Stream 消费组 g1 已创建");
        } catch (Exception e) {
            // XGROUP CREATE 幂等失败（已存在）是正常情况；其余异常（如 Redis 不可用）必须暴露
            log.warn("初始化消费组 g1 未成功，可能已存在：{}", e.getMessage());
        }
    }

    private class VoucherOrderHandler implements Runnable {
        String queueName = "stream.orders";

        @Override
        public void run() {
            // 上次处理失败时优先重试 PEL 中未 ACK 的消息，避免消息永久积压
            boolean checkPendingFirst = false;
            while (true) {
                try {
                    if (checkPendingFirst) {
                        checkPendingFirst = !handlePendingList();
                    }
                    List<MapRecord<String, Object, Object>> list = stringRedisTemplate.opsForStream().read(
                            Consumer.from("g1", "c1"),
                            StreamReadOptions.empty().count(1).block(Duration.ofSeconds(2)),
                            StreamOffset.create(queueName, ReadOffset.lastConsumed())
                    );
                    if (list == null || list.isEmpty()) {
                        continue;
                    }
                    MapRecord<String, Object, Object> record = list.get(0);
                    VoucherOrder voucherOrder = BeanUtil.fillBeanWithMap(record.getValue(), new VoucherOrder(), true);
                    // 落库失败会抛异常，消息不 ACK，留在 PEL 中重试
                    handleVoucherOrder(voucherOrder);
                    stringRedisTemplate.opsForStream().acknowledge(queueName, "g1", record.getId());
                } catch (Exception e) {
                    log.error("处理订单异常", e);
                    try {
                        Thread.sleep(500);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                    checkPendingFirst = !handlePendingList();
                }
            }
        }

        /** @return true 表示 PEL 已清空或全部处理成功 */
        private boolean handlePendingList() {
            int failure = 0;
            while (failure < 3) {
                try {
                    List<MapRecord<String, Object, Object>> list = stringRedisTemplate.opsForStream().read(
                            Consumer.from("g1", "c1"),
                            StreamReadOptions.empty().count(1),
                            StreamOffset.create(queueName, ReadOffset.from("0"))
                    );
                    if (list == null || list.isEmpty()) {
                        return true;
                    }
                    MapRecord<String, Object, Object> record = list.get(0);
                    VoucherOrder voucherOrder = BeanUtil.fillBeanWithMap(record.getValue(), new VoucherOrder(), true);
                    handleVoucherOrder(voucherOrder);
                    stringRedisTemplate.opsForStream().acknowledge(queueName, "g1", record.getId());
                    failure = 0;
                } catch (Exception e) {
                    failure++;
                    log.error("处理 pendList 异常（第 {} 次）", failure, e);
                    try {
                        Thread.sleep(300L * failure);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        return false;
                    }
                }
            }
            return false;
        }
    }

    private void handleVoucherOrder(VoucherOrder voucherOrder) {
        Long userId = voucherOrder.getUserId();
        RLock lock = redissonClient.getLock("lock:order:" + userId);
        if (!lock.tryLock()) {
            // 同一用户已有订单在处理：抛异常让消息留在 PEL 中稍后重试
            throw new IllegalStateException("用户 " + userId + " 的订单正在处理中");
        }
        try {
            selfProxy.createVoucherOrder(voucherOrder);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    @Override
    public Result seckillVoucher(Long voucherId) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            return Result.fail("请先登录");
        }
        // 服务端校验券状态与活动时间，不能只依赖前端按钮禁用
        Voucher voucher = voucherService.getById(voucherId);
        if (voucher == null || !Integer.valueOf(1).equals(voucher.getStatus())) {
            return Result.fail("优惠券不存在或已下架");
        }
        com.hmdp.entity.SeckillVoucher seckill = seckillVoucherService.getById(voucherId);
        if (seckill == null) {
            return Result.fail("秒杀信息不存在");
        }
        LocalDateTime now = LocalDateTime.now();
        if (seckill.getBeginTime() != null && now.isBefore(seckill.getBeginTime())) {
            return Result.fail("秒杀尚未开始");
        }
        if (seckill.getEndTime() != null && now.isAfter(seckill.getEndTime())) {
            return Result.fail("秒杀已结束");
        }
        long orderId = redisIdWorker.nextId("order");
        Long result = stringRedisTemplate.execute(
                SECKILL_SCRIPT,
                Collections.emptyList(),
                voucherId.toString(), user.getId().toString(), String.valueOf(orderId)
        );
        if (result == null) {
            log.error("秒杀脚本返回空，voucherId={}", voucherId);
            return Result.fail("秒杀服务异常");
        }
        int r = result.intValue();
        if (r != 0) {
            return Result.fail(r == 1 ? "库存不足" : "不能重复下单");
        }
        // 订单号是雪花式长整型，超出 JS 安全整数范围，返回字符串避免前端精度丢失
        return Result.ok(String.valueOf(orderId));
    }

    @Transactional
    @Override
    public void createVoucherOrder(VoucherOrder voucherOrder) {
        Long userId = voucherOrder.getUserId();
        Long count = query().eq("user_id", userId)
                .eq("voucher_id", voucherOrder.getVoucherId())
                .count();
        if (count > 0) {
            // 重复投递属于已处理消息：保持幂等，正常 ACK
            log.warn("用户 {} 已购买过优惠券 {}，跳过重复消息", userId, voucherOrder.getVoucherId());
            return;
        }
        boolean success = seckillVoucherService.update()
                .setSql("stock = stock - 1")
                .eq("voucher_id", voucherOrder.getVoucherId())
                .gt("stock", 0)
                .update();
        if (!success) {
            // 抛异常触发事务回滚并让消息留在 PEL 中，不能静默吞掉
            throw new IllegalStateException("库存不足，voucherId=" + voucherOrder.getVoucherId());
        }
        // 演示项目无真实支付：落单即视为已支付，并生成核销码
        if (voucherOrder.getStatus() == null) {
            voucherOrder.setStatus(ORDER_PAID);
        }
        if (voucherOrder.getPayTime() == null) {
            voucherOrder.setPayTime(LocalDateTime.now());
        }
        if (StrUtil.isBlank(voucherOrder.getRedeemCode())) {
            voucherOrder.setRedeemCode(RandomUtil.randomNumbers(8));
        }
        save(voucherOrder);
    }

    @Override
    public Result buyVoucher(Long voucherId) {
        UserDTO user = requireLogin();
        if (user == null) {
            return Result.fail("请先登录");
        }
        Voucher voucher = voucherService.getById(voucherId);
        if (voucher == null || !Integer.valueOf(1).equals(voucher.getStatus())) {
            return Result.fail("优惠券不存在或已下架");
        }
        if (Integer.valueOf(1).equals(voucher.getType())) {
            return Result.fail("秒杀券请使用立即抢购");
        }
        Long exists = query().eq("user_id", user.getId()).eq("voucher_id", voucherId).count();
        if (exists != null && exists > 0) {
            return Result.fail("已购买过该优惠券");
        }
        long orderId = redisIdWorker.nextId("order");
        VoucherOrder order = new VoucherOrder()
                .setId(orderId)
                .setUserId(user.getId())
                .setVoucherId(voucherId)
                .setPayType(1)
                .setStatus(ORDER_PAID)
                .setPayTime(LocalDateTime.now())
                .setRedeemCode(RandomUtil.randomNumbers(8));
        try {
            save(order);
        } catch (DuplicateKeyException e) {
            // 并发重复购买：唯一索引 uk_user_voucher 兜底
            return Result.fail("已购买过该优惠券");
        }
        return Result.ok(String.valueOf(orderId));
    }

    @Override
    public Result queryMyOrders(Integer current, Integer pageSize, Integer status) {
        UserDTO user = requireLogin();
        if (user == null) {
            return Result.fail("请先登录");
        }
        int page = current == null || current < 1 ? 1 : current;
        int size = pageSize == null ? 10 : Math.max(1, Math.min(pageSize, 50));
        List<VoucherOrderVO> list = getBaseMapper()
                .selectMyOrders(user.getId(), status, (page - 1) * size, size);
        return Result.ok(list);
    }

    @Override
    public Result getOrderDetail(Long id) {
        UserDTO user = requireLogin();
        if (user == null) {
            return Result.fail("请先登录");
        }
        VoucherOrderVO vo = getBaseMapper().selectOrderVOById(id);
        if (vo == null) {
            return Result.fail("订单不存在");
        }
        if (!user.getId().equals(vo.getUserId()) && !isAdmin(user)) {
            return Result.fail("无权查看该订单");
        }
        return Result.ok(vo);
    }

    @Override
    public Result useOrder(Long id) {
        UserDTO user = requireLogin();
        if (user == null) {
            return Result.fail("请先登录");
        }
        VoucherOrder order = getById(id);
        if (order == null) {
            return Result.fail("订单不存在");
        }
        if (!user.getId().equals(order.getUserId()) && !isAdmin(user)) {
            return Result.fail("无权操作该订单");
        }
        if (Integer.valueOf(ORDER_USED).equals(order.getStatus())) {
            return Result.fail("订单已核销");
        }
        if (!Integer.valueOf(ORDER_PAID).equals(order.getStatus())) {
            return Result.fail("当前订单状态不可核销");
        }
        boolean updated = lambdaUpdate()
                .set(VoucherOrder::getStatus, ORDER_USED)
                .set(VoucherOrder::getUseTime, LocalDateTime.now())
                .eq(VoucherOrder::getId, id)
                .eq(VoucherOrder::getStatus, ORDER_PAID)
                .update();
        if (!updated) {
            return Result.fail("订单状态已变化，请刷新后重试");
        }
        return Result.ok();
    }

    @Override
    @Transactional
    public Result cancelOrder(Long id) {
        UserDTO user = requireLogin();
        if (user == null) {
            return Result.fail("请先登录");
        }
        VoucherOrder order = getById(id);
        if (order == null) {
            return Result.fail("订单不存在");
        }
        if (!user.getId().equals(order.getUserId()) && !isAdmin(user)) {
            return Result.fail("无权操作该订单");
        }
        Integer oldStatus = order.getStatus();
        boolean wasUnpaid = Integer.valueOf(ORDER_UNPAID).equals(oldStatus);
        boolean wasPaid = Integer.valueOf(ORDER_PAID).equals(oldStatus);
        if (!wasUnpaid && !wasPaid) {
            return Result.fail("当前订单状态不可取消或退款");
        }
        int newStatus = wasUnpaid ? ORDER_CANCELED : ORDER_REFUNDED;
        boolean updated = lambdaUpdate()
                .set(VoucherOrder::getStatus, newStatus)
                .set(wasPaid, VoucherOrder::getRefundTime, LocalDateTime.now())
                .eq(VoucherOrder::getId, id)
                .eq(VoucherOrder::getStatus, oldStatus)
                .update();
        if (!updated) {
            return Result.fail("订单状态已变化，请刷新后重试");
        }
        // 已支付的秒杀券退款时回补库存（保留 seckill:order 集合，避免绕过一人一单）
        if (wasPaid) {
            Voucher voucher = voucherService.getById(order.getVoucherId());
            if (voucher != null && Integer.valueOf(1).equals(voucher.getType())) {
                seckillVoucherService.update()
                        .setSql("stock = stock + 1")
                        .eq("voucher_id", voucher.getId())
                        .update();
                String stockKey = SECKILL_STOCK_KEY + voucher.getId();
                if (Boolean.TRUE.equals(stringRedisTemplate.hasKey(stockKey))) {
                    stringRedisTemplate.opsForValue().increment(stockKey);
                }
            }
        }
        return Result.ok();
    }

    private UserDTO requireLogin() {
        return UserHolder.getUser();
    }

    private boolean isAdmin(UserDTO user) {
        return user.getRole() != null && user.getRole() >= AdminInterceptor.ROLE_ADMIN;
    }
}
