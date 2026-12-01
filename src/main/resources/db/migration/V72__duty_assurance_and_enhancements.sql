-- 应急值守收尾增强：保障任务全流程、巡查分级、考勤考核与补签、交接统计与反馈、收发文附件与导出、通讯录生日。

CREATE TABLE `emg_duty_assurance_task` (
    `task_id`       bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`        bigint       NOT NULL COMMENT '机构ID',
    `task_no`       varchar(40)  NOT NULL COMMENT '任务编号',
    `category`      varchar(40)  NOT NULL COMMENT '任务类别',
    `title`         varchar(200) NOT NULL COMMENT '任务标题',
    `description`   text         DEFAULT NULL COMMENT '任务描述',
    `priority`      varchar(16)  NOT NULL DEFAULT 'NORMAL' COMMENT '优先级 LOW/NORMAL/HIGH/URGENT',
    `owner_id`      bigint       DEFAULT NULL COMMENT '承办人ID',
    `owner_name`    varchar(50)  DEFAULT NULL COMMENT '承办人姓名快照',
    `start_at`      datetime     DEFAULT NULL COMMENT '计划开始时间',
    `due_at`        datetime     NOT NULL COMMENT '完成时限',
    `status`        varchar(24)  NOT NULL DEFAULT 'ASSIGNED' COMMENT 'ASSIGNED/IN_PROGRESS/PENDING_ACCEPT/RETURNED/COMPLETED/CANCELLED',
    `progress`      int          NOT NULL DEFAULT 0 COMMENT '进度百分比',
    `progress_note` varchar(1000) DEFAULT NULL COMMENT '最新进展说明',
    `completed_at`  datetime     DEFAULT NULL COMMENT '完成时间',
    `accept_remark` varchar(500) DEFAULT NULL COMMENT '验收意见',
    `accepted_by`   bigint       DEFAULT NULL COMMENT '验收人',
    `accepted_at`   datetime     DEFAULT NULL COMMENT '验收时间',
    `create_by`     bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`   datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`     bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`   datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`       int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`task_id`) USING BTREE,
    KEY `idx_assurance_org_status` (`org_id`, `status`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守保障任务表';

CREATE TABLE `emg_duty_assurance_log` (
    `log_id`      bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`      bigint       NOT NULL COMMENT '机构ID',
    `task_id`     bigint       NOT NULL COMMENT '任务ID',
    `action`      varchar(40)  NOT NULL COMMENT '动作',
    `actor_id`    bigint       DEFAULT NULL COMMENT '操作人ID',
    `actor_name`  varchar(50)  DEFAULT NULL COMMENT '操作人姓名',
    `remark`      varchar(1000) DEFAULT NULL COMMENT '说明',
    `from_status` varchar(24)  DEFAULT NULL COMMENT '原状态',
    `to_status`   varchar(24)  DEFAULT NULL COMMENT '新状态',
    `create_by`   bigint       DEFAULT NULL COMMENT '创建者',
    `create_time` datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint       DEFAULT NULL COMMENT '更新者',
    `update_time` datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`log_id`) USING BTREE,
    KEY `idx_assurance_log_task` (`task_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='保障任务流转日志';

CREATE TABLE `emg_duty_assurance_attachment` (
    `attachment_id` bigint      NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`        bigint      NOT NULL COMMENT '机构ID',
    `task_id`       bigint      NOT NULL COMMENT '任务ID',
    `file_name`     varchar(160) NOT NULL COMMENT '原始文件名',
    `stored_name`   varchar(160) NOT NULL COMMENT '存储文件名',
    `file_size`     bigint      NOT NULL DEFAULT 0 COMMENT '文件字节数',
    `content_type`  varchar(120) DEFAULT NULL COMMENT '文件类型',
    `uploaded_by`   bigint      DEFAULT NULL COMMENT '上传人',
    `create_by`     bigint      DEFAULT NULL COMMENT '创建者',
    `create_time`   datetime    DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`     bigint      DEFAULT NULL COMMENT '更新者',
    `update_time`   datetime    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`       int         NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`attachment_id`) USING BTREE,
    KEY `idx_assurance_attachment_task` (`task_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='保障任务附件';

CREATE TABLE `emg_duty_document_attachment` (
    `attachment_id` bigint      NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`        bigint      NOT NULL COMMENT '机构ID',
    `document_id`   bigint      NOT NULL COMMENT '收发文ID',
    `file_name`     varchar(160) NOT NULL COMMENT '原始文件名',
    `stored_name`   varchar(160) NOT NULL COMMENT '存储文件名',
    `file_size`     bigint      NOT NULL DEFAULT 0 COMMENT '文件字节数',
    `content_type`  varchar(120) DEFAULT NULL COMMENT '文件类型',
    `uploaded_by`   bigint      DEFAULT NULL COMMENT '上传人',
    `create_by`     bigint      DEFAULT NULL COMMENT '创建者',
    `create_time`   datetime    DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`     bigint      DEFAULT NULL COMMENT '更新者',
    `update_time`   datetime    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`       int         NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`attachment_id`) USING BTREE,
    KEY `idx_document_attachment_doc` (`document_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='收发文附件';

ALTER TABLE `emg_duty_patrol_task`
    ADD COLUMN `priority` varchar(16) NOT NULL DEFAULT 'NORMAL' COMMENT '优先级 LOW/NORMAL/HIGH/URGENT' AFTER `task_status`;

ALTER TABLE `emg_duty_contact`
    ADD COLUMN `birthday` date DEFAULT NULL COMMENT '生日';

ALTER TABLE `emg_duty_attendance`
    ADD COLUMN `makeup_flag` tinyint NOT NULL DEFAULT 0 COMMENT '是否补签 0否 1是',
    ADD COLUMN `makeup_by` bigint DEFAULT NULL COMMENT '补签操作人',
    ADD COLUMN `makeup_time` datetime DEFAULT NULL COMMENT '补签时间';

-- 保障任务页面与按钮
INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`)
VALUES (7200, 10, 7, '保障任务', 'M', '/duty/assurance', 'duty/AssuranceView', 'emg:duty:assurance:list', 'Tickets', 1, 1);
INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`) VALUES
(7201, 7200, 1, '新建保障任务', 'F', 'emg:duty:assurance:create', 1, 1),
(7202, 7200, 2, '分配保障任务', 'F', 'emg:duty:assurance:assign', 1, 1),
(7203, 7200, 3, '办理保障任务', 'F', 'emg:duty:assurance:work', 1, 1),
(7204, 7200, 4, '验收保障任务', 'F', 'emg:duty:assurance:accept', 1, 1),
(7205, 7200, 5, '导出保障任务', 'F', 'emg:duty:assurance:export', 1, 1);

-- 既有页面的新增按钮
INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`) VALUES
(7210, 17, 10, '导出排班', 'F', 'emg:duty:schedule:export', 1, 1),
(7211, 18, 10, '考勤考核汇总', 'F', 'emg:duty:attendance:assess', 1, 1),
(7212, 18, 11, '补签', 'F', 'emg:duty:attendance:makeup', 1, 1),
(7213, 23, 10, '巡查统计', 'F', 'emg:duty:patrol:stats', 1, 1),
(7214, 24, 10, '交接统计', 'F', 'emg:duty:handover:stats', 1, 1),
(7215, 24, 11, '交接反馈', 'F', 'emg:duty:handover:feedback', 1, 1),
(7216, 19, 10, '收发文导出', 'F', 'emg:duty:document:export', 1, 1),
(7217, 19, 11, '收发文附件', 'F', 'emg:duty:document:attachment', 1, 1);

