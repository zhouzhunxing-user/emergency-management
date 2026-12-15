-- V156 系统管理权限边界收口、基础数据清理与三类角色默认权限对齐。
-- 表分类：sys_ 平台系统表，仅做基础数据清理与角色授权基线对齐，不修改表结构。
-- 说明：本脚本全部语句可重复执行（幂等）。

-- 1) 修复 11 组重复手机号：prov_o02 ~ prov_o12 依次使用 13900001102 ~ 13900001112
UPDATE `sys_user`
SET `phone` = CASE `user_id`
                  WHEN 11002 THEN '13900001102'
                  WHEN 11003 THEN '13900001103'
                  WHEN 11004 THEN '13900001104'
                  WHEN 11005 THEN '13900001105'
                  WHEN 11006 THEN '13900001106'
                  WHEN 11007 THEN '13900001107'
                  WHEN 11008 THEN '13900001108'
                  WHEN 11009 THEN '13900001109'
                  WHEN 11010 THEN '13900001110'
                  WHEN 11011 THEN '13900001111'
                  WHEN 11012 THEN '13900001112'
              END
WHERE `user_id` BETWEEN 11002 AND 11012;

-- 2) 清理已逻辑删除的联调测试脏数据
-- 2.1 清理已逻辑删除角色残留的菜单授权孤儿记录
DELETE rm
FROM `sys_role_menu` rm
         JOIN `sys_role` r ON r.`role_id` = rm.`role_id`
WHERE r.`deleted` = 1;

-- 2.2 物理删除联调测试角色、测试机构与测试按钮
DELETE FROM `sys_role` WHERE `role_id` IN (2016, 2017, 2018, 2019) AND `deleted` = 1;
DELETE FROM `sys_org` WHERE `org_id` = 7 AND `deleted` = 1;
DELETE FROM `sys_menu` WHERE `menu_id` = 3503 AND `deleted` = 1;

-- 3) 清理已废弃的「新增机构」幽灵权限（后端禁止手工新建机构、前端已移除按钮）
DELETE FROM `sys_role_menu` WHERE `menu_id` = 3100;
DELETE FROM `sys_menu` WHERE `menu_id` = 3100;

-- 4) 对齐平台超管与三类业务角色的默认权限

-- 4.1 SYS_ADMIN：拥有除交接班 4 个值班长专用办理按钮外的全部有效菜单与按钮权限
DELETE rm
FROM `sys_role_menu` rm
         JOIN `sys_role` r ON r.`role_id` = rm.`role_id`
WHERE r.`deleted` = 0
  AND r.`role_code` = 'SYS_ADMIN'
  AND rm.`menu_id` IN (2400, 2401, 2402, 2404);

INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
         JOIN `sys_menu` m ON m.`deleted` = 0 AND m.`status` = 1
WHERE r.`deleted` = 0
  AND r.`role_code` = 'SYS_ADMIN'
  AND m.`menu_id` NOT IN (2400, 2401, 2402, 2404);

-- 4.2 BUSINESS_ADMIN（全部机构）：收回平台级配置权限与值班长专用交接班办理按钮
--     菜单管理整块 64/3300/3301/3302、字典管理整块 65/3400/3401/3402、
--     删除机构 3102、全局考勤同步批次 1804、平台级定时任务 7514、交接班办理按钮 2400/2401/2402/2404
DELETE rm
FROM `sys_role_menu` rm
         JOIN `sys_role` r ON r.`role_id` = rm.`role_id`
WHERE r.`deleted` = 0
  AND r.`role_code` = 'BUSINESS_ADMIN'
  AND rm.`menu_id` IN (64, 3300, 3301, 3302, 65, 3400, 3401, 3402,
                       3102, 1804, 7514, 2400, 2401, 2402, 2404);

-- 4.3 DUTY_LEADER / DUTY_OPERATOR（全部机构）：保持现有完整权限不变，防御性清理平台级权限与越级办理按钮
DELETE rm
FROM `sys_role_menu` rm
         JOIN `sys_role` r ON r.`role_id` = rm.`role_id`
WHERE r.`deleted` = 0
  AND r.`role_code` IN ('DUTY_LEADER', 'DUTY_OPERATOR')
  AND rm.`menu_id` IN (64, 65, 3300, 3301, 3302, 3400, 3401, 3402,
                       3100, 3102, 1804, 7514);

DELETE rm
FROM `sys_role_menu` rm
         JOIN `sys_role` r ON r.`role_id` = rm.`role_id`
WHERE r.`deleted` = 0
  AND r.`role_code` = 'DUTY_OPERATOR'
  AND rm.`menu_id` IN (2400, 2401, 2402, 2404);
