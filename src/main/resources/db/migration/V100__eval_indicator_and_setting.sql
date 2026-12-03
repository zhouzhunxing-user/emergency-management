-- WP-21 应急评估：评估设置、指标体系与配置权限。

CREATE TABLE `emg_eval_setting` (
    `setting_id`           bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`               bigint       NOT NULL COMMENT '机构ID',
    `cycle_type`           varchar(20)  NOT NULL DEFAULT 'YEAR' COMMENT '体系与能力评估周期 YEAR/HALF_YEAR/QUARTER',
    `effect_required_levels` varchar(100) NOT NULL DEFAULT 'Ⅰ级,Ⅱ级,Ⅲ级' COMMENT '处置效果评估要求的事件级别',
    `loss_required_levels` varchar(100) NOT NULL DEFAULT 'Ⅰ级,Ⅱ级,Ⅲ级' COMMENT '灾害损失评估要求的事件级别',
    `eval_deadline_days`   int          NOT NULL DEFAULT 30 COMMENT '事件类评估时限天数',
    `arrive_target_minutes` varchar(200) DEFAULT NULL COMMENT '各级别到场时限目标JSON',
    `staff_standard_count` int          NOT NULL DEFAULT 0 COMMENT '人员标准数',
    `labor_price`          decimal(12,2) NOT NULL DEFAULT 0 COMMENT '人工单价（元/人次）',
    `vehicle_price`        decimal(12,2) NOT NULL DEFAULT 0 COMMENT '车辆单价（元/台班）',
    `equipment_price`      decimal(12,2) NOT NULL DEFAULT 0 COMMENT '装备单价（元/台班）',
    `plan_low_score_line`  decimal(5,1) NOT NULL DEFAULT 70.0 COMMENT '预案评估低分提醒线',
    `create_by`            bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`          datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`            bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`          datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`              int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`setting_id`) USING BTREE,
    UNIQUE KEY `uk_eval_setting_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急评估设置';

CREATE TABLE `emg_eval_indicator_system` (
    `system_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `eval_type`     varchar(30)  NOT NULL COMMENT '评估类型 SYSTEM/CAPABILITY/PLAN/EFFECT',
    `org_id`        bigint       NOT NULL DEFAULT 0 COMMENT '机构ID，0为全局',
    `system_name`   varchar(100) NOT NULL COMMENT '指标体系名称',
    `version_no`    int          NOT NULL DEFAULT 1 COMMENT '版本号',
    `cycle_type`    varchar(20)  DEFAULT NULL COMMENT '适用周期',
    `grade_config`  varchar(1000) DEFAULT NULL COMMENT '等级线JSON',
    `status`        varchar(20)  NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PUBLISHED/DISABLED',
    `description`   varchar(500) DEFAULT NULL COMMENT '说明',
    `create_by`     bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`   datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`     bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`   datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`       int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`system_id`) USING BTREE,
    KEY `idx_eval_system_org` (`org_id`),
    KEY `idx_eval_system_type` (`eval_type`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急评估指标体系';

CREATE TABLE `emg_eval_indicator` (
    `indicator_id`    bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `system_id`       bigint       NOT NULL COMMENT '指标体系ID',
    `parent_id`       bigint       NOT NULL DEFAULT 0 COMMENT '上级指标，维度为0',
    `level`           tinyint      NOT NULL COMMENT '1维度 2指标',
    `indicator_name`  varchar(100) NOT NULL COMMENT '名称',
    `weight`          decimal(6,2) NOT NULL DEFAULT 0 COMMENT '权重',
    `score_type`      varchar(20)  NOT NULL DEFAULT 'MANUAL' COMMENT 'MANUAL/GRADE/CHECKLIST/FORMULA',
    `calc_code`       varchar(50)  DEFAULT NULL COMMENT '自动取数编码',
    `grade_options`   varchar(1000) DEFAULT NULL COMMENT '档位JSON',
    `standard_desc`   varchar(500) DEFAULT NULL COMMENT '评分标准',
    `evidence_required` tinyint    NOT NULL DEFAULT 0 COMMENT '是否必须上传佐证材料',
    `sort_order`      int          NOT NULL DEFAULT 0 COMMENT '排序',
    `create_by`       bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`     datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`       bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`     datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`         int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`indicator_id`) USING BTREE,
    KEY `idx_eval_indicator_system` (`system_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急评估指标';

INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
VALUES (7631, 70, 31, '查看指标体系', 'F', 'eval:indicator:view', 0, 1),
       (7632, 70, 32, '维护指标体系', 'F', 'eval:indicator:edit', 0, 1),
       (7633, 70, 33, '查看评估参数', 'F', 'eval:setting:view', 0, 1),
       (7634, 70, 34, '维护评估参数', 'F', 'eval:setting:edit', 0, 1);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id
FROM `sys_role` r
         JOIN `sys_menu` m
WHERE r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN')
  AND m.menu_id BETWEEN 7631 AND 7634
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id
FROM `sys_role` r
         JOIN `sys_menu` m
WHERE r.role_code IN ('DUTY_LEADER', 'DUTY_OPERATOR')
  AND m.menu_id IN (7631, 7633)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);
