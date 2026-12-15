-- V157 菜单管理与字典管理多租户化：平台模板 + 本机构独立覆盖 + 上级只读查看。
-- 说明：本脚本全部语句可重复执行（幂等）。

-- 1) 机构级菜单覆盖表（不设 deleted 列，恢复默认直接物理删除，避免唯一键冲突）
CREATE TABLE IF NOT EXISTS `sys_org_menu_override` (
  `override_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '覆盖记录ID',
  `org_id` BIGINT NOT NULL COMMENT '机构ID（>0）',
  `menu_id` BIGINT NOT NULL COMMENT '关联平台菜单ID',
  `menu_name` VARCHAR(50) DEFAULT NULL COMMENT '本机构自定义菜单名称（NULL表示继承默认）',
  `sort_order` INT DEFAULT NULL COMMENT '本机构自定义排序（NULL表示继承默认）',
  `icon` VARCHAR(100) DEFAULT NULL COMMENT '本机构自定义图标（NULL表示继承默认）',
  `visible` INT DEFAULT NULL COMMENT '本机构自定义可见性：1显示0隐藏（NULL表示继承默认）',
  `status` INT DEFAULT NULL COMMENT '本机构自定义状态：1启用0停用（NULL表示继承默认）',
  `create_by` BIGINT DEFAULT NULL COMMENT '创建者',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by` BIGINT DEFAULT NULL COMMENT '更新者',
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`override_id`),
  UNIQUE KEY `uk_org_menu_override` (`org_id`, `menu_id`),
  KEY `idx_org_menu_override_org` (`org_id`),
  KEY `idx_org_menu_override_menu` (`menu_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='系统-机构级菜单覆盖配置';

-- 2) 升级 sys_dict_data 支持多租户（org_id = 0 平台公共模板，org_id > 0 机构覆盖/自定义项）
-- 2.1 新增 org_id 列（放在 dict_data_id 之后）
SET @v157_dict_org_col_exists = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_dict_data'
    AND COLUMN_NAME = 'org_id'
);
SET @v157_sql = IF(
  @v157_dict_org_col_exists = 0,
  'ALTER TABLE `sys_dict_data` ADD COLUMN `org_id` BIGINT NOT NULL DEFAULT 0 COMMENT ''0=平台公共默认项，>0=机构自定义或覆盖项'' AFTER `dict_data_id`',
  'SELECT 1'
);
PREPARE v157_stmt FROM @v157_sql;
EXECUTE v157_stmt;
DEALLOCATE PREPARE v157_stmt;

-- 2.2 替换唯一索引 uk_sys_dict_data_type_value 为 uk_sys_dict_data_org_type_value (org_id, dict_type, dict_value)
SET @v157_old_idx_exists = (
  SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_dict_data'
    AND INDEX_NAME = 'uk_sys_dict_data_type_value'
);
SET @v157_sql = IF(
  @v157_old_idx_exists > 0,
  'ALTER TABLE `sys_dict_data` DROP INDEX `uk_sys_dict_data_type_value`',
  'SELECT 1'
);
PREPARE v157_stmt FROM @v157_sql;
EXECUTE v157_stmt;
DEALLOCATE PREPARE v157_stmt;

SET @v157_new_uk_exists = (
  SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_dict_data'
    AND INDEX_NAME = 'uk_sys_dict_data_org_type_value'
);
SET @v157_sql = IF(
  @v157_new_uk_exists = 0,
  'ALTER TABLE `sys_dict_data` ADD UNIQUE KEY `uk_sys_dict_data_org_type_value` (`org_id`, `dict_type`, `dict_value`)',
  'SELECT 1'
);
PREPARE v157_stmt FROM @v157_sql;
EXECUTE v157_stmt;
DEALLOCATE PREPARE v157_stmt;

SET @v157_org_idx_exists = (
  SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_dict_data'
    AND INDEX_NAME = 'idx_sys_dict_data_org'
);
SET @v157_sql = IF(
  @v157_org_idx_exists = 0,
  'ALTER TABLE `sys_dict_data` ADD INDEX `idx_sys_dict_data_org` (`org_id`)',
  'SELECT 1'
);
PREPARE v157_stmt FROM @v157_sql;
EXECUTE v157_stmt;
DEALLOCATE PREPARE v157_stmt;

-- 3) 恢复各机构管理员（BUSINESS_ADMIN）对本机构菜单覆写与字典数据的维护权限
--    仅授予菜单查看与本级覆写编辑（64/3301），不授予新增/删除菜单（3300/3302）；
--    授予字典查看与字典数据维护（65/3400/3401/3402）。DUTY_LEADER、DUTY_OPERATOR、SYS_ADMIN 不变。
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
         JOIN `sys_menu` m ON m.`deleted` = 0 AND m.`status` = 1
WHERE r.`deleted` = 0
  AND r.`status` = 1
  AND r.`role_code` = 'BUSINESS_ADMIN'
  AND m.`menu_id` IN (64, 3301, 65, 3400, 3401, 3402);
