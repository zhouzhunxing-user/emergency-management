-- WP-12 应急资源整改：事件关联、人员离岗与任务占用、运力与分类字段、技术保障标记、资源共享菜单。

-- R-13 删除废弃的本月使用量字段，页面统一使用按出库与调拨实时计算的值
ALTER TABLE `emg_resource_material`
    ADD COLUMN `ref_price` decimal(12,2) DEFAULT NULL COMMENT '参考单价（元）' AFTER `batch_no`,
    DROP COLUMN `month_use`;

-- R-03 人员离岗截止日期与任务占用
ALTER TABLE `emg_resource_rescue_staff`
    ADD COLUMN `leave_end_date` date     DEFAULT NULL COMMENT '离岗截止日期' AFTER `staff_status`,
    ADD COLUMN `task_busy`      tinyint  NOT NULL DEFAULT 0 COMMENT '任务占用：1是，0否' AFTER `leave_end_date`;

-- R-08 运输企业类型与班线
ALTER TABLE `emg_resource_transport_company`
    ADD COLUMN `company_type` varchar(30)  DEFAULT NULL COMMENT '企业类型：客货运输/固定班线旅游客车' AFTER `credit_code`,
    ADD COLUMN `routes`       varchar(300) DEFAULT NULL COMMENT '固定班线' AFTER `company_type`;

-- R-08 驾驶员技能分类
ALTER TABLE `emg_resource_transport_driver`
    ADD COLUMN `skill_type` varchar(100) DEFAULT NULL COMMENT '技能分类' AFTER `license_type`;

-- R-11 技术保障资源标记
ALTER TABLE `emg_resource_category`
    ADD COLUMN `tech_support` tinyint NOT NULL DEFAULT 0 COMMENT '技术保障分类：1是，0否' AFTER `unit_hint`;

-- R-04 出入库单、调拨单关联事件
ALTER TABLE `emg_resource_stock_move`
    ADD COLUMN `event_id` bigint DEFAULT NULL COMMENT '关联事件ID' AFTER `warehouse_id`,
    ADD KEY `idx_resource_move_event` (`event_id`);

ALTER TABLE `emg_resource_transfer`
    ADD COLUMN `event_id` bigint DEFAULT NULL COMMENT '关联事件ID' AFTER `to_material_id`,
    ADD KEY `idx_resource_transfer_event` (`event_id`);

-- R-10 资源共享拆为独立菜单，原共享按钮挂到新菜单下
INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`)
VALUES (7340, 20, 5, '资源共享', 'M', '/resource/share', 'resource/ResourceShareView', 'resource:share:view', 'Share', 1, 1);

INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
VALUES (7345, 7310, 45, '查看驾驶员完整电话', 'F', 'resource:transport:phone', 0, 1);

UPDATE `sys_menu` SET `parent_id` = 7340 WHERE `menu_id` IN (7375, 7376);

-- 角色授权：管理员与值班长可查看、导出与维护规则；值班员仅可查看
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id
FROM `sys_role` r
         JOIN `sys_menu` m
WHERE r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN')
  AND m.menu_id IN (7340, 7345)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id
FROM `sys_role` r
         JOIN `sys_menu` m
WHERE r.role_code = 'DUTY_LEADER'
  AND m.menu_id IN (7340, 7345)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id
FROM `sys_role` r
         JOIN `sys_menu` m
WHERE r.role_code = 'DUTY_OPERATOR'
  AND m.menu_id = 7340
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);
