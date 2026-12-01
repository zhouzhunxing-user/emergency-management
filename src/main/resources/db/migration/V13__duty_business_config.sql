-- 业务配置首批：值守班次、考勤规则、特殊日期，并接入独立业务配置入口。

CREATE TABLE `emg_duty_shift` (
    `shift_id`    bigint       NOT NULL AUTO_INCREMENT COMMENT '班次ID',
    `org_id`      bigint       NOT NULL COMMENT '所属机构ID',
    `shift_name`  varchar(100) NOT NULL COMMENT '班次名称',
    `start_time`  time         NOT NULL COMMENT '开始时间',
    `end_time`    time         NOT NULL COMMENT '结束时间',
    `cross_day`   tinyint      NOT NULL DEFAULT 0 COMMENT '是否跨天：1是，0否',
    `sort_order`  int          NOT NULL DEFAULT 0 COMMENT '排序',
    `status`      int          NOT NULL DEFAULT 1 COMMENT '状态：1启用，0停用',
    `remark`      varchar(500)          DEFAULT NULL COMMENT '备注',
    `create_by`   bigint                DEFAULT NULL COMMENT '创建者',
    `create_time` datetime              DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint                DEFAULT NULL COMMENT '更新者',
    `update_time` datetime              DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除：0否，1是',
    PRIMARY KEY (`shift_id`) USING BTREE,
    KEY `idx_duty_shift_org` (`org_id`),
    KEY `idx_duty_shift_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-班次配置';

CREATE TABLE `emg_duty_attendance_rule` (
    `rule_id`                 bigint      NOT NULL AUTO_INCREMENT COMMENT '规则ID',
    `org_id`                  bigint      NOT NULL COMMENT '所属机构ID',
    `late_tolerance_minutes`  int         NOT NULL DEFAULT 10 COMMENT '迟到容忍分钟数',
    `early_tolerance_minutes` int         NOT NULL DEFAULT 10 COMMENT '早退容忍分钟数',
    `work_hours_per_day`      decimal(4, 1) NOT NULL DEFAULT 8.0 COMMENT '每日工作时长',
    `overtime_monthly_limit`  int         NOT NULL DEFAULT 36 COMMENT '月度加班上限（小时）',
    `checkin_required`        tinyint     NOT NULL DEFAULT 1 COMMENT '是否要求签到：1是，0否',
    `reminder_enabled`        tinyint     NOT NULL DEFAULT 1 COMMENT '是否启用考勤提醒：1是，0否',
    `create_by`               bigint               DEFAULT NULL COMMENT '创建者',
    `create_time`             datetime             DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`               bigint               DEFAULT NULL COMMENT '更新者',
    `update_time`             datetime             DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`                 int         NOT NULL DEFAULT 0 COMMENT '是否删除：0否，1是',
    PRIMARY KEY (`rule_id`) USING BTREE,
    UNIQUE KEY `uk_duty_attendance_org` (`org_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-考勤规则';

CREATE TABLE `emg_duty_special_date` (
    `special_date_id` bigint      NOT NULL AUTO_INCREMENT COMMENT '特殊日期ID',
    `org_id`          bigint      NOT NULL COMMENT '所属机构ID',
    `special_date`    date        NOT NULL COMMENT '日期',
    `date_name`       varchar(100) NOT NULL COMMENT '日期名称',
    `date_type`       varchar(20) NOT NULL COMMENT '类型：WORKDAY工作日，REST休息日',
    `remark`          varchar(500)         DEFAULT NULL COMMENT '备注',
    `status`          int         NOT NULL DEFAULT 1 COMMENT '状态：1启用，0停用',
    `create_by`       bigint               DEFAULT NULL COMMENT '创建者',
    `create_time`     datetime             DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`       bigint               DEFAULT NULL COMMENT '更新者',
    `update_time`     datetime             DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`         int         NOT NULL DEFAULT 0 COMMENT '是否删除：0否，1是',
    PRIMARY KEY (`special_date_id`) USING BTREE,
    KEY `idx_duty_special_date_org` (`org_id`),
    KEY `idx_duty_special_date_date` (`special_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-特殊日期';

INSERT INTO `emg_duty_shift` (`org_id`, `shift_name`, `start_time`, `end_time`, `cross_day`, `sort_order`, `status`)
SELECT `org_id`, '白班', '08:00:00', '20:00:00', 0, 1, 1
FROM `sys_org`
WHERE `deleted` = 0
UNION ALL
SELECT `org_id`, '夜班', '20:00:00', '08:00:00', 1, 2, 1
FROM `sys_org`
WHERE `deleted` = 0;

INSERT INTO `emg_duty_attendance_rule`
(`org_id`, `late_tolerance_minutes`, `early_tolerance_minutes`, `work_hours_per_day`,
 `overtime_monthly_limit`, `checkin_required`, `reminder_enabled`)
SELECT `org_id`, 10, 10, 8.0, 36, 1, 1
FROM `sys_org`
WHERE `deleted` = 0;

INSERT INTO `sys_menu`
(`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`, `is_cache`)
VALUES
(70, 0, 7, '业务配置', 'M', '/config', 'config/BusinessConfigView', 'emg:config:view', 'Tools', 1, 1, 0),
(7000, 70, 1, '新增班次', 'F', NULL, NULL, 'emg:config:duty:shift:create', NULL, 0, 1, 0),
(7001, 70, 2, '编辑班次', 'F', NULL, NULL, 'emg:config:duty:shift:edit', NULL, 0, 1, 0),
(7002, 70, 3, '删除班次', 'F', NULL, NULL, 'emg:config:duty:shift:delete', NULL, 0, 1, 0),
(7003, 70, 4, '保存考勤规则', 'F', NULL, NULL, 'emg:config:duty:rule:edit', NULL, 0, 1, 0),
(7004, 70, 5, '新增特殊日期', 'F', NULL, NULL, 'emg:config:duty:date:create', NULL, 0, 1, 0),
(7005, 70, 6, '编辑特殊日期', 'F', NULL, NULL, 'emg:config:duty:date:edit', NULL, 0, 1, 0),
(7006, 70, 7, '删除特殊日期', 'F', NULL, NULL, 'emg:config:duty:date:delete', NULL, 0, 1, 0);

UPDATE `sys_menu` SET `sort_order` = 8 WHERE `menu_id` = 60;

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT `r`.`role_id`, `m`.`menu_id`
FROM `sys_role` `r`
CROSS JOIN `sys_menu` `m`
WHERE `r`.`deleted` = 0
  AND `r`.`status` = 1
  AND `r`.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN')
  AND `m`.`menu_id` IN (70, 7000, 7001, 7002, 7003, 7004, 7005, 7006);
