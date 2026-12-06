-- 批 4A/4B（E-02 / E-03 / E-07 / E-08）：评估任务历史隔离、期间标准化、策略生效时间、成本/损失操作日志表及动态 RBAC 通知规则清理。

-- 1. emg_eval_task 新增 is_history（隔离历史导入合成的 LOSS 任务，不污染模块 4/5 真实列表与覆盖率）
ALTER TABLE `emg_eval_task`
    ADD COLUMN `is_history` tinyint NOT NULL DEFAULT 0 COMMENT '是否历史导入 0否 1是' AFTER `prev_task_id`;

UPDATE `emg_eval_task` t
    JOIN `emg_plan_event` e ON e.event_id = t.event_id
SET t.`is_history` = 1
WHERE e.`is_history` = 1;

-- 2. emg_eval_strategy 新增 activated_at（供批 4B 策略效果差异分析限定生效后事件）
ALTER TABLE `emg_eval_strategy`
    ADD COLUMN `activated_at` datetime DEFAULT NULL COMMENT '启用生效时间' AFTER `status`;

UPDATE `emg_eval_strategy`
SET `activated_at` = COALESCE(`update_time`, `create_time`, NOW())
WHERE `status` = 'ACTIVE' AND `activated_at` IS NULL;

-- 3. 新增成本与损失核定操作日志表（供批 4B E-07 持久化修改/核定/撤销说明，不再丢弃 reason）
CREATE TABLE IF NOT EXISTS `emg_eval_loss_log` (
    `log_id`      bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `task_id`     bigint       NOT NULL COMMENT '任务ID',
    `org_id`      bigint       NOT NULL COMMENT '机构ID',
    `biz_type`    varchar(20)  NOT NULL COMMENT 'COST/LOSS',
    `action`      varchar(20)  NOT NULL COMMENT 'SAVE/CONFIRM/REVOKE',
    `status_from` varchar(20)  DEFAULT NULL COMMENT '原状态',
    `status_to`   varchar(20)  DEFAULT NULL COMMENT '新状态',
    `note`        varchar(500) DEFAULT NULL COMMENT '操作说明',
    `operator`    varchar(50)  DEFAULT NULL COMMENT '操作人',
    `operator_id` bigint       DEFAULT NULL COMMENT '操作人ID',
    `log_time`    datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    `create_by`   bigint       DEFAULT NULL COMMENT '创建者',
    `create_time` datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint       DEFAULT NULL COMMENT '更新者',
    `update_time` datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`log_id`) USING BTREE,
    KEY `idx_eval_loss_log_task` (`task_id`, `biz_type`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='评估成本与灾害损失操作日志';

-- 4. 标准化存量评估任务 period（纯 4 位年份补“年度”；事件任务空 period 按事件结束/发生年份回填）
UPDATE `emg_eval_task`
SET `period` = CONCAT(`period`, '年度')
WHERE `period` REGEXP '^[0-9]{4}$';

UPDATE `emg_eval_task` t
    JOIN `emg_plan_event` e ON e.event_id = t.event_id
SET t.`period` = CONCAT(YEAR(COALESCE(e.`closed_at`, e.`occurred_at`, t.`create_time`)), '年度')
WHERE t.`eval_type` IN ('EFFECT', 'LOSS')
  AND (t.`period` IS NULL OR t.`period` = '');

-- 5. 清理全部 5 条 EVAL_* 默认通知规则中的 BUSINESS_ADMIN 角色名硬编码，改由业务动态权限码下发
UPDATE `emg_duty_notice_rule`
SET `receiver_roles` = NULL
WHERE `org_id` = 0
  AND `scene_code` IN (
    'EVAL_TASK_CREATED',
    'EVAL_TASK_DUE',
    'EVAL_TASK_OVERDUE',
    'EVAL_PLAN_LOW_SCORE',
    'EVAL_IMPROVEMENT_CREATED'
  );

-- 修正 EVAL_IMPROVEMENT_CREATED 排序号与 EVAL_TASK_OVERDUE(43) 重复
UPDATE `emg_duty_notice_rule`
SET `sort_order` = 45
WHERE `org_id` = 0 AND `scene_code` = 'EVAL_IMPROVEMENT_CREATED' AND `sort_order` = 43;
