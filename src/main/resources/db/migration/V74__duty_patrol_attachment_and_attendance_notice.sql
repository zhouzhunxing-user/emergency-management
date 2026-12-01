-- 巡查现场照片附件与考勤异常提醒场景。

CREATE TABLE `emg_duty_patrol_attachment` (
    `attachment_id` bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`        bigint       NOT NULL COMMENT '机构ID',
    `task_id`       bigint       NOT NULL COMMENT '巡查任务ID',
    `file_name`     varchar(200) NOT NULL COMMENT '原始文件名',
    `stored_name`   varchar(120) NOT NULL COMMENT '存储文件名',
    `file_size`     bigint       NOT NULL DEFAULT 0 COMMENT '文件大小（字节）',
    `content_type`  varchar(100) DEFAULT NULL COMMENT '文件类型',
    `uploaded_by`   bigint       DEFAULT NULL COMMENT '上传人',
    `create_by`     bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`   datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`     bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`   datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`       int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`attachment_id`) USING BTREE,
    KEY `idx_patrol_attachment_task` (`task_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='巡查任务现场照片附件';

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'ATTENDANCE_EXCEPTION', '考勤异常提醒', '应急值守', 'WARN', 1, 'BUSINESS_ADMIN,DUTY_LEADER', NULL,
       'IN_APP', 0, NULL, 7, '迟到、早退、缺勤产生时提醒本人及考勤管理人员', 0
WHERE NOT EXISTS (
    SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'ATTENDANCE_EXCEPTION' AND `org_id` = 0
);
