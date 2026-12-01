-- 收发文版本快照与审批超时通知场景。

CREATE TABLE `emg_duty_document_version` (
    `version_id`  bigint      NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`      bigint      NOT NULL COMMENT '机构ID',
    `document_id` bigint      NOT NULL COMMENT '收发文ID',
    `version`     int         NOT NULL COMMENT '版本号',
    `status`      varchar(24) NOT NULL COMMENT '当时状态',
    `title`       varchar(200) NOT NULL COMMENT '当时标题',
    `content`     longtext    NOT NULL COMMENT '当时正文',
    `change_by`   bigint      DEFAULT NULL COMMENT '操作人',
    `change_name` varchar(50) DEFAULT NULL COMMENT '操作人姓名',
    `create_by`   bigint      DEFAULT NULL COMMENT '创建者',
    `create_time` datetime    DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint      DEFAULT NULL COMMENT '更新者',
    `update_time` datetime    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int         NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`version_id`) USING BTREE,
    KEY `idx_document_version_doc` (`document_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='收发文版本快照';

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'DOCUMENT_APPROVAL_OVERDUE', '收发文审批超时', '应急值守', 'WARN', 1, 'BUSINESS_ADMIN,DUTY_LEADER', NULL,
       'IN_APP', 0, NULL, 6, '收发文提交审批超过 2 小时未处理时提醒审批人', 0
WHERE NOT EXISTS (
    SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'DOCUMENT_APPROVAL_OVERDUE' AND `org_id` = 0
);