-- 系统管理员：全部新增项
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id` FROM `sys_role` r JOIN `sys_menu` m ON m.`menu_id` BETWEEN 7200 AND 7217
WHERE r.`deleted` = 0 AND r.`role_code` = 'SYS_ADMIN';

-- 机构管理员：全部新增项
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id` FROM `sys_role` r JOIN `sys_menu` m ON m.`menu_id` BETWEEN 7200 AND 7217
WHERE r.`deleted` = 0 AND r.`role_code` = 'BUSINESS_ADMIN';

-- 值班长：保障任务全流程、考核汇总、补签、巡查统计、交接统计与反馈、排班导出、收发文导出与附件
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id` FROM `sys_role` r JOIN `sys_menu` m ON m.`perms` IN (
    'emg:duty:assurance:list', 'emg:duty:assurance:create', 'emg:duty:assurance:assign',
    'emg:duty:assurance:work', 'emg:duty:assurance:accept', 'emg:duty:assurance:export',
    'emg:duty:attendance:assess', 'emg:duty:attendance:makeup',
    'emg:duty:patrol:stats', 'emg:duty:handover:stats', 'emg:duty:handover:feedback',
    'emg:duty:schedule:export', 'emg:duty:document:export', 'emg:duty:document:attachment')
WHERE r.`deleted` = 0 AND r.`role_code` = 'DUTY_LEADER';

-- 值班员：保障任务查看与办理、收发文附件
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id` FROM `sys_role` r JOIN `sys_menu` m ON m.`perms` IN (
    'emg:duty:assurance:list', 'emg:duty:assurance:work', 'emg:duty:document:attachment')
WHERE r.`deleted` = 0 AND r.`role_code` = 'DUTY_OPERATOR';
