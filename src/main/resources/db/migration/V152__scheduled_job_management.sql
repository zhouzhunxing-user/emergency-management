-- V152 统一可视化定时任务管理：任务配置、运行状态、执行流水与权限菜单。
-- 表分类：sys_ 平台系统表，存放跨业务共享的调度配置与执行记录，业务数据仍按 org_id 隔离。

CREATE TABLE `sys_scheduled_job` (
    `job_id`           bigint       NOT NULL AUTO_INCREMENT COMMENT '任务ID',
    `org_id`           bigint       NOT NULL DEFAULT 0 COMMENT '0=系统默认模板或平台级任务，>0=机构自定义覆盖',
    `job_code`         varchar(64)  NOT NULL COMMENT '任务唯一编码',
    `job_name`         varchar(100) NOT NULL COMMENT '任务名称',
    `module`           varchar(32)  NOT NULL COMMENT '所属模块：应急值守/应急资源/应急预案/应急评估/系统运维',
    `scope_type`       varchar(16)  NOT NULL DEFAULT 'ORG' COMMENT '作用域：ORG机构独立/GLOBAL平台全局',
    `enabled`          tinyint      NOT NULL DEFAULT 1 COMMENT '是否启用：1是0否',
    `trigger_type`     varchar(16)  NOT NULL DEFAULT 'INTERVAL' COMMENT '触发类型：INTERVAL固定间隔/DAILY每日定时',
    `interval_minutes` int          NOT NULL DEFAULT 60 COMMENT '间隔分钟数（trigger_type=INTERVAL时生效，1~10080）',
    `daily_time`       varchar(5)            DEFAULT NULL COMMENT '每日执行时刻HH:mm北京时间（trigger_type=DAILY时生效）',
    `sort_order`       int          NOT NULL DEFAULT 100 COMMENT '排序',
    `description`      varchar(300)          DEFAULT NULL COMMENT '任务说明',
    `create_by`        bigint                DEFAULT NULL COMMENT '创建者',
    `create_time`      datetime              DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`        bigint                DEFAULT NULL COMMENT '更新者',
    `update_time`      datetime              DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`          tinyint      NOT NULL DEFAULT 0 COMMENT '是否删除：0否，1是',
    PRIMARY KEY (`job_id`) USING BTREE,
    UNIQUE KEY `uk_scheduled_job_org_code` (`org_id`, `job_code`),
    KEY `idx_scheduled_job_code` (`job_code`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '系统-定时任务配置';

CREATE TABLE `sys_scheduled_job_state` (
    `state_id`            bigint       NOT NULL AUTO_INCREMENT COMMENT '状态ID',
    `org_id`              bigint       NOT NULL COMMENT '机构ID（GLOBAL任务固定为0）',
    `job_code`            varchar(64)  NOT NULL COMMENT '任务唯一编码',
    `last_auto_run_at`    datetime              DEFAULT NULL COMMENT '最近一次自动调度开始时间（用于精确到点判定，手动执行不覆盖此列）',
    `last_run_at`         datetime              DEFAULT NULL COMMENT '最近一次执行时间（含自动与手动）',
    `last_trigger_source` varchar(16)           DEFAULT NULL COMMENT '最近一次触发方式：AUTO/MANUAL',
    `last_status`         varchar(16)           DEFAULT NULL COMMENT '最近一次执行结果：SUCCESS/FAILED',
    `last_affected_count` int          NOT NULL DEFAULT 0 COMMENT '最近一次处理/提醒条数',
    `last_duration_ms`    bigint       NOT NULL DEFAULT 0 COMMENT '最近一次耗时毫秒',
    `last_message`        varchar(500)          DEFAULT NULL COMMENT '最近一次执行摘要或异常原因',
    `update_time`         datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`state_id`) USING BTREE,
    UNIQUE KEY `uk_scheduled_job_state` (`org_id`, `job_code`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '系统-定时任务最新运行状态';

CREATE TABLE `sys_scheduled_job_run` (
    `run_id`         bigint       NOT NULL AUTO_INCREMENT COMMENT '流水ID',
    `org_id`         bigint       NOT NULL COMMENT '机构ID（GLOBAL任务固定为0）',
    `job_code`       varchar(64)  NOT NULL COMMENT '任务唯一编码',
    `trigger_source` varchar(16)  NOT NULL COMMENT '触发方式：AUTO/MANUAL',
    `status`         varchar(16)  NOT NULL COMMENT '执行结果：SUCCESS/FAILED',
    `affected_count` int          NOT NULL DEFAULT 0 COMMENT '处理/提醒条数',
    `duration_ms`    bigint       NOT NULL DEFAULT 0 COMMENT '耗时毫秒',
    `message`        varchar(500)          DEFAULT NULL COMMENT '执行摘要或异常原因',
    `started_at`     datetime     NOT NULL COMMENT '开始时间',
    `finished_at`    datetime     NOT NULL COMMENT '结束时间',
    `operator_id`    bigint                DEFAULT NULL COMMENT '操作人ID（手动执行时记录）',
    `operator_name`  varchar(64)           DEFAULT NULL COMMENT '操作人姓名（手动执行时记录）',
    PRIMARY KEY (`run_id`) USING BTREE,
    KEY `idx_job_run_org_code_time` (`org_id`, `job_code`, `started_at` DESC),
    KEY `idx_job_run_started_at` (`started_at`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '系统-定时任务执行流水';

-- 16 项系统默认任务（org_id = 0）：ORG 任务作为各机构继承的默认模板，GLOBAL 任务本身即平台级任务。
INSERT INTO `sys_scheduled_job`
(`org_id`, `job_code`, `job_name`, `module`, `scope_type`, `enabled`, `trigger_type`, `interval_minutes`, `daily_time`, `sort_order`, `description`)
VALUES
(0, 'DUTY_PATROL_DISPATCH', '日常巡查计划到点派发', '应急值守', 'ORG', 1, 'INTERVAL', 5, NULL, 10, '按巡查计划到点生成当天巡查任务并提交审批'),
(0, 'ALERT_HANDOVER_OVERDUE', '交接班超时提醒', '应急值守', 'ORG', 1, 'INTERVAL', 60, NULL, 20, '交接单超过确认截止时间仍未处理时提醒经办人并按时限升级'),
(0, 'ALERT_PATROL_OVERDUE', '日常巡查超时提醒', '应急值守', 'ORG', 1, 'INTERVAL', 60, NULL, 30, '巡查任务超过计划时间仍未执行时提醒责任人'),
(0, 'ALERT_PATROL_RECTIFY_DUE', '巡查整改到期提醒', '应急值守', 'ORG', 1, 'INTERVAL', 60, NULL, 40, '巡查发现的问题超过整改时限时提醒责任人尽快闭环'),
(0, 'ALERT_DOCUMENT_OVERDUE', '收发文审批超时提醒', '应急值守', 'ORG', 1, 'INTERVAL', 60, NULL, 50, '收发文提交审批超过两小时仍未处理时提醒审批人'),
(0, 'ALERT_ATTENDANCE_EXCEPTION', '考勤异常提醒', '应急值守', 'ORG', 1, 'INTERVAL', 60, NULL, 60, '当天出现迟到、早退或缺勤时提醒本人与考勤管理员'),
(0, 'ALERT_ASSURANCE_DUE', '保障任务临期提醒', '应急值守', 'ORG', 1, 'DAILY', 1440, '08:30', 70, '保障任务时限不足 24 小时或已逾期时提醒承办人'),
(0, 'ALERT_TRANSFER_DUE', '转接咨诉临期提醒', '应急值守', 'ORG', 1, 'DAILY', 1440, '08:30', 80, '转接咨诉任务临期或逾期时提醒承办人'),
(0, 'ALERT_SCHEDULE_NEXT_MONTH', '下月排班未发布提醒', '应急值守', 'ORG', 1, 'DAILY', 1440, '09:00', 90, '每月 25 日起检查下月排班是否已发布并提醒'),
(0, 'ALERT_CONTACT_BIRTHDAY', '通讯录生日提醒', '应急值守', 'ORG', 1, 'DAILY', 1440, '09:00', 100, '联系人生日临近时提醒通讯录主人'),
(0, 'ALERT_RESOURCE_CERT', '应急人员资质到期提醒', '应急资源', 'ORG', 1, 'DAILY', 1440, '08:30', 110, '应急人员资质即将到期或已过期时提醒资源管理员与本人'),
(0, 'ALERT_TRANSPORT_CERT', '运力证照到期提醒', '应急资源', 'ORG', 1, 'DAILY', 1440, '08:30', 120, '车辆保险、年检与驾驶员驾照到期前按机构汇总提醒'),
(0, 'RESOURCE_CYCLE_CHECK', '物资周期盘点生成', '应急资源', 'ORG', 1, 'INTERVAL', 60, NULL, 130, '按机构配置的月度/季度周期自动生成盘点单并通知'),
(0, 'PLAN_REMINDER_SCAN', '预案复审与演练提醒', '应急预案', 'ORG', 1, 'DAILY', 1440, '08:30', 140, '扫描待复审预案与临近演练计划并提醒'),
(0, 'EVAL_PERIODIC_AND_DEADLINE', '评估周期生成与逾期提醒', '应急评估', 'ORG', 1, 'DAILY', 1440, '08:40', 150, '按周期创建体系与能力评估任务并提醒即将到期和逾期任务'),
(0, 'SYS_AUDIT_LOG_ARCHIVE', '操作审计日志自动归档', '系统运维', 'GLOBAL', 1, 'DAILY', 1440, '02:00', 160, '按保留天数自动归档操作审计日志，仅归档不删除');

-- 定时任务权限点：挂在「业务配置」(70) 下。
INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
SELECT 7511, 70, 23, '查看定时任务', 'F', 'emg:config:job:view', 0, 1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `menu_id` = 7511);
INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
SELECT 7512, 70, 24, '配置定时任务', 'F', 'emg:config:job:edit', 0, 1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `menu_id` = 7512);
INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
SELECT 7513, 70, 25, '手动执行定时任务', 'F', 'emg:config:job:run', 0, 1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `menu_id` = 7513);
INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
SELECT 7514, 70, 26, '管理平台级定时任务', 'F', 'emg:config:job:global', 0, 1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `menu_id` = 7514);

-- 授权：查看/配置/手动执行授予系统管理员与业务管理员，平台级管理仅授予系统管理员。
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
         JOIN `sys_menu` m
WHERE r.`deleted` = 0
  AND r.`status` = 1
  AND r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN')
  AND m.`menu_id` IN (7511, 7512, 7513)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.`role_id` = r.`role_id` AND rm.`menu_id` = m.`menu_id`);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
         JOIN `sys_menu` m
WHERE r.`deleted` = 0
  AND r.`status` = 1
  AND r.`role_code` = 'SYS_ADMIN'
  AND m.`menu_id` = 7514
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.`role_id` = r.`role_id` AND rm.`menu_id` = m.`menu_id`);
