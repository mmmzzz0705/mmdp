-- ------------------------------------------------------------
-- 升级脚本：登录方式由「手机号 + 验证码」改为「邮箱 + 验证码 / 密码」
-- 适用于已存在的 hmdp 库，全新初始化直接用 hmdp.sql 即可
-- 执行：mysql -uroot -p"$MYSQL_PASSWORD" --default-character-set=utf8mb4 hmdp < migration_v2_email.sql
-- ------------------------------------------------------------

-- 1. 手机号改为可空（邮箱注册的用户没有手机号）
ALTER TABLE `tb_user`
    MODIFY COLUMN `phone` varchar(11) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '手机号码';

-- 2. 新增邮箱字段与唯一索引
ALTER TABLE `tb_user`
    ADD COLUMN `email` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '邮箱，登录账号' AFTER `update_time`;

ALTER TABLE `tb_user`
    ADD UNIQUE INDEX `uk_email`(`email`) USING BTREE;

-- 3. 存量用户用「手机号@hmdp.local」占位
UPDATE `tb_user` SET `email` = CONCAT(`phone`, '@hmdp.local') WHERE `email` IS NULL AND `phone` IS NOT NULL;
