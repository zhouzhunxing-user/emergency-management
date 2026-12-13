-- ============================================================================
-- 批 8 · 架构底座统一与生产流程理顺（ARCH-01/04、FLOW-01/04 共用基础设施）
-- 1. emg_approval_record：统一审批留痕（LocalApprovalPort 持久化，预留业务中台实例ID）
-- 2. emg_biz_seq：统一号段发号（替代 sys_org 行锁 + 各自拼号）
-- 3. emg_resource_share_target：共享协作目标单位目录（替代裸手输接收方）
-- 4. 补齐 7 个新增通知场景的规则与站内信文案模板（幂等 INSERT IGNORE）
-- 全部语句幂等可重跑；不修改 V1~V149 任何历史脚本。
-- ============================================================================

-- ---------------------------------------------------------------------------
-- 1. 统一审批记录表
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `emg_approval_record` (
    `record_id`            bigint        NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`               bigint        NOT NULL COMMENT '业务所属机构ID',
    `biz_type`             varchar(64)   NOT NULL COMMENT '业务类型 RESOURCE_ORG/ATTENDANCE_APP/STOCK_MOVE/STOCK_CHECK/PLAN_DOC 等',
    `biz_id`               bigint        NOT NULL COMMENT '业务对象ID',
    `biz_no`               varchar(64)            DEFAULT NULL COMMENT '业务单号快照',
    `biz_title`            varchar(200)           DEFAULT NULL COMMENT '业务标题快照',
    `external_instance_id` varchar(128)           DEFAULT NULL COMMENT '预留：业务中台审批实例ID',
    `action`               varchar(32)   NOT NULL COMMENT '动作 SUBMIT/APPROVE/REJECT/WITHDRAW/CANCEL',
    `from_status`          varchar(32)            DEFAULT NULL COMMENT '动作前状态',
    `to_status`            varchar(32)   NOT NULL COMMENT '动作后状态',
    `operator_id`          bigint                 DEFAULT NULL COMMENT '操作人ID',
    `operator_name`        varchar(64)            DEFAULT NULL COMMENT '操作人姓名快照',
    `remark`               varchar(1000)          DEFAULT NULL COMMENT '审批意见',
    `create_time`          datetime      NOT NULL COMMENT '发生时间（北京时间）',
    `create_by`            bigint                 DEFAULT NULL COMMENT '创建者',
    `update_by`            bigint                 DEFAULT NULL COMMENT '更新者',
    `update_time`          datetime               DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`              int           NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`record_id`) USING BTREE,
    KEY `idx_approval_biz` (`biz_type`, `biz_id`, `create_time`),
    KEY `idx_approval_org_time` (`org_id`, `create_time`),
    KEY `idx_create_time` (`create_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '统一审批记录';

-- ---------------------------------------------------------------------------
-- 2. 统一号段发号表
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `emg_biz_seq` (
    `seq_id`      bigint      NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `biz_key`     varchar(64) NOT NULL COMMENT '号段键 BZ/JJ/XX/RK/CK/DB/PD/YA/MB/EV/DZ/BG/NL/SS 等',
    `org_scope`   bigint      NOT NULL DEFAULT 0 COMMENT '机构范围：机构内递增传 orgId，全局递增传 0',
    `period_key`  varchar(16) NOT NULL COMMENT '周期键 yyyyMMdd 或 yyyyMM',
    `current_val` int         NOT NULL DEFAULT 0 COMMENT '当前已发到的序号',
    `create_time` datetime             DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime    NOT NULL COMMENT '最后发号时间',
    PRIMARY KEY (`seq_id`) USING BTREE,
    UNIQUE KEY `uk_biz_seq` (`biz_key`, `org_scope`, `period_key`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '统一号段发号器';

-- ---------------------------------------------------------------------------
-- 3. 共享协作目标单位目录
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `emg_resource_share_target` (
    `target_id`      bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`         bigint       NOT NULL DEFAULT 0 COMMENT '0=全平台预置协作单位，非0=机构自建补充单位',
    `target_name`    varchar(120) NOT NULL COMMENT '单位名称',
    `target_type`    varchar(32)  NOT NULL COMMENT 'NEIGHBOR_PROVINCE 邻省交通厅 / EXTERNAL_PARTNER 外部联动单位',
    `channel_default` varchar(32) NOT NULL DEFAULT '邻省推送' COMMENT '默认共享渠道',
    `contact_info`   varchar(120)          DEFAULT NULL COMMENT '联系方式（值班电话/联络人）',
    `sort_order`     int          NOT NULL DEFAULT 0 COMMENT '排序',
    `status`         tinyint      NOT NULL DEFAULT 1 COMMENT '状态 1启用 0停用',
    `create_time`    datetime     NOT NULL COMMENT '创建时间',
    `create_by`      bigint                DEFAULT NULL COMMENT '创建者',
    `update_by`      bigint                DEFAULT NULL COMMENT '更新者',
    `update_time`    datetime              DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`        int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`target_id`) USING BTREE,
    UNIQUE KEY `uk_share_target` (`org_id`, `target_name`),
    KEY `idx_share_target_org` (`org_id`, `status`, `sort_order`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '应急资源共享协作目标单位';

-- 预置 8 家常用外部共享协作单位（全平台，org_id = 0）
INSERT IGNORE INTO `emg_resource_share_target`
(`org_id`, `target_name`, `target_type`, `channel_default`, `contact_info`, `sort_order`, `status`, `create_time`)
VALUES
(0, '山西省交通运输厅', 'NEIGHBOR_PROVINCE', '邻省推送', NULL, 10, 1, NOW()),
(0, '山东省交通运输厅', 'NEIGHBOR_PROVINCE', '邻省推送', NULL, 20, 1, NOW()),
(0, '河南省交通运输厅', 'NEIGHBOR_PROVINCE', '邻省推送', NULL, 30, 1, NOW()),
(0, '内蒙古自治区交通运输厅', 'NEIGHBOR_PROVINCE', '邻省推送', NULL, 40, 1, NOW()),
(0, '北京市交通委员会', 'NEIGHBOR_PROVINCE', '邻省推送', NULL, 50, 1, NOW()),
(0, '天津市交通运输委员会', 'NEIGHBOR_PROVINCE', '邻省推送', NULL, 60, 1, NOW()),
(0, '河北省公安厅高速交警总队', 'EXTERNAL_PARTNER', '邻省推送', NULL, 70, 1, NOW()),
(0, '河北省应急管理厅', 'EXTERNAL_PARTNER', '邻省推送', NULL, 80, 1, NOW());

-- ---------------------------------------------------------------------------
-- 4. 扩展 emg_plan_review：承载上级对下级预案的「指导意见」
--    原有表只服务专家评价（event_id NOT NULL），指导意见没有事件，必须放开并补列
-- ---------------------------------------------------------------------------
ALTER TABLE `emg_plan_review`
    MODIFY COLUMN `event_id` bigint DEFAULT NULL COMMENT '事件ID，上级指导意见为空';

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_plan_review` ADD COLUMN `plan_id` bigint DEFAULT NULL COMMENT ''预案ID（上级指导意见）'' AFTER `org_id`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_plan_review' AND COLUMN_NAME = 'plan_id');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_plan_review` ADD COLUMN `review_type` varchar(20) NOT NULL DEFAULT ''EXPERT'' COMMENT ''类型 EXPERT专家评价/GUIDANCE上级指导意见'' AFTER `plan_id`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_plan_review' AND COLUMN_NAME = 'review_type');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_plan_review` ADD COLUMN `superior_org_id` bigint DEFAULT NULL COMMENT ''指导人所在上级机构ID'' AFTER `expert_field`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_plan_review' AND COLUMN_NAME = 'superior_org_id');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_plan_review` ADD COLUMN `superior_org_name` varchar(120) DEFAULT NULL COMMENT ''指导人所在上级机构名称快照'' AFTER `superior_org_id`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_plan_review' AND COLUMN_NAME = 'superior_org_name');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_plan_review` ADD COLUMN `reviewer_name` varchar(64) DEFAULT NULL COMMENT ''指导人姓名快照'' AFTER `superior_org_name`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_plan_review' AND COLUMN_NAME = 'reviewer_name');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_plan_review` ADD INDEX `idx_plan_review_plan` (`plan_id`, `review_type`, `create_time`)',
    'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_plan_review' AND INDEX_NAME = 'idx_plan_review_plan');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 5. 新增通知场景：站内信文案模板（emg_template）
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO `emg_template`
(`org_id`, `template_type`, `template_code`, `template_name`, `title_template`, `content_template`, `headers`, `description`, `enabled`)
VALUES
(0, 'NOTICE', 'RESOURCE_STOCK_LOW', '物资库存低库存预警',
 '{orgName} 物资「{materialName}」低于预警线',
 '物资「{materialName}」当前库存 {quantity}{unit}，预警线 {warnThreshold}{unit}，请及时补充采购或申请调拨。',
 NULL, '出库、调拨出库或盘点调账后库存低于预警线时提醒物资管理员', 1),
(0, 'NOTICE', 'ATTENDANCE_APP_REVIEW', '考勤申请待审批',
 '{orgName} 有新的{appType}申请待审批',
 '{applicantName} 提交的{appType}申请（{startDate} 至 {endDate}）等待审批，请及时处理。',
 NULL, '请假、加班与异常申诉提交后通知审批人', 1),
(0, 'NOTICE', 'ATTENDANCE_APP_RESULT', '考勤申请审批结果',
 '{orgName} 你的{appType}申请{result}',
 '你提交的{appType}申请（{startDate} 至 {endDate}）已{result}，审批意见：{remark}。',
 NULL, '考勤申请审批通过或驳回后通知申请人本人', 1),
(0, 'NOTICE', 'ASSURANCE_TASK_FLOW', '保障任务流转提醒',
 '{orgName} 保障任务「{taskTitle}」{action}',
 '保障任务「{taskTitle}」（{taskNo}）{action}，时限 {dueAt}，请及时处理。',
 NULL, '保障任务创建、重新分配、提交验收与验收结果通知', 1),
(0, 'NOTICE', 'DOCUMENT_FLOW', '收发文流转提醒',
 '{orgName} 收发文「{docTitle}」{action}',
 '收发文「{docTitle}」（{docNo}）{action}，请及时处理。',
 NULL, '收发文提交审批、审批退回与分发传阅通知', 1),
(0, 'NOTICE', 'RESOURCE_AUDIT_FLOW', '资源台账审核流转',
 '{orgName} 资源台账「{itemName}」{action}',
 '{ledgerType}「{itemName}」{action}，请及时处理。',
 NULL, '7 类资源台账提交待审与审核结果通知', 1),
(0, 'NOTICE', 'PLAN_GUIDANCE', '上级预案指导意见',
 '上级预案指导意见：{planName}',
 '{superiorOrgName} 对预案「{planName}」（{planNo}）下发指导意见：{comment}。请自主评估并按要求组织修订。',
 NULL, '上级在含下级视角对下级预案下发指导意见时通知下级编制人员', 1),
(0, 'NOTICE', 'RESOURCE_SHARE_INCOMING', '收到平台内单位共享物资',
 '{orgName} 收到 {fromOrgName} 共享的应急资源',
 '{fromOrgName} 向你单位共享 {count} 项应急资源：{summary}。请在资源共享中查看并确认接收。',
 NULL, '平台内机构一键共享成功后通知目标机构相关人员', 1);

-- ---------------------------------------------------------------------------
-- 5. 新增通知场景：默认规则（默认启用 SITE 站内信）
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
VALUES
(0, 'RESOURCE_STOCK_LOW', '物资低库存预警', '应急资源', 'WARN', 1, NULL, NULL, 'SITE', 0, NULL, 61,
 '出库/调拨出库/盘点调账后库存低于预警线，通知拥有物资入库或编辑权限的人员', 0),
(0, 'ATTENDANCE_APP_REVIEW', '考勤申请待审批', '应急值守', 'WARN', 1, NULL, NULL, 'SITE', 0, NULL, 62,
 '请假、加班与异常申诉提交后通知拥有考勤审批权限的人员', 0),
(0, 'ATTENDANCE_APP_RESULT', '考勤申请审批结果', '应急值守', 'INFO', 1, NULL, NULL, 'SITE', 0, NULL, 63,
 '考勤申请审批通过或驳回后通知申请人本人', 0),
(0, 'ASSURANCE_TASK_FLOW', '保障任务流转提醒', '应急值守', 'WARN', 1, NULL, NULL, 'SITE', 0, NULL, 64,
 '保障任务创建、重新分配、提交验收与验收结果通知', 0),
(0, 'DOCUMENT_FLOW', '收发文流转提醒', '应急值守', 'WARN', 1, NULL, NULL, 'SITE', 0, NULL, 65,
 '收发文提交审批、审批退回与分发传阅通知', 0),
(0, 'RESOURCE_AUDIT_FLOW', '资源台账审核流转', '应急资源', 'WARN', 1, NULL, NULL, 'SITE', 0, NULL, 66,
 '7 类资源台账提交待审与审核结果通知', 0),
(0, 'PLAN_GUIDANCE', '上级预案指导意见', '应急预案', 'WARN', 1, NULL, NULL, 'SITE', 0, NULL, 67,
 '上级在含下级视角对下级预案下发指导意见时通知下级编制人员', 0),
(0, 'RESOURCE_SHARE_INCOMING', '收到平台内单位共享物资', '应急资源', 'INFO', 1, NULL, NULL, 'SITE', 0, NULL, 68,
 '平台内机构一键共享成功后通知目标机构相关人员', 0);
