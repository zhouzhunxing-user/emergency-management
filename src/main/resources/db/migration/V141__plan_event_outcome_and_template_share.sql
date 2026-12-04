-- 批 3A/3B：预案模板共享、事件沉淀防重、事件作废与处置结果确认口径回填。

ALTER TABLE `emg_plan_template`
    ADD COLUMN `share_scope`     varchar(20) NOT NULL DEFAULT 'LOCAL' COMMENT '共享范围 LOCAL本级/DESCENDANTS下级可用/ALL全平台' AFTER `status`,
    ADD COLUMN `source_event_id` bigint      DEFAULT NULL COMMENT '沉淀来源事件ID' AFTER `owner_name`,
    ADD KEY `idx_plan_template_source_event` (`source_event_id`);

ALTER TABLE `emg_plan_case`
    ADD COLUMN `source_event_id` bigint DEFAULT NULL COMMENT '沉淀来源事件ID' AFTER `plan_id`,
    ADD KEY `idx_plan_case_source_event` (`source_event_id`);

ALTER TABLE `emg_plan_event`
    MODIFY COLUMN `status`         varchar(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/GENERATED/PUSHED/HANDLING/CLOSED/CANCELED',
    MODIFY COLUMN `outcome_status` varchar(20) NOT NULL DEFAULT 'NONE' COMMENT '处置结果登记状态 NONE/DRAFT/CONFIRMED';

ALTER TABLE `emg_plan_disposal`
    MODIFY COLUMN `status` varchar(20) NOT NULL DEFAULT 'DRAFT' COMMENT '状态 DRAFT/PUSHED/CLOSED';

-- 统一回填存量已闭环历史演示事件的处置结果为已确认，确保收紧统计口径后历史图表数据不丢。
UPDATE `emg_event_outcome` o
    JOIN `emg_plan_event` e ON e.`event_id` = o.`event_id` AND e.`deleted` = 0
SET o.`confirmed`    = 1,
    o.`confirmed_at` = COALESCE(o.`confirmed_at`, e.`closed_at`, o.`update_time`, o.`create_time`)
WHERE o.`deleted` = 0
  AND e.`status` = 'CLOSED'
  AND o.`confirmed` = 0;

-- 同步回填 emg_plan_event.outcome_status（已确认 -> CONFIRMED，未确认 -> DRAFT）。
UPDATE `emg_plan_event` e
    JOIN `emg_event_outcome` o ON o.`event_id` = e.`event_id` AND o.`deleted` = 0
SET e.`outcome_status` = CASE WHEN o.`confirmed` = 1 THEN 'CONFIRMED' ELSE 'DRAFT' END
WHERE e.`deleted` = 0;

-- 同步回填已闭环事件关联处置方案状态为 CLOSED。
UPDATE `emg_plan_disposal` d
    JOIN `emg_plan_event` e ON e.`event_id` = d.`event_id` AND e.`deleted` = 0
SET d.`status` = 'CLOSED'
WHERE d.`deleted` = 0
  AND e.`status` = 'CLOSED'
  AND d.`status` <> 'CLOSED';
