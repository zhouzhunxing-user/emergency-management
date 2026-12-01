-- 交接班：交班汇总、值班记事与附件、交接签字、接班指派。
CREATE TABLE `emg_duty_handover` (
    `handover_id`        bigint       NOT NULL AUTO_INCREMENT COMMENT '交接单ID',
    `org_id`             bigint       NOT NULL COMMENT '所属机构ID',
    `handover_no`        varchar(40)  NOT NULL COMMENT '交接单号',
    `handover_date`      date         NOT NULL COMMENT '交接日期',
    `shift_id`           bigint                DEFAULT NULL COMMENT '交出班次ID',
    `shift_name`         varchar(50)           DEFAULT NULL COMMENT '交出班次名称',
    `outgoing_leader_id` bigint                DEFAULT NULL COMMENT '交班值班长ID',
    `outgoing_leader_name` varchar(50)         DEFAULT NULL COMMENT '交班值班长姓名',
    `incoming_leader_id` bigint                DEFAULT NULL COMMENT '接班值班长ID',
    `incoming_leader_name` varchar(50)         DEFAULT NULL COMMENT '接班值班长姓名',
    `handover_status`    varchar(20)  NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT草稿/PENDING待签字/CONFIRMED已签字',
    `notes`              text                  DEFAULT NULL COMMENT '值班记事',
    `item_total`         int          NOT NULL DEFAULT 0 COMMENT '交接项总数',
    `focus_total`        int          NOT NULL DEFAULT 0 COMMENT '重点关注数',
    `checked_total`      int          NOT NULL DEFAULT 0 COMMENT '已核对数',
    `face_verified`      tinyint      NOT NULL DEFAULT 0 COMMENT '人脸核验通过',
    `submitted_at`       datetime              DEFAULT NULL COMMENT '生成交接单时间',
    `confirmed_at`       datetime              DEFAULT NULL COMMENT '签字归档时间',
    `create_by`          bigint                DEFAULT NULL COMMENT '创建者',
    `create_time`        datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`          bigint                DEFAULT NULL COMMENT '更新者',
    `update_time`        datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`            int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`handover_id`) USING BTREE,
    UNIQUE KEY `uk_emg_duty_handover_no` (`org_id`, `handover_no`),
    KEY `idx_emg_duty_handover_org_status` (`org_id`, `handover_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-交接班';

CREATE TABLE `emg_duty_handover_item` (
    `item_id`        bigint       NOT NULL AUTO_INCREMENT COMMENT '交接项ID',
    `handover_id`    bigint       NOT NULL COMMENT '交接单ID',
    `record_id`      bigint                DEFAULT NULL COMMENT '台账记录ID，手工补充为空',
    `item_group`     varchar(20)  NOT NULL COMMENT 'UNCLOSED未闭环/FOCUS重点关注/MANUAL手工补充',
    `manual_flag`    tinyint      NOT NULL DEFAULT 0 COMMENT '是否手工补充',
    `record_no`      varchar(40)           DEFAULT NULL COMMENT '事项编号快照',
    `record_title`   varchar(200)          DEFAULT NULL COMMENT '事项标题快照',
    `record_status`  varchar(20)           DEFAULT NULL COMMENT '事项状态快照',
    `source`         varchar(20)           DEFAULT NULL COMMENT '来源快照',
    `owner_name`     varchar(50)           DEFAULT NULL COMMENT '记录人快照',
    `assignee_name`  varchar(50)           DEFAULT NULL COMMENT '责任人快照',
    `focus_flag`     tinyint      NOT NULL DEFAULT 0 COMMENT '重点关注快照',
    `remark`         varchar(500)          DEFAULT NULL COMMENT '交接说明',
    `checked_flag`   tinyint      NOT NULL DEFAULT 0 COMMENT '是否已核对',
    `assigned_to_id` bigint                DEFAULT NULL COMMENT '接班指派给',
    `assigned_to_name` varchar(50)         DEFAULT NULL COMMENT '接班指派人姓名',
    `assigned_at`    datetime              DEFAULT NULL COMMENT '指派时间',
    `sort_order`     int          NOT NULL DEFAULT 0 COMMENT '排序',
    `create_time`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`item_id`) USING BTREE,
    KEY `idx_emg_duty_handover_item_handover` (`handover_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-交接项';

CREATE TABLE `emg_duty_handover_attachment` (
    `attachment_id` bigint       NOT NULL AUTO_INCREMENT COMMENT '附件ID',
    `handover_id`   bigint       NOT NULL COMMENT '交接单ID',
    `file_name`     varchar(255) NOT NULL COMMENT '原始文件名',
    `stored_name`   varchar(255) NOT NULL COMMENT '存储文件名',
    `file_size`     bigint       NOT NULL DEFAULT 0 COMMENT '文件字节数',
    `content_type`  varchar(120)          DEFAULT NULL COMMENT '文件类型',
    `uploaded_by`   bigint                DEFAULT NULL COMMENT '上传人',
    `create_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
    PRIMARY KEY (`attachment_id`) USING BTREE,
    KEY `idx_emg_duty_handover_attachment` (`handover_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-交接班附件';

UPDATE `sys_menu` SET `sort_order` = 4 WHERE `menu_id` = 19;
UPDATE `sys_menu` SET `sort_order` = 5 WHERE `menu_id` = 22;
UPDATE `sys_menu` SET `sort_order` = 6 WHERE `menu_id` = 23;

INSERT INTO `sys_menu`
(`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`, `is_cache`)
VALUES
(24, 10, 3, '交接班', 'M', '/duty/handovers', 'duty/HandoverView', 'emg:duty:handover:list', 'Connection', 1, 1, 1),
(2400, 24, 1, '发起交接', 'F', NULL, NULL, 'emg:duty:handover:create', NULL, 0, 1, 0),
(2401, 24, 2, '交接签字', 'F', NULL, NULL, 'emg:duty:handover:sign', NULL, 0, 1, 0),
(2402, 24, 3, '接班指派', 'F', NULL, NULL, 'emg:duty:handover:assign', NULL, 0, 1, 0),
(2403, 24, 4, '导出交接', 'F', NULL, NULL, 'emg:duty:handover:export', NULL, 0, 1, 0),
(2404, 24, 5, '删除草稿', 'F', NULL, NULL, 'emg:duty:handover:delete', NULL, 0, 1, 0);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`deleted` = 0
  AND r.`status` = 1
  AND r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER')
  AND m.`menu_id` IN (24, 2400, 2401, 2402, 2403, 2404);
