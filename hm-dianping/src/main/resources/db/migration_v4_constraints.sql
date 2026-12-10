-- ============================================================
-- 幂等迁移 v4：为关注表与订单表补业务唯一索引
-- 作用：数据库层兜底"一人一单 / 不可重复关注"，避免只靠应用锁。
-- 执行：mysql -uroot -p"$MYSQL_PASSWORD" hmdp < migration_v4_constraints.sql
-- ============================================================

-- 1. 清理历史重复数据（保留每组最早的一条）
DELETE FROM tb_follow
WHERE id NOT IN (
    SELECT keep_id FROM (
        SELECT MIN(id) AS keep_id FROM tb_follow GROUP BY user_id, follow_user_id
    ) t
);

DELETE FROM tb_voucher_order
WHERE id NOT IN (
    SELECT keep_id FROM (
        SELECT MIN(id) AS keep_id FROM tb_voucher_order GROUP BY user_id, voucher_id
    ) t
);

-- 2. 索引不存在时才创建，脚本可重复执行
SET @sql = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE tb_follow ADD UNIQUE INDEX uk_user_follow (user_id, follow_user_id)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'tb_follow'
      AND INDEX_NAME = 'uk_user_follow'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE tb_voucher_order ADD UNIQUE INDEX uk_user_voucher (user_id, voucher_id)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'tb_voucher_order'
      AND INDEX_NAME = 'uk_user_voucher'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
