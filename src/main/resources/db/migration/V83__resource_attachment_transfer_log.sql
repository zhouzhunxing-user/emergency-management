-- 资源附件、调拨进度与盘点报告支持。

CREATE TABLE `emg_resource_attachment` (
    `attachment_id` bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`        bigint       NOT NULL COMMENT '机构ID',
    `biz_type`      varchar(30)  NOT NULL COMMENT '业务类型 MATERIAL/STOCK_MOVE/CHECK/TRANSFER',
    `biz_id`        bigint       NOT NULL COMMENT '业务ID',
    `file_name`     varchar(200) NOT NULL COMMENT '原始文件名',
    `stored_name`   varchar(120) NOT NULL COMMENT '存储文件名',
    `file_size`     bigint       NOT NULL DEFAULT 0 COMMENT '文件大小',
    `content_type`  varchar(100) DEFAULT NULL COMMENT '文件类型',
    `uploaded_by`   bigint       DEFAULT NULL COMMENT '上传人',
    `create_by`     bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`   datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`     bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`   datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`       int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`attachment_id`) USING BTREE,
    KEY `idx_resource_attachment_biz` (`biz_type`, `biz_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急资源附件';

CREATE TABLE `emg_resource_transfer_log` (
    `log_id`      bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`      bigint       NOT NULL COMMENT '机构ID',
    `transfer_id` bigint       NOT NULL COMMENT '调拨单ID',
    `action`      varchar(30)  NOT NULL COMMENT 'CREATE/APPROVE/REJECT/OUTBOUND/SIGN/RETURN/EXCEPTION',
    `operator`    varchar(50)  DEFAULT NULL COMMENT '操作人',
    `remark`      varchar(500) DEFAULT NULL COMMENT '说明',
    `create_by`   bigint       DEFAULT NULL COMMENT '创建者',
    `create_time` datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint       DEFAULT NULL COMMENT '更新者',
    `update_time` datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`log_id`) USING BTREE,
    KEY `idx_resource_transfer_log` (`transfer_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急调拨进度日志';

ALTER TABLE `emg_resource_transfer`
    ADD COLUMN `exception_note` varchar(500) DEFAULT NULL COMMENT '异常说明' AFTER `reject_reason`;
