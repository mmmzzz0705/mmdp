-- ============================================================
-- 幂等迁移 v7：角色权限 / 订单核销码 / 评价 / 通知 / 收藏 / 上传归属 / 查询索引
-- 执行：mysql -uroot -p"$MYSQL_PASSWORD" --default-character-set=utf8mb4 hmdp < migration_v7_features.sql
-- 说明：MySQL 8 不支持 ADD COLUMN IF NOT EXISTS，这里用 information_schema + 预处理语句实现幂等。
-- ============================================================

-- 1. tb_user.role：0 普通用户，1 商家，2 管理员
SET @sql = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE tb_user ADD COLUMN role TINYINT NOT NULL DEFAULT 0 COMMENT ''角色：0普通用户 1商家 2管理员''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_user' AND COLUMN_NAME = 'role'
);
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2. tb_voucher_order.redeem_code：核销码
SET @sql = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE tb_voucher_order ADD COLUMN redeem_code VARCHAR(16) NULL COMMENT ''核销码''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_voucher_order' AND COLUMN_NAME = 'redeem_code'
);
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 3. 商户评价
CREATE TABLE IF NOT EXISTS `tb_shop_review` (
  `id` bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `shop_id` bigint UNSIGNED NOT NULL COMMENT '商户id',
  `user_id` bigint UNSIGNED NOT NULL COMMENT '评价用户id',
  `order_id` bigint NOT NULL COMMENT '关联订单id（一笔已核销订单只能评价一次）',
  `score` tinyint UNSIGNED NOT NULL COMMENT '总体评分 1~5',
  `taste_score` tinyint UNSIGNED NULL DEFAULT NULL COMMENT '口味评分 1~5',
  `env_score` tinyint UNSIGNED NULL DEFAULT NULL COMMENT '环境评分 1~5',
  `service_score` tinyint UNSIGNED NULL DEFAULT NULL COMMENT '服务评分 1~5',
  `content` varchar(1024) NOT NULL DEFAULT '' COMMENT '评价内容',
  `images` varchar(2048) NOT NULL DEFAULT '' COMMENT '图片，逗号分隔',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '0正常 1隐藏',
  `create_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_review_order` (`order_id`),
  KEY `idx_review_shop` (`shop_id`, `create_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商户评价表';

-- 4. 站内通知
CREATE TABLE IF NOT EXISTS `tb_notification` (
  `id` bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` bigint UNSIGNED NOT NULL COMMENT '接收人',
  `from_user_id` bigint UNSIGNED NULL DEFAULT NULL COMMENT '触发人',
  `type` varchar(16) NOT NULL COMMENT 'like/comment/follow/system',
  `content` varchar(255) NOT NULL DEFAULT '' COMMENT '通知文案',
  `target_id` bigint NULL DEFAULT NULL COMMENT '关联目标id（笔记id/用户id等）',
  `is_read` tinyint NOT NULL DEFAULT 0 COMMENT '0未读 1已读',
  `create_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_notify_user` (`user_id`, `is_read`, `create_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '站内通知表';

-- 5. 收藏（商户/笔记）
CREATE TABLE IF NOT EXISTS `tb_favorite` (
  `id` bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` bigint UNSIGNED NOT NULL COMMENT '用户id',
  `target_type` tinyint NOT NULL COMMENT '1商户 2笔记',
  `target_id` bigint UNSIGNED NOT NULL COMMENT '目标id',
  `create_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fav_user_target` (`user_id`, `target_type`, `target_id`),
  KEY `idx_fav_target` (`target_type`, `target_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '收藏表';

-- 6. 上传文件归属（用于删除鉴权）
CREATE TABLE IF NOT EXISTS `tb_upload` (
  `id` bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` bigint UNSIGNED NOT NULL COMMENT '上传人',
  `path` varchar(255) NOT NULL COMMENT '相对路径，如 blogs/a/b/uuid.png',
  `create_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_upload_path` (`path`),
  KEY `idx_upload_user` (`user_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '上传文件归属表';

-- 7. 查询索引（不存在才创建）
SET @sql = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE tb_blog ADD INDEX idx_blog_shop (shop_id)', 'SELECT 1')
    FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_blog' AND INDEX_NAME = 'idx_blog_shop');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE tb_blog ADD INDEX idx_blog_user (user_id)', 'SELECT 1')
    FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_blog' AND INDEX_NAME = 'idx_blog_user');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE tb_blog_comments ADD INDEX idx_comment_blog (blog_id)', 'SELECT 1')
    FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_blog_comments' AND INDEX_NAME = 'idx_comment_blog');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE tb_voucher ADD INDEX idx_voucher_shop (shop_id)', 'SELECT 1')
    FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_voucher' AND INDEX_NAME = 'idx_voucher_shop');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
