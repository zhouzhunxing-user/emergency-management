-- ============================================================================
-- 全平台统一可配置审批引擎、审批中心菜单权限，以及收发文业务字段补齐
-- 1. emg_approval_flow_def：审批流程定义（org_id=0 为全平台默认，非0为机构覆盖）
-- 2. emg_approval_flow_node：审批节点定义（支持多级串行审批）
-- 3. emg_approval_instance：审批实例（支撑全局审批中心与进度条展示）
-- 4. emg_approval_record 增量补齐 instance_id / step_no / node_name
-- 5. emg_duty_document 增量补齐 counterparty_unit / doc_date
-- 6. 预置全平台默认审批流程与审批中心/审批流程配置菜单权限
-- ============================================================================

CREATE TABLE IF NOT EXISTS `emg_approval_flow_def` (
    `flow_id`        bigint       NOT NULL AUTO_INCREMENT COMMENT '流程定义ID',
    `org_id`         bigint       NOT NULL DEFAULT 0 COMMENT '机构ID：0=全平台默认，非0=机构自定义覆盖',
    `biz_type`       varchar(64)  NOT NULL COMMENT '业务类型编码',
    `flow_name`      varchar(100) NOT NULL COMMENT '流程名称',
    `module_name`    varchar(64)  NOT NULL COMMENT '所属模块名称',
    `enabled`        tinyint      NOT NULL DEFAULT 1 COMMENT '是否启用审批 1启用 0免审直通',
    `allow_withdraw` tinyint      NOT NULL DEFAULT 1 COMMENT '是否允许申请人撤回 1允许 0禁止',
    `remark`         varchar(300)          DEFAULT NULL COMMENT '流程说明',
    `create_by`      bigint                DEFAULT NULL COMMENT '创建者',
    `create_time`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`      bigint                DEFAULT NULL COMMENT '更新者',
    `update_time`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`        int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`flow_id`) USING BTREE,
    UNIQUE KEY `uk_approval_flow_org_biz` (`org_id`, `biz_type`, `deleted`),
    KEY `idx_approval_flow_biz` (`biz_type`, `org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='统一审批流程定义';

CREATE TABLE IF NOT EXISTS `emg_approval_flow_node` (
    `node_id`                 bigint       NOT NULL AUTO_INCREMENT COMMENT '节点ID',
    `flow_id`                 bigint       NOT NULL COMMENT '所属流程定义ID',
    `step_no`                 int          NOT NULL COMMENT '步骤序号（从1递增）',
    `node_name`               varchar(64)  NOT NULL COMMENT '节点名称',
    `approver_type`           varchar(20)  NOT NULL DEFAULT 'PERMISSION' COMMENT '审批人来源 PERMISSION/ROLE/USER',
    `approver_value`          varchar(128) NOT NULL COMMENT '权限码/角色码/用户ID',
    `pass_opinion_required`   tinyint      NOT NULL DEFAULT 0 COMMENT '审批通过时意见是否必填 1是 0否',
    `reject_opinion_required` tinyint      NOT NULL DEFAULT 1 COMMENT '审批退回时意见是否必填 1是 0否',
    `create_by`               bigint                DEFAULT NULL COMMENT '创建者',
    `create_time`             datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`               bigint                DEFAULT NULL COMMENT '更新者',
    `update_time`             datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`                 int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`node_id`) USING BTREE,
    KEY `idx_approval_node_flow` (`flow_id`, `step_no`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='统一审批流程节点';

CREATE TABLE IF NOT EXISTS `emg_approval_instance` (
    `instance_id`            bigint       NOT NULL AUTO_INCREMENT COMMENT '审批实例ID',
    `org_id`                 bigint       NOT NULL COMMENT '业务所属机构ID',
    `flow_id`                bigint                DEFAULT NULL COMMENT '命中的流程定义ID',
    `biz_type`               varchar(64)  NOT NULL COMMENT '业务类型',
    `biz_id`                 bigint       NOT NULL COMMENT '业务主键ID',
    `biz_no`                 varchar(64)           DEFAULT NULL COMMENT '业务单号快照',
    `biz_title`              varchar(200)          DEFAULT NULL COMMENT '业务标题快照',
    `applicant_id`           bigint                DEFAULT NULL COMMENT '发起人ID',
    `applicant_name`         varchar(64)           DEFAULT NULL COMMENT '发起人姓名快照',
    `current_step`           int          NOT NULL DEFAULT 1 COMMENT '当前步骤序号',
    `total_steps`            int          NOT NULL DEFAULT 1 COMMENT '总步骤数',
    `current_node_name`      varchar(64)           DEFAULT NULL COMMENT '当前节点名称快照',
    `current_approver_type`  varchar(20)           DEFAULT NULL COMMENT '当前审批人类型',
    `current_approver_value` varchar(128)          DEFAULT NULL COMMENT '当前审批人值',
    `status`                 varchar(32)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED/WITHDRAWN/CANCELLED',
    `route_path`             varchar(200)          DEFAULT NULL COMMENT '业务详情跳转路径',
    `finished_at`            datetime              DEFAULT NULL COMMENT '办结时间',
    `create_by`              bigint                DEFAULT NULL COMMENT '创建者',
    `create_time`            datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发起时间',
    `update_by`              bigint                DEFAULT NULL COMMENT '更新者',
    `update_time`            datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`                int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`instance_id`) USING BTREE,
    KEY `idx_approval_inst_org_status` (`org_id`, `status`, `create_time`),
    KEY `idx_approval_inst_biz` (`biz_type`, `biz_id`, `instance_id`),
    KEY `idx_approval_inst_applicant` (`applicant_id`, `create_time`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='统一审批实例';

-- 扩展 emg_approval_record：关联审批实例与节点信息
SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_approval_record` ADD COLUMN `instance_id` bigint DEFAULT NULL COMMENT ''关联审批实例ID'' AFTER `record_id`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_approval_record' AND COLUMN_NAME = 'instance_id');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_approval_record` ADD COLUMN `step_no` int DEFAULT NULL COMMENT ''审批步骤序号'' AFTER `instance_id`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_approval_record' AND COLUMN_NAME = 'step_no');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_approval_record` ADD COLUMN `node_name` varchar(64) DEFAULT NULL COMMENT ''审批节点名称'' AFTER `step_no`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_approval_record' AND COLUMN_NAME = 'node_name');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 扩展 emg_duty_document：补齐来文/发文单位与来文/发文日期
SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_document` ADD COLUMN `counterparty_unit` varchar(120) DEFAULT NULL COMMENT ''来文/发文单位'' AFTER `category`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_document' AND COLUMN_NAME = 'counterparty_unit');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_document` ADD COLUMN `doc_date` date DEFAULT NULL COMMENT ''来文/发文日期'' AFTER `counterparty_unit`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_document' AND COLUMN_NAME = 'doc_date');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 预置全平台默认审批流程（org_id = 0）
INSERT IGNORE INTO `emg_approval_flow_def`
(`org_id`, `biz_type`, `flow_name`, `module_name`, `enabled`, `allow_withdraw`, `remark`)
VALUES
(0, 'DUTY_DOCUMENT', '收发文审批', '应急值守', 1, 1, '值班收发文提交后进入审批，通过后可分发传阅'),
(0, 'PATROL_PLAN', '日常巡查任务审批', '应急值守', 0, 1, '默认免审直通；开启后人工新建巡查任务需审批通过才能分配执行'),
(0, 'ASSURANCE_TASK', '保障任务验收审批', '应急值守', 1, 1, '保障任务办理完成提交验收后由验收人审核闭环'),
(0, 'ATTENDANCE_APP', '考勤请假/加班审批', '应急值守', 1, 1, '请假、加班与补签申请审批'),
(0, 'STOCK_MOVE', '物资出入库审批', '应急资源', 1, 1, '应急物资入库验收与出库审批'),
(0, 'STOCK_CHECK', '库存盘点差异审批', '应急资源', 1, 1, '盘点差异调账审批'),
(0, 'STOCK_TRANSFER', '物资跨机构调拨审批', '应急资源', 1, 1, '应急物资调拨审批'),
(0, 'PLAN_DOC', '应急预案发布审批', '应急预案', 1, 1, '预案编制完成后的发布审核'),
(0, 'KNOWLEDGE_DOC', '知识文献审核', '应急资源', 1, 1, '应急知识文献入库审核'),
(0, 'EVAL_REPORT', '应急评估报告审核', '数据可视化', 1, 1, '应急评估报告审核确认');

