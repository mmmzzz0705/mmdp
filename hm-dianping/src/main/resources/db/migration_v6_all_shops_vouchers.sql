-- ============================================================
-- 迁移 v6：给全部商户补券（每家 1 张普通券 + 1 张秒杀券）
-- 幂等：已有对应类型券的商户跳过，可重复执行。
-- 秒杀券有效期：2026-12-12 00:00:00 ~ 2026-12-30 23:59:59
-- 执行：
--   mysql -uroot -p"$MYSQL_PASSWORD" --default-character-set=utf8mb4 hmdp \
--     < hm-dianping/src/main/resources/db/migration_v6_all_shops_vouchers.sql
--
-- 执行后必须为所有秒杀券补 Redis 库存 key，否则 Lua 判定售罄：
--   for id in $(mysql -N -uroot -p"$MYSQL_PASSWORD" -D hmdp -e "SELECT id FROM tb_voucher WHERE type=1");
--   do redis-cli SET seckill:stock:$id 100 EX 2592000 NX; done
-- （NX 保证不覆盖已有库存，例如 id=10 的 99 张）
-- ============================================================

-- 1. 普通券（type=0）
INSERT INTO tb_voucher (shop_id, title, sub_title, rules, pay_value, actual_value, type, status, create_time, update_time)
SELECT s.id,
       '50元代金券',
       '周一至周日均可使用',
       '全场通用\n无需预约\n可无限叠加\n不兑现、不找零\n仅限堂食',
       4750, 5000, 0, 1, NOW(), NOW()
FROM tb_shop s
WHERE NOT EXISTS (
    SELECT 1 FROM tb_voucher v WHERE v.shop_id = s.id AND v.type = 0
);

-- 2. 秒杀券（type=1）
INSERT INTO tb_voucher (shop_id, title, sub_title, rules, pay_value, actual_value, type, status, create_time, update_time)
SELECT s.id,
       '50元代金券（限时秒杀）',
       '周一至周日均可使用',
       '全场通用\n无需预约\n可无限叠加\n不兑现、不找零\n仅限堂食',
       1000, 5000, 1, 1, NOW(), NOW()
FROM tb_shop s
WHERE NOT EXISTS (
    SELECT 1 FROM tb_voucher v WHERE v.shop_id = s.id AND v.type = 1
);

-- 3. 秒杀券明细：库存 100，有效期到 2026-12-30
INSERT INTO tb_seckill_voucher (voucher_id, stock, begin_time, end_time)
SELECT v.id, 100, '2026-12-12 00:00:00', '2026-12-30 23:59:59'
FROM tb_voucher v
LEFT JOIN tb_seckill_voucher sv ON sv.voucher_id = v.id
WHERE v.type = 1 AND sv.voucher_id IS NULL;

-- 4. 核对：商户数应为 134，普通券 134，秒杀券 134，秒杀明细 134
SELECT (SELECT COUNT(*) FROM tb_shop) AS shops,
       (SELECT COUNT(*) FROM tb_voucher WHERE type = 0) AS normal_vouchers,
       (SELECT COUNT(*) FROM tb_voucher WHERE type = 1) AS seckill_vouchers,
       (SELECT COUNT(*) FROM tb_seckill_voucher) AS seckill_rows;
