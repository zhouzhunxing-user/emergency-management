-- 排班班次快照，以及班组与人员维护按钮。

CREATE TABLE `emg_duty_schedule_shift` (
    `schedule_id` bigint NOT NULL COMMENT '排班ID',
    `shift_id`    bigint NOT NULL COMMENT '班次ID',
    `sort_order`  int    NOT NULL DEFAULT 0 COMMENT '当月班次顺序',
    PRIMARY KEY (`schedule_id`, `shift_id`) USING BTREE,
    KEY `idx_duty_schedule_shift_shift` (`shift_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-月度排班班次快照';

INSERT INTO `emg_duty_schedule_shift` (`schedule_id`, `shift_id`, `sort_order`)
SELECT c.`schedule_id`, c.`shift_id`,
       ROW_NUMBER() OVER (PARTITION BY c.`schedule_id` ORDER BY c.`shift_id`) - 1
FROM (
    SELECT DISTINCT `schedule_id`, `shift_id`
    FROM `emg_duty_schedule_cell`
) c;

INSERT INTO `sys_menu`
(`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`, `is_cache`)
VALUES
(7007, 70, 8, '新增班组', 'F', NULL, NULL, 'emg:config:duty:group:create', NULL, 0, 1, 0),
(7008, 70, 9, '编辑班组', 'F', NULL, NULL, 'emg:config:duty:group:edit', NULL, 0, 1, 0),
(7009, 70, 10, '删除班组', 'F', NULL, NULL, 'emg:config:duty:group:delete', NULL, 0, 1, 0);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`deleted` = 0 AND r.`status` = 1
  AND r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN')
  AND m.`menu_id` IN (7007, 7008, 7009);
