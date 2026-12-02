-- 公共底座：统一附件表，供评估、事件、报告、知识文献等新模块复用。

CREATE TABLE `emg_attachment` (
    `attachment_id`    bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`           bigint       NOT NULL COMMENT '所属机构ID',
    `biz_type`         varchar(40)  NOT NULL COMMENT '业务类型：EVAL_EVIDENCE/EVAL_REPLAY/REPORT/EVENT_OUTCOME/KNOWLEDGE',
    `biz_id`           bigint       NOT NULL COMMENT '业务对象ID',
    `file_name`        varchar(255) NOT NULL COMMENT '原始文件名',
    `stored_name`      varchar(120) NOT NULL COMMENT '存储文件名',
    `file_path`        varchar(255) NOT NULL COMMENT '相对存储路径',
    `file_size`        bigint       NOT NULL DEFAULT 0 COMMENT '文件大小（字节）',
    `content_type`     varchar(120)          DEFAULT NULL COMMENT '内容类型',
    `category`         varchar(40)           DEFAULT NULL COMMENT '附件分类',
    `upload_user_id`   bigint                DEFAULT NULL COMMENT '上传人ID',
    `upload_user_name` varchar(50)           DEFAULT NULL COMMENT '上传人姓名',
    `create_by`        bigint                DEFAULT NULL COMMENT '创建者',
    `create_time`      datetime              DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`        bigint                DEFAULT NULL COMMENT '更新者',
    `update_time`      datetime              DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`          int                   DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`attachment_id`) USING BTREE,
    KEY `idx_attachment_biz` (`biz_type`, `biz_id`),
    KEY `idx_attachment_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT ='统一附件表';
