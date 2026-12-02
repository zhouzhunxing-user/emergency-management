-- WP-02 事件中心：事件来源与处置时间、处置结果登记、值班记录关联事件。

ALTER TABLE `emg_plan_event`
    ADD COLUMN `source_type`       varchar(30)  NOT NULL DEFAULT 'MANUAL' COMMENT '来源：SYSTEM_PUSH/DUTY_RECORD/MANUAL/HISTORY_IMPORT' AFTER `org_id`,
    ADD COLUMN `external_event_no` varchar(80)  DEFAULT NULL COMMENT '外部系统事件编号，用于推送去重' AFTER `event_no`,
    ADD COLUMN `record_id`         bigint       DEFAULT NULL COMMENT '关联值班记录ID' AFTER `external_event_no`,
    ADD COLUMN `reported_at`       datetime     DEFAULT NULL COMMENT '上报时间' AFTER `occurred_at`,
    ADD COLUMN `confirmed_at`      datetime     DEFAULT NULL COMMENT '确认级别时间' AFTER `reported_at`,
    ADD COLUMN `started_at`        datetime     DEFAULT NULL COMMENT '开始处置时间' AFTER `confirmed_at`,
    ADD COLUMN `closed_at`         datetime     DEFAULT NULL COMMENT '闭环时间' AFTER `started_at`,
    ADD COLUMN `is_history`        tinyint      NOT NULL DEFAULT 0 COMMENT '是否历史导入事件 0否 1是' AFTER `closed_at`,
    ADD COLUMN `data_source`       varchar(30)  NOT NULL DEFAULT 'MANUAL' COMMENT '数据来源 MANUAL/EXTERNAL/HISTORY_IMPORT' AFTER `is_history`,
    ADD COLUMN `outcome_status`    varchar(20)  NOT NULL DEFAULT 'NONE' COMMENT '处置结果登记状态 NONE/CONFIRMED' AFTER `data_source`;

CREATE INDEX `idx_plan_event_external_no` ON `emg_plan_event` (`external_event_no`);

-- 用事件日志回填已有事件的关键时间
UPDATE `emg_plan_event` e
    JOIN (SELECT `event_id`, MIN(`log_time`) AS t FROM `emg_plan_event_log` WHERE `action` = 'CONFIRM' GROUP BY `event_id`) c
    ON c.`event_id` = e.`event_id`
SET e.`confirmed_at` = c.t;

UPDATE `emg_plan_event` e
    JOIN (SELECT `event_id`, MIN(`log_time`) AS t FROM `emg_plan_event_log` WHERE `action` = 'START' GROUP BY `event_id`) s
    ON s.`event_id` = e.`event_id`
SET e.`started_at` = s.t;

UPDATE `emg_plan_event` e
    JOIN (SELECT `event_id`, MIN(`log_time`) AS t FROM `emg_plan_event_log` WHERE `action` = 'CLOSE' GROUP BY `event_id`) c
    ON c.`event_id` = e.`event_id`
SET e.`closed_at` = c.t;

UPDATE `emg_plan_event`
SET `reported_at` = COALESCE(`occurred_at`, `create_time`)
WHERE `reported_at` IS NULL;

ALTER TABLE `emg_duty_record`
    ADD COLUMN `event_id` bigint DEFAULT NULL COMMENT '关联事件ID' AFTER `record_type`;

CREATE INDEX `idx_duty_record_event` ON `emg_duty_record` (`event_id`);

CREATE TABLE `emg_event_outcome` (
    `outcome_id`          bigint        NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `event_id`            bigint        NOT NULL COMMENT '事件ID',
    `org_id`              bigint        NOT NULL COMMENT '所属机构ID',
    `reported_at`         datetime      DEFAULT NULL COMMENT '上报时间',
    `arrived_at`          datetime      DEFAULT NULL COMMENT '救援力量到场时间',
    `recovered_at`        datetime      DEFAULT NULL COMMENT '恢复通行时间',
    `closed_at`           datetime      NOT NULL COMMENT '处置结束时间',
    `target_arrive_minutes` int         DEFAULT NULL COMMENT '到场时限目标（分钟）',
    `death_count`         int           NOT NULL DEFAULT 0 COMMENT '死亡人数',
    `injury_count`        int           NOT NULL DEFAULT 0 COMMENT '受伤人数',
    `vehicle_count`       int           NOT NULL DEFAULT 0 COMMENT '涉及车辆数',
    `direct_loss`         decimal(14, 2) DEFAULT NULL COMMENT '直接经济损失（万元）',
    `indirect_loss`       decimal(14, 2) DEFAULT NULL COMMENT '间接经济损失（万元）',
    `toll_loss`           decimal(14, 2) DEFAULT NULL COMMENT '通行费损失（万元）',
    `affected_lanes`      varchar(100)  DEFAULT NULL COMMENT '受影响车道',
    `congestion_km`       decimal(8, 1) DEFAULT NULL COMMENT '拥堵长度（公里）',
    `cause_judged`        varchar(500)  DEFAULT NULL COMMENT '处置时初判原因',
    `cause_investigated`  varchar(500)  DEFAULT NULL COMMENT '调查报告认定原因',
    `trend_forecast`      varchar(500)  DEFAULT NULL COMMENT '预测的事态发展趋势',
    `trend_actual`        varchar(500)  DEFAULT NULL COMMENT '实际的事态发展趋势',
    `secondary_forecast`  varchar(500)  DEFAULT NULL COMMENT '预测的次生灾害',
    `secondary_actual`    varchar(500)  DEFAULT NULL COMMENT '实际发生的次生灾害',
    `monitored_before`    tinyint       NOT NULL DEFAULT 0 COMMENT '事前是否提前监测预警 1是 0否',
    `monitored_during`    varchar(20)   DEFAULT NULL COMMENT '事中现场数据支撑 FULL/PART/NONE',
    `satisfaction`        int           DEFAULT NULL COMMENT '公众满意度 0至100',
    `disposal_summary`    varchar(2000) DEFAULT NULL COMMENT '处置过程摘要',
    `data_source`         varchar(30)   NOT NULL DEFAULT 'MANUAL' COMMENT '数据来源 MANUAL/EXTERNAL/HISTORY_IMPORT',
    `confirmed`           tinyint       NOT NULL DEFAULT 0 COMMENT '是否已确认 0否 1是',
    `confirmed_by`        bigint        DEFAULT NULL COMMENT '确认人',
    `confirmed_at`        datetime      DEFAULT NULL COMMENT '确认时间',
    `create_by`           bigint        DEFAULT NULL COMMENT '创建者',
    `create_time`         datetime      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`           bigint        DEFAULT NULL COMMENT '更新者',
    `update_time`         datetime      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`             int           NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`outcome_id`) USING BTREE,
    UNIQUE KEY `uk_event_outcome_event` (`event_id`),
    KEY `idx_event_outcome_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT='事件处置结果登记表';

-- 事件中心按钮：登记处置结果（方案生成下）、关联事件（信息记录下）
INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
VALUES (7452, 7430, 20, '登记处置结果', 'F', 'event:outcome:edit', 1, 1),
       (7453, 19, 20, '关联事件', 'F', 'event:link', 1, 1);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id FROM `sys_role` r JOIN `sys_menu` m
WHERE r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER')
  AND m.menu_id IN (7452, 7453)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id FROM `sys_role` r JOIN `sys_menu` m
WHERE r.role_code = 'DUTY_OPERATOR'
  AND m.menu_id = 7453
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);
