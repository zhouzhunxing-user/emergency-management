-- 批 2B：应急资源审核意见补齐、调拨接收仓库/货位字段、盘点调账/取消/拒收状态兼容及待签收通知模板。

-- 1. 台账实体补齐 audit_remark 字段，保留审核退回意见
ALTER TABLE `emg_resource_rescue_team`
    ADD COLUMN `audit_remark` varchar(500) DEFAULT NULL COMMENT '审核意见' AFTER `audit_status`;

ALTER TABLE `emg_resource_rescue_staff`
    ADD COLUMN `audit_remark` varchar(500) DEFAULT NULL COMMENT '审核意见' AFTER `audit_status`;

ALTER TABLE `emg_resource_expert`
    ADD COLUMN `audit_remark` varchar(500) DEFAULT NULL COMMENT '审核意见' AFTER `audit_status`;

ALTER TABLE `emg_resource_transport_vehicle`
    ADD COLUMN `audit_remark` varchar(500) DEFAULT NULL COMMENT '审核意见' AFTER `audit_status`;

ALTER TABLE `emg_resource_transport_driver`
    ADD COLUMN `audit_remark` varchar(500) DEFAULT NULL COMMENT '审核意见' AFTER `audit_status`;

-- 2. 调拨单补齐接收仓库/货位，并扩展状态枚举注释（含 CANCELLED）
ALTER TABLE `emg_resource_transfer`
    ADD COLUMN `receive_warehouse_id` bigint DEFAULT NULL COMMENT '调入接收仓库ID' AFTER `to_location`,
    ADD COLUMN `receive_location` varchar(200) DEFAULT NULL COMMENT '调入接收货位' AFTER `receive_warehouse_id`,
    MODIFY COLUMN `status` varchar(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED/OUTBOUND/SIGNED/RETURNED/CANCELLED';

-- 3. 出入库流水支持 CHECK（盘点调账）
ALTER TABLE `emg_resource_stock_move`
    MODIFY COLUMN `move_type` varchar(10) NOT NULL COMMENT '类型 IN入库 OUT出库 CHECK盘点调账';

-- 4. 救援人员任务支持关联事件ID与 CANCELLED 状态
ALTER TABLE `emg_resource_rescue_task`
    ADD COLUMN `event_id` bigint DEFAULT NULL COMMENT '关联事件ID' AFTER `org_id`,
    MODIFY COLUMN `task_status` varchar(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/ACCEPTED/COMPLETED/CANCELLED',
    ADD KEY `idx_rescue_task_event` (`event_id`);

-- 5. 调拨出库待签收通知模板与规则（幂等）
INSERT INTO `emg_template`
(`org_id`, `template_type`, `template_code`, `template_name`, `title_template`, `content_template`, `headers`, `description`, `enabled`)
SELECT 0, 'NOTICE', 'RESOURCE_TRANSFER_SIGN', '调拨待签收',
       '{fromOrgName} 调拨单 {transferNo} 已出库待签收',
       '{materialName} {quantity}{unit} 已调拨出库，请及时核对并签收。', NULL,
       '调拨出库后通知调入机构签收人员', 1
WHERE NOT EXISTS (
    SELECT 1 FROM `emg_template`
    WHERE `org_id` = 0 AND `template_type` = 'NOTICE' AND `template_code` = 'RESOURCE_TRANSFER_SIGN'
);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'RESOURCE_TRANSFER_SIGN', '调拨待签收', '应急资源', 'INFO', 1, NULL, NULL,
       'SITE', 0, NULL, 15, '调拨出库后通知调入机构签收人员', 0
WHERE NOT EXISTS (
    SELECT 1 FROM `emg_duty_notice_rule`
    WHERE `scene_code` = 'RESOURCE_TRANSFER_SIGN' AND `org_id` = 0
);
