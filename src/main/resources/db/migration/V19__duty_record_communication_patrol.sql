-- 正式上线信息记录、通信受理、日常巡查。
-- 信息记录是统一台账；通信受理与日常巡查登记后自动生成台账记录，处理闭环仍在信息记录中完成。

ALTER TABLE `emg_duty_record`
    ADD COLUMN `record_no`      varchar(40)  NULL COMMENT '事项编号' AFTER `record_id`,
    ADD COLUMN `owner_name`     varchar(50)  NULL COMMENT '记录人姓名快照' AFTER `owner_id`,
    ADD COLUMN `assignee_name`  varchar(50)  NULL COMMENT '责任人姓名快照' AFTER `assignee_id`,
    ADD COLUMN `shift_date`     date         NULL COMMENT '所属班次日期' AFTER `shift_id`,
    ADD COLUMN `shift_name`     varchar(50)  NULL COMMENT '班次名称快照' AFTER `shift_date`,
    ADD COLUMN `focus_flag`     tinyint      NOT NULL DEFAULT 0 COMMENT '是否重点关注' AFTER `record_status`,
    ADD COLUMN `location`       varchar(200) NULL COMMENT '发生地点' AFTER `happen_time`,
    ADD COLUMN `involved_unit`  varchar(200) NULL COMMENT '涉及单位' AFTER `location`,
    ADD COLUMN `contact_name`   varchar(50)  NULL COMMENT '联系人' AFTER `involved_unit`,
    ADD COLUMN `contact_phone`  varchar(50)  NULL COMMENT '联系电话' AFTER `contact_name`,
    ADD COLUMN `source_no`      varchar(100) NULL COMMENT '来源编号' AFTER `source`,
    ADD COLUMN `source_summary` varchar(500) NULL COMMENT '来源摘要' AFTER `source_no`,
    ADD COLUMN `source_ref_id`  bigint       NULL COMMENT '来源业务ID：通信来电或巡查任务' AFTER `source_summary`,
    ADD COLUMN `extra_fields`   text         NULL COMMENT '类型扩展字段JSON' AFTER `contact_phone`,
    ADD COLUMN `process_result` text         NULL COMMENT '处理结果' AFTER `remark`,
    ADD COLUMN `process_follow_up` varchar(500) NULL COMMENT '后续要求' AFTER `process_result`,
    ADD COLUMN `completed_at`   datetime     NULL COMMENT '办结时间' AFTER `process_follow_up`,
    ADD COLUMN `archived_at`    datetime     NULL COMMENT '归档时间' AFTER `completed_at`,
    ADD UNIQUE KEY `uk_emg_duty_record_no` (`org_id`, `record_no`),
    ADD KEY `idx_emg_duty_record_status` (`org_id`, `record_status`),
    ADD KEY `idx_emg_duty_record_shift_date` (`org_id`, `shift_date`);

UPDATE `emg_duty_record` r
LEFT JOIN `emg_duty_shift` s ON s.`shift_id` = r.`shift_id`
LEFT JOIN `sys_user` o ON o.`user_id` = r.`owner_id`
LEFT JOIN `sys_user` a ON a.`user_id` = r.`assignee_id`
SET r.`record_no` = CONCAT('XX-', DATE_FORMAT(COALESCE(r.`happen_time`, r.`create_time`), '%Y%m%d'), '-', LPAD(r.`record_id`, 3, '0')),
    r.`owner_name` = COALESCE(o.`nick_name`, ''),
    r.`assignee_name` = COALESCE(a.`nick_name`, ''),
    r.`shift_date` = DATE(COALESCE(r.`happen_time`, r.`create_time`)),
    r.`shift_name` = COALESCE(s.`shift_name`, '未关联班次')
WHERE r.`record_no` IS NULL;

