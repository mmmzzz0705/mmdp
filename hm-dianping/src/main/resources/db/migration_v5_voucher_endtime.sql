-- ============================================================
-- 迁移 v5：把演示秒杀券（voucher_id=10）的有效期延长至 2026-12-30
-- 幂等：可重复执行，已是目标值时跳过 UPDATE。
-- 执行：
--   mysql -uroot -p"$MYSQL_PASSWORD" --default-character-set=utf8mb4 hmdp \
--     < hm-dianping/src/main/resources/db/migration_v5_voucher_endtime.sql
--
-- 注意：执行后必须同步延长 Redis 库存 key 的 TTL。
-- VoucherServiceImpl.addSeckillVoucher 按 end_time + 7 天设置
-- seckill:stock:10 的过期时间；原券 2026-12-16 到期（key 约 12-23 过期），
-- key 过期后 seckill.lua 会把库存当 0 处理，券会直接售罄。
--   redis-cli EXPIRE seckill:stock:10 2592000
-- （30 天，覆盖 2026-12-30 活动结束 + 7 天缓冲）
-- ============================================================

UPDATE tb_seckill_voucher
SET end_time = '2026-12-30 23:59:59'
WHERE voucher_id = 10
  AND (end_time IS NULL OR end_time <> '2026-12-30 23:59:59');

-- 执行后核对：end_time 应为 2026-12-30 23:59:59
SELECT v.id, v.shop_id, v.title, s.begin_time, s.end_time, s.stock
FROM tb_voucher v
LEFT JOIN tb_seckill_voucher s ON s.voucher_id = v.id
WHERE v.id = 10;
