-- 外部考勤接入：外部工号映射、考勤记录、同步日志和考勤页面。

ALTER TABLE `sys_user`
    ADD COLUMN `external_employee_no` varchar(100) DEFAULT NULL COMMENT '外部工号' AFTER `username`,
    ADD UNIQUE KEY `uk_sys_user_external_employee_no` (`external_employee_no`);

UPDATE `sys_user`
SET `external_employee_no` = CONCAT('EMP', LPAD(`user_id`, 4, '0'))
WHERE `external_employee_no` IS NULL;

CREATE TABLE `emg_duty_attendance` (
    `attendance_id`        bigint       NOT NULL AUTO_INCREMENT COMMENT '考勤ID',
    `org_id`               bigint       NOT NULL COMMENT '所属机构ID',
    `user_id`              bigint       NOT NULL COMMENT '用户ID',
    `external_employee_no` varchar(100) NOT NULL COMMENT '外部工号',
    `external_record_id`   varchar(100) NOT NULL COMMENT '外部考勤记录ID',
    `attendance_date`      date         NOT NULL COMMENT '考勤日期',
    `shift_name`           varchar(100)          DEFAULT NULL COMMENT '班次名称',
    `scheduled_start`      datetime              DEFAULT NULL COMMENT '应上班时间',
    `scheduled_end`        datetime              DEFAULT NULL COMMENT '应下班时间',
    `check_in_time`        datetime              DEFAULT NULL COMMENT '实际签到时间',
    `check_out_time`       datetime              DEFAULT NULL COMMENT '实际签退时间',
    `attendance_status`    varchar(20)  NOT NULL DEFAULT 'NORMAL' COMMENT '考勤状态：NORMAL/LATE/EARLY/ABSENT/LEAVE',
    `late_minutes`         int          NOT NULL DEFAULT 0 COMMENT '迟到分钟数',
    `early_minutes`        int          NOT NULL DEFAULT 0 COMMENT '早退分钟数',
    `work_minutes`         int          NOT NULL DEFAULT 0 COMMENT '工作分钟数',
    `exception_handled`    tinyint      NOT NULL DEFAULT 0 COMMENT '异常是否已处理：1是，0否',
    `exception_remark`     varchar(500)          DEFAULT NULL COMMENT '异常处理说明',
    `handled_by`           bigint                DEFAULT NULL COMMENT '处理人',
    `handled_time`         datetime              DEFAULT NULL COMMENT '处理时间',
    `external_updated_at`  datetime              DEFAULT NULL COMMENT '外部更新时间',
    `sync_time`            datetime              DEFAULT NULL COMMENT '接入时间',
    `raw_payload`          text                  DEFAULT NULL COMMENT '外部原始报文',
    `create_time`          datetime              DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`          datetime              DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`              int          NOT NULL DEFAULT 0 COMMENT '是否删除：0否，1是',
    PRIMARY KEY (`attendance_id`) USING BTREE,
    UNIQUE KEY `uk_attendance_external_record` (`external_record_id`),
    KEY `idx_attendance_org_date` (`org_id`, `attendance_date`),
    KEY `idx_attendance_user_date` (`user_id`, `attendance_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-员工考勤';

CREATE TABLE `emg_duty_attendance_sync_log` (
    `sync_log_id`   bigint       NOT NULL AUTO_INCREMENT COMMENT '同步日志ID',
    `batch_no`      varchar(100) NOT NULL COMMENT '批次号',
    `source`        varchar(50)  NOT NULL DEFAULT 'EXTERNAL' COMMENT '来源',
    `total_count`   int          NOT NULL DEFAULT 0 COMMENT '总条数',
    `success_count` int          NOT NULL DEFAULT 0 COMMENT '成功条数',
    `failed_count`  int          NOT NULL DEFAULT 0 COMMENT '失败条数',
    `message`       varchar(1000)         DEFAULT NULL COMMENT '处理说明',
    `sync_time`     datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '同步时间',
    PRIMARY KEY (`sync_log_id`) USING BTREE,
    UNIQUE KEY `uk_attendance_sync_batch` (`batch_no`),
    KEY `idx_attendance_sync_time` (`sync_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-考勤同步日志';

INSERT INTO `emg_duty_attendance`
(`org_id`, `user_id`, `external_employee_no`, `external_record_id`, `attendance_date`,
 `shift_name`, `scheduled_start`, `scheduled_end`, `check_in_time`, `check_out_time`,
 `attendance_status`, `late_minutes`, `early_minutes`, `work_minutes`,
 `external_updated_at`, `sync_time`, `raw_payload`)
SELECT u.`org_id`, u.`user_id`, u.`external_employee_no`,
       CONCAT('SEED-20261129-', u.`user_id`), '2026-11-29', '白班',
       '2026-11-29 08:00:00', '2026-11-29 20:00:00',
       CASE MOD(u.`user_id`, 5)
           WHEN 0 THEN '2026-11-29 07:58:00'
           WHEN 1 THEN '2026-11-29 08:12:00'
           WHEN 2 THEN '2026-11-29 07:55:00'
           ELSE NULL
       END,
       CASE MOD(u.`user_id`, 5)
           WHEN 0 THEN '2026-11-29 20:02:00'
           WHEN 1 THEN '2026-11-29 20:03:00'
           WHEN 2 THEN '2026-11-29 19:45:00'
           ELSE NULL
       END,
       CASE MOD(u.`user_id`, 5)
           WHEN 0 THEN 'NORMAL'
           WHEN 1 THEN 'LATE'
           WHEN 2 THEN 'EARLY'
           WHEN 3 THEN 'ABSENT'
           ELSE 'LEAVE'
       END,
       CASE MOD(u.`user_id`, 5) WHEN 1 THEN 12 ELSE 0 END,
       CASE MOD(u.`user_id`, 5) WHEN 2 THEN 15 ELSE 0 END,
       CASE MOD(u.`user_id`, 5)
           WHEN 0 THEN 724
           WHEN 1 THEN 711
           WHEN 2 THEN 710
           ELSE 0
       END,
       '2026-11-29 21:00:00', NOW(),
       '{"source":"seed","note":"demo attendance for external interface"}'
FROM `sys_user` u
WHERE u.`deleted` = 0 AND u.`status` = 1 AND u.`external_employee_no` IS NOT NULL;

INSERT INTO `emg_duty_attendance_sync_log`
(`batch_no`, `source`, `total_count`, `success_count`, `failed_count`, `message`, `sync_time`)
VALUES ('SEED-20261129', 'EXTERNAL', 16, 16, 0, '演示考勤数据初始化', NOW());

INSERT INTO `sys_menu`
(`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`, `is_cache`)
VALUES
(18, 10, 2, '考勤管理', 'M', '/duty/attendance', 'duty/AttendanceView', 'emg:duty:attendance:list', 'Clock', 1, 1, 1),
(1800, 18, 1, '处理考勤异常', 'F', NULL, NULL, 'emg:duty:attendance:handle', NULL, 0, 1, 0),
(1801, 18, 2, '导出考勤', 'F', NULL, NULL, 'emg:duty:attendance:export', NULL, 0, 1, 0);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, 18
FROM `sys_role` r
WHERE r.`deleted` = 0 AND r.`status` = 1
  AND r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER', 'DUTY_OPERATOR');

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`deleted` = 0 AND r.`status` = 1
  AND r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER')
  AND m.`menu_id` IN (1800, 1801);