-- 为默认流程预置第 1 级标准审批节点（幂等）
INSERT INTO `emg_approval_flow_node`
(`flow_id`, `step_no`, `node_name`, `approver_type`, `approver_value`, `pass_opinion_required`, `reject_opinion_required`)
SELECT f.`flow_id`, 1,
       CASE f.`biz_type`
           WHEN 'DUTY_DOCUMENT' THEN '收发文审批'
           WHEN 'PATROL_PLAN' THEN '巡查任务审批'
           WHEN 'ASSURANCE_TASK' THEN '保障任务验收'
           WHEN 'ATTENDANCE_APP' THEN '考勤申请审批'
           WHEN 'STOCK_MOVE' THEN '出入库审批'
           WHEN 'STOCK_CHECK' THEN '盘点差异审批'
           WHEN 'STOCK_TRANSFER' THEN '调拨审批'
           WHEN 'PLAN_DOC' THEN '预案审核'
           WHEN 'KNOWLEDGE_DOC' THEN '文献审核'
           WHEN 'EVAL_REPORT' THEN '报告确认'
           ELSE '默认审批'
       END,
       'PERMISSION',
       CASE f.`biz_type`
           WHEN 'DUTY_DOCUMENT' THEN 'emg:duty:document:approve'
           WHEN 'PATROL_PLAN' THEN 'emg:duty:patrol:review'
           WHEN 'ASSURANCE_TASK' THEN 'emg:duty:assurance:accept'
           WHEN 'ATTENDANCE_APP' THEN 'emg:duty:attendance:approve'
           WHEN 'STOCK_MOVE' THEN 'resource:stock:approve'
           WHEN 'STOCK_CHECK' THEN 'resource:check:approve'
           WHEN 'STOCK_TRANSFER' THEN 'resource:transfer:approve'
           WHEN 'PLAN_DOC' THEN 'plan:doc:approve'
           WHEN 'KNOWLEDGE_DOC' THEN 'resource:knowledge:review'
           WHEN 'EVAL_REPORT' THEN 'visual:report:confirm'
           ELSE 'emg:approval:center:handle'
       END,
       0, 1
