-- 应急资源收尾：物资导入、盘点方法与盘点人、历史记录保护。

ALTER TABLE `emg_resource_stock_check`
    ADD COLUMN `check_method` varchar(20) NOT NULL DEFAULT 'FULL' COMMENT '盘点方法 FULL全盘/SAMPLE抽盘' AFTER `check_date`,
    ADD COLUMN `assignee` varchar(50) DEFAULT NULL COMMENT '盘点负责人' AFTER `checker`;

INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
VALUES (7367, 7320, 17, '导入物资', 'F', 'resource:material:import', 1, 1);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id FROM `sys_role` r JOIN `sys_menu` m
WHERE r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN')
  AND m.menu_id = 7367
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);