CREATE TABLE `emg_duty_record_attachment` (
    `attachment_id` bigint       NOT NULL AUTO_INCREMENT COMMENT '附件ID',
    `record_id`     bigint                DEFAULT NULL COMMENT '事项ID，上传后绑定',
    `file_name`     varchar(255) NOT NULL COMMENT '原始文件名',
    `stored_name`   varchar(255) NOT NULL COMMENT '存储文件名',
    `file_size`     bigint       NOT NULL DEFAULT 0 COMMENT '文件字节数',
    `content_type`  varchar(120)          DEFAULT NULL COMMENT '文件类型',
    `uploaded_by`   bigint                DEFAULT NULL COMMENT '上传人',
    `create_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
    PRIMARY KEY (`attachment_id`) USING BTREE,
    KEY `idx_emg_duty_attachment_record` (`record_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='信息记录附件';

CREATE TABLE `emg_duty_record_log` (
    `log_id`        bigint       NOT NULL AUTO_INCREMENT COMMENT '日志ID',
    `record_id`     bigint       NOT NULL COMMENT '事项ID',
    `action`        varchar(50)  NOT NULL COMMENT '动作',
    `operator_id`   bigint                DEFAULT NULL COMMENT '操作人ID',
    `operator_name` varchar(50)           DEFAULT NULL COMMENT '操作人姓名快照',
    `remark`        varchar(500)          DEFAULT NULL COMMENT '说明',
    `create_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    PRIMARY KEY (`log_id`) USING BTREE,
    KEY `idx_emg_duty_record_log_record` (`record_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='信息记录处理时间线';

CREATE TABLE `emg_duty_call` (
    `call_id`         bigint       NOT NULL AUTO_INCREMENT COMMENT '来电ID',
    `org_id`          bigint       NOT NULL COMMENT '所属机构ID',
    `channel`         varchar(20)  NOT NULL COMMENT '受理渠道：VOICE语音/CUSTOMER客服',
    `call_time`       datetime     NOT NULL COMMENT '呼入时间',
    `contact_number`  varchar(50)           DEFAULT NULL COMMENT '来电号码或工单号',
    `caller_name`     varchar(100)          DEFAULT NULL COMMENT '来电方',
    `receiver_id`     bigint                DEFAULT NULL COMMENT '受理人ID',
    `receiver_name`   varchar(50)           DEFAULT NULL COMMENT '受理人姓名',
    `call_summary`    varchar(500)          DEFAULT NULL COMMENT '通话摘要',
    `duration_seconds` int         NOT NULL DEFAULT 0 COMMENT '通话时长（秒）',
    `work_order_no`   varchar(100)          DEFAULT NULL COMMENT '客服工单号',
    `call_status`     varchar(20)  NOT NULL DEFAULT 'WAITING' COMMENT 'WAITING待登记/REGISTERED已登记',
    `record_id`       bigint                DEFAULT NULL COMMENT '已生成的台账记录ID',
    `create_by`       bigint                DEFAULT NULL COMMENT '创建者',
    `create_time`     datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`       bigint                DEFAULT NULL COMMENT '更新者',
    `update_time`     datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`         int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`call_id`) USING BTREE,
    KEY `idx_emg_duty_call_org_time` (`org_id`, `call_time`),
    KEY `idx_emg_duty_call_record` (`record_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-通信受理';

CREATE TABLE `emg_duty_patrol_task` (
    `task_id`      bigint       NOT NULL AUTO_INCREMENT COMMENT '巡查任务ID',
    `org_id`       bigint       NOT NULL COMMENT '所属机构ID',
    `point_name`   varchar(200) NOT NULL COMMENT '巡查点位',
    `patrol_item`  varchar(300)          DEFAULT NULL COMMENT '巡查内容',
    `plan_time`    datetime     NOT NULL COMMENT '计划时间',
    `owner_id`     bigint                DEFAULT NULL COMMENT '责任人ID',
    `owner_name`   varchar(50)           DEFAULT NULL COMMENT '责任人姓名快照',
    `task_status`  varchar(20)  NOT NULL DEFAULT 'TODO' COMMENT 'TODO待巡查/RECTIFYING整改中/ACCEPTED已验收',
    `issue_type`   varchar(30)           DEFAULT NULL COMMENT '问题类别：EQUIPMENT/ROAD',
    `issue_desc`   varchar(1000)         DEFAULT NULL COMMENT '发现问题',
    `deadline`     datetime              DEFAULT NULL COMMENT '整改时限',
    `record_id`    bigint                DEFAULT NULL COMMENT '已生成的台账记录ID',
    `accepted_at`  datetime              DEFAULT NULL COMMENT '验收时间',
    `create_by`    bigint                DEFAULT NULL COMMENT '创建者',
    `create_time`  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`    bigint                DEFAULT NULL COMMENT '更新者',
    `update_time`  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`task_id`) USING BTREE,
    KEY `idx_emg_duty_patrol_org_time` (`org_id`, `plan_time`),
    KEY `idx_emg_duty_patrol_record` (`record_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-日常巡查任务';

INSERT INTO `sys_menu`
(`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`, `is_cache`)
VALUES
(19, 10, 3, '信息记录', 'M', '/duty/records', 'duty/DutyRecordList', 'emg:duty:record:list', 'Document', 1, 1, 1),
(1900, 19, 1, '查看详情', 'F', NULL, NULL, 'emg:duty:record:view', NULL, 0, 1, 0),
(1901, 19, 2, '登记事项', 'F', NULL, NULL, 'emg:duty:record:create', NULL, 0, 1, 0),
(1902, 19, 3, '编辑事项', 'F', NULL, NULL, 'emg:duty:record:edit', NULL, 0, 1, 0),
(1903, 19, 4, '删除事项', 'F', NULL, NULL, 'emg:duty:record:delete', NULL, 0, 1, 0),
(1904, 19, 5, '处理事项', 'F', NULL, NULL, 'emg:duty:record:process', NULL, 0, 1, 0),
(1905, 19, 6, '转派事项', 'F', NULL, NULL, 'emg:duty:record:assign', NULL, 0, 1, 0),
(1906, 19, 7, '重点关注', 'F', NULL, NULL, 'emg:duty:record:focus', NULL, 0, 1, 0),
(1907, 19, 8, '归档事项', 'F', NULL, NULL, 'emg:duty:record:archive', NULL, 0, 1, 0),
(1908, 19, 9, '导出事项', 'F', NULL, NULL, 'emg:duty:record:export', NULL, 0, 1, 0),
(1909, 19, 10, '上传附件', 'F', NULL, NULL, 'emg:duty:record:attachment', NULL, 0, 1, 0),
(22, 10, 4, '通信受理', 'M', '/duty/communications', 'duty/CommunicationView', 'emg:duty:comm:list', 'Phone', 1, 1, 1),
(2200, 22, 1, '登记来电', 'F', NULL, NULL, 'emg:duty:comm:register', NULL, 0, 1, 0),
(23, 10, 5, '日常巡查', 'M', '/duty/patrols', 'duty/PatrolView', 'emg:duty:patrol:list', 'Aim', 1, 1, 1),
(2300, 23, 1, '上报异常', 'F', NULL, NULL, 'emg:duty:patrol:report', NULL, 0, 1, 0);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`deleted` = 0 AND r.`status` = 1
  AND r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER', 'DUTY_OPERATOR')
  AND m.`menu_id` IN (19, 1900, 1908, 22, 23);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`deleted` = 0 AND r.`status` = 1
  AND r.`role_code` = 'DUTY_OPERATOR'
  AND m.`menu_id` IN (1901, 1902, 1903, 1909);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`deleted` = 0 AND r.`status` = 1
  AND r.`role_code` IN ('DUTY_LEADER', 'DUTY_OPERATOR')
  AND m.`menu_id` IN (1904, 1905, 2200, 2300);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, 1906
FROM `sys_role` r
WHERE r.`deleted` = 0 AND r.`status` = 1 AND r.`role_code` = 'DUTY_LEADER';

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, 1907
FROM `sys_role` r
WHERE r.`deleted` = 0 AND r.`status` = 1 AND r.`role_code` = 'DUTY_LEADER';

INSERT INTO `emg_duty_call`
(`org_id`, `channel`, `call_time`, `contact_number`, `caller_name`, `receiver_id`, `receiver_name`,
 `call_summary`, `duration_seconds`, `work_order_no`, `call_status`, `create_by`, `create_time`, `update_time`)
VALUES
(1, 'VOICE', TIMESTAMP(CURDATE(), '09:06:00'), '0311-8522****', '高速交警一支队', 3, '王敏',
 '请求协查事故车辆，需调取 K128 路段监控', 65, NULL, 'WAITING', 3, NOW(), NOW()),
(1, 'VOICE', TIMESTAMP(CURDATE(), '09:22:00'), '138****6621', '养护二工区 · 李工', 3, '王敏',
 '上报石安高速 K302 路面积水，请安排处置', 47, NULL, 'WAITING', 3, NOW(), NOW()),
(1, 'CUSTOMER', TIMESTAMP(CURDATE(), '10:12:00'), CONCAT('GD-', DATE_FORMAT(CURDATE(), '%Y%m%d'), '-2201'), '投诉人 · 刘女士', 3, '王敏',
 '服务区卫生间停水，要求尽快恢复并反馈', 251, CONCAT('GD-', DATE_FORMAT(CURDATE(), '%Y%m%d'), '-2201'), 'WAITING', 3, NOW(), NOW());

INSERT INTO `emg_duty_patrol_task`
(`org_id`, `point_name`, `patrol_item`, `plan_time`, `owner_id`, `owner_name`, `task_status`,
 `create_by`, `create_time`, `update_time`)
VALUES
(1, '省路网中心机房', 'UPS、空调和消防设备', TIMESTAMP(CURDATE(), '08:30:00'), 3, '王敏', 'ACCEPTED', 3, NOW(), NOW()),
(1, '京石高速 K128 收费站', '收费广场照明、监控', TIMESTAMP(CURDATE(), '10:00:00'), 4, '张磊', 'ACCEPTED', 3, NOW(), NOW()),
(1, '石安高速 K302 养护作业区', '施工围挡、警示标志', TIMESTAMP(CURDATE(), '14:00:00'), 4, '张磊', 'TODO', 3, NOW(), NOW()),
(1, '省界主线站 ETC 车道', 'ETC 天线与栏杆机', TIMESTAMP(CURDATE(), '16:00:00'), 3, '王敏', 'TODO', 3, NOW(), NOW());
