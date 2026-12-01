-- 值班安排：班组、组长、月度排班和排班单元格。

CREATE TABLE `emg_duty_group` (
    `group_id`    bigint       NOT NULL AUTO_INCREMENT COMMENT '班组ID',
    `org_id`      bigint       NOT NULL COMMENT '所属机构ID',
    `group_name`  varchar(100) NOT NULL COMMENT '班组名称',
    `leader_id`   bigint                DEFAULT NULL COMMENT '组长用户ID',
    `sort_order`  int          NOT NULL DEFAULT 0 COMMENT '排序',
    `status`      int          NOT NULL DEFAULT 1 COMMENT '状态：1启用，0停用',
    `remark`      varchar(500)          DEFAULT NULL COMMENT '备注',
    `create_by`   bigint                DEFAULT NULL COMMENT '创建者',
    `create_time` datetime              DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint                DEFAULT NULL COMMENT '更新者',
    `update_time` datetime              DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除：0否，1是',
    PRIMARY KEY (`group_id`) USING BTREE,
    KEY `idx_duty_group_org` (`org_id`),
    KEY `idx_duty_group_leader` (`leader_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-班组';

CREATE TABLE `emg_duty_group_member` (
    `group_id`   bigint NOT NULL COMMENT '班组ID',
    `user_id`    bigint NOT NULL COMMENT '用户ID',
    `sort_order` int    NOT NULL DEFAULT 0 COMMENT '组内排序',
    PRIMARY KEY (`group_id`, `user_id`) USING BTREE,
    KEY `idx_duty_group_member_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-班组成员';

CREATE TABLE `emg_duty_schedule` (
    `schedule_id`    bigint      NOT NULL AUTO_INCREMENT COMMENT '排班ID',
    `org_id`         bigint      NOT NULL COMMENT '所属机构ID',
    `schedule_month` varchar(7)  NOT NULL COMMENT '排班月份 yyyy-MM',
    `status`         varchar(20) NOT NULL DEFAULT 'DRAFT' COMMENT '状态：DRAFT草稿，PUBLISHED已发布',
    `create_by`      bigint               DEFAULT NULL COMMENT '创建者',
    `create_time`    datetime             DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`      bigint               DEFAULT NULL COMMENT '更新者',
    `update_time`    datetime             DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`        int         NOT NULL DEFAULT 0 COMMENT '是否删除：0否，1是',
    PRIMARY KEY (`schedule_id`) USING BTREE,
    UNIQUE KEY `uk_duty_schedule_org_month` (`org_id`, `schedule_month`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-月度排班';

CREATE TABLE `emg_duty_schedule_cell` (
    `cell_id`     bigint NOT NULL AUTO_INCREMENT COMMENT '排班单元ID',
    `schedule_id` bigint NOT NULL COMMENT '排班ID',
    `duty_date`   date   NOT NULL COMMENT '值班日期',
    `shift_id`    bigint NOT NULL COMMENT '班次ID',
    `group_id`    bigint NOT NULL COMMENT '班组ID',
    `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`cell_id`) USING BTREE,
    UNIQUE KEY `uk_duty_cell_date_shift` (`schedule_id`, `duty_date`, `shift_id`),
    KEY `idx_duty_cell_group` (`group_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-排班单元格';

INSERT INTO `emg_duty_shift`
(`org_id`, `shift_name`, `start_time`, `end_time`, `cross_day`, `sort_order`, `status`)
SELECT o.`org_id`, '备勤', '00:00:00', '23:59:59', 0, 3, 1
FROM `sys_org` o
WHERE o.`deleted` = 0
  AND NOT EXISTS (
      SELECT 1 FROM `emg_duty_shift` s
      WHERE s.`org_id` = o.`org_id` AND s.`shift_name` = '备勤' AND s.`deleted` = 0
  );

INSERT INTO `emg_duty_group` (`org_id`, `group_name`, `leader_id`, `sort_order`, `status`)
SELECT t.`org_id`,
       CONCAT('监控', SUBSTRING('一二三', t.`rn`, 1), '组'),
       t.`user_id`,
       t.`rn`,
       1
FROM (
    SELECT `org_id`, `user_id`,
           ROW_NUMBER() OVER (PARTITION BY `org_id` ORDER BY `user_id`) AS `rn`
    FROM `sys_user`
    WHERE `deleted` = 0 AND `status` = 1 AND `org_id` IS NOT NULL
) t
WHERE t.`rn` <= 3;

INSERT INTO `emg_duty_group_member` (`group_id`, `user_id`, `sort_order`)
SELECT `group_id`, `leader_id`, 1
FROM `emg_duty_group`
WHERE `leader_id` IS NOT NULL;

INSERT INTO `sys_menu`
(`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`, `is_cache`)
VALUES
(17, 10, 1, '值班安排', 'M', '/duty/schedule', 'duty/ScheduleView', 'emg:duty:schedule:list', 'Calendar', 1, 1, 1),
(1700, 17, 1, '生成排班', 'F', NULL, NULL, 'emg:duty:schedule:generate', NULL, 0, 1, 0),
(1701, 17, 2, '调整排班', 'F', NULL, NULL, 'emg:duty:schedule:edit', NULL, 0, 1, 0),
(1702, 17, 3, '发布排班', 'F', NULL, NULL, 'emg:duty:schedule:publish', NULL, 0, 1, 0),
(1703, 17, 4, '撤回排班', 'F', NULL, NULL, 'emg:duty:schedule:withdraw', NULL, 0, 1, 0),
(1704, 17, 5, '设置组长', 'F', NULL, NULL, 'emg:duty:schedule:leader', NULL, 0, 1, 0);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`deleted` = 0 AND r.`status` = 1
  AND m.`menu_id` = 17
  AND r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER');

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`deleted` = 0 AND r.`status` = 1
  AND m.`menu_id` IN (1700, 1701, 1702, 1704)
  AND r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN');

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, 1703
FROM `sys_role` r
WHERE r.`deleted` = 0 AND r.`status` = 1
  AND r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN');