FROM `emg_approval_flow_def` f
WHERE f.`org_id` = 0 AND f.`deleted` = 0
  AND NOT EXISTS (
      SELECT 1 FROM `emg_approval_flow_node` n
      WHERE n.`flow_id` = f.`flow_id` AND n.`step_no` = 1 AND n.`deleted` = 0
  );

-- 菜单与按钮权限（幂等）
INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`, `is_cache`)
SELECT 7810, 0, 2, '审批中心', 'M', '/approval', 'approval/ApprovalCenterView', 'emg:approval:center:list', 'Stamp', 1, 1, 1
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `menu_id` = 7810 OR `perms` = 'emg:approval:center:list');

INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
SELECT 7811, 7810, 1, '审批办理', 'F', 'emg:approval:center:handle', 0, 1
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `menu_id` = 7811 OR `perms` = 'emg:approval:center:handle');

INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
SELECT 7812, 70, 15, '维护审批流程', 'F', 'emg:config:approval:edit', 0, 1
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `menu_id` = 7812 OR `perms` = 'emg:config:approval:edit');

-- 角色授权：所有内置角色默认可见审批中心，管理员具备审批流程配置权限
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
JOIN `sys_menu` m ON m.`menu_id` IN (7810, 7811)
WHERE r.`deleted` = 0 AND r.`status` = 1
  AND r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER', 'DUTY_OPERATOR');

INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, 7812
FROM `sys_role` r
WHERE r.`deleted` = 0 AND r.`status` = 1
  AND r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN');
