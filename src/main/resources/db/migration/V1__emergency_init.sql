CREATE TABLE `emg_duty_record` (
    `record_id`      bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `record_title`   varchar(200)          DEFAULT NULL COMMENT '记录标题',
    `record_type`    varchar(50)           DEFAULT NULL COMMENT '记录类型',
    `record_content` text                  DEFAULT NULL COMMENT '记录内容',
    `source`         varchar(20)           DEFAULT NULL COMMENT '来源：SYSTEM/VOICE/CUSTOMER/PATROL/MANUAL',
    `owner_id`       bigint                DEFAULT NULL COMMENT '归属当班值班员ID',
    `assignee_id`    bigint                DEFAULT NULL COMMENT '责任人ID',
    `record_status`  varchar(20)           DEFAULT 'PENDING' COMMENT '记录状态',
    `happen_time`    datetime              DEFAULT NULL COMMENT '发生时间',
    `remark`         varchar(500)          DEFAULT NULL COMMENT '备注',
    `create_by`      bigint                DEFAULT NULL COMMENT '创建者',
    `create_time`    datetime              DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`      bigint                DEFAULT NULL COMMENT '更新者',
    `update_time`    datetime              DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`        int                   DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`record_id`) USING BTREE,
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-信息记录表';
