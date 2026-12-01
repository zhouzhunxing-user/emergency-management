-- 6.2.3 应急预案管理：配置、参考文件、模板、预案、事件、处置方案、案例、演练与通知。

-- 预案配置（复审周期、演练提醒天数等）
CREATE TABLE `emg_plan_setting` (
    `setting_id`          bigint      NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`              bigint      NOT NULL COMMENT '机构ID',
    `review_cycle_months` int         NOT NULL DEFAULT 12 COMMENT '预案复审周期（月）',
    `review_warn_days`    int         NOT NULL DEFAULT 30 COMMENT '复审提醒提前天数',
    `drill_warn_days`     int         NOT NULL DEFAULT 7 COMMENT '演练提醒提前天数',
    `remark`              varchar(300) DEFAULT NULL COMMENT '说明',
    `create_by`           bigint      DEFAULT NULL COMMENT '创建者',
    `create_time`         datetime    DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`           bigint      DEFAULT NULL COMMENT '更新者',
    `update_time`         datetime    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`             int         NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`setting_id`) USING BTREE,
    UNIQUE KEY `uk_plan_setting_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急预案配置表';

-- 上级参考文件（总体预案、指导意见、管理办法等）
CREATE TABLE `emg_plan_basis_doc` (
    `doc_id`      bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`      bigint       NOT NULL COMMENT '机构ID',
    `title`       varchar(200) NOT NULL COMMENT '文件名称',
    `category`    varchar(50)  DEFAULT NULL COMMENT '文件类型',
    `issuer`      varchar(100) DEFAULT NULL COMMENT '发文单位',
    `doc_no`      varchar(80)  DEFAULT NULL COMMENT '发文字号',
    `doc_version` varchar(50)  DEFAULT NULL COMMENT '版本',
    `issued_at`   date         DEFAULT NULL COMMENT '发布日期',
    `status`      varchar(20)  NOT NULL DEFAULT 'CURRENT' COMMENT '状态 CURRENT现行/ABOLISHED已废止',
    `summary`     varchar(1000) DEFAULT NULL COMMENT '摘要',
    `file_name`   varchar(200) DEFAULT NULL COMMENT '附件名称',
    `create_by`   bigint       DEFAULT NULL COMMENT '创建者',
    `create_time` datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint       DEFAULT NULL COMMENT '更新者',
    `update_time` datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`doc_id`) USING BTREE,
    KEY `idx_plan_basis_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急预案参考文件表';

-- 应急预案模板
CREATE TABLE `emg_plan_template` (
    `template_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`          bigint       NOT NULL COMMENT '机构ID',
    `template_code`   varchar(40)  NOT NULL COMMENT '模板编号',
    `template_name`   varchar(200) NOT NULL COMMENT '模板名称',
    `category`        varchar(20)  NOT NULL DEFAULT '专项预案' COMMENT '预案类型',
    `event_type`      varchar(30)  NOT NULL COMMENT '事件类别',
    `levels`          varchar(100) DEFAULT NULL COMMENT '适用级别，逗号分隔',
    `impacts`         varchar(100) DEFAULT NULL COMMENT '影响程度，逗号分隔',
    `impact_scope`    varchar(20)  DEFAULT NULL COMMENT '影响范围',
    `roads`           varchar(300) DEFAULT NULL COMMENT '适用路段',
    `direction`       varchar(20)  DEFAULT NULL COMMENT '行车方向',
    `region`          varchar(100) DEFAULT NULL COMMENT '管辖区域',
    `env_factors`     varchar(300) DEFAULT NULL COMMENT '环境因素，逗号分隔',
    `keywords`        varchar(300) DEFAULT NULL COMMENT '关键字，逗号分隔',
    `version`         varchar(20)  NOT NULL DEFAULT 'V1.0' COMMENT '版本号',
    `status`          varchar(20)  NOT NULL DEFAULT 'DRAFT' COMMENT '状态 DRAFT/PENDING/PUBLISHED/DISABLED',
    `effective_date`  date         DEFAULT NULL COMMENT '生效日期',
    `usage_count`     int          NOT NULL DEFAULT 0 COMMENT '使用次数',
    `owner_name`      varchar(50)  DEFAULT NULL COMMENT '维护人',
    `description`     varchar(1000) DEFAULT NULL COMMENT '说明',
    `nodes_json`      mediumtext   COMMENT '处置流程节点JSON',
    `tasks_json`      mediumtext   COMMENT '任务规则JSON',
    `resources_json`  mediumtext   COMMENT '联动物资JSON',
    `staff_json`      mediumtext   COMMENT '联动人员规则JSON',
    `variables_json`  mediumtext   COMMENT '变量JSON',
    `create_by`       bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`     datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`       bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`     datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`         int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`template_id`) USING BTREE,
    KEY `idx_plan_template_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急预案模板表';

-- 模板修改记录
CREATE TABLE `emg_plan_template_log` (
    `log_id`      bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`      bigint       NOT NULL COMMENT '机构ID',
    `template_id` bigint       NOT NULL COMMENT '模板ID',
    `action`      varchar(20)  NOT NULL COMMENT '动作 CREATE/UPDATE/PUBLISH/DISABLE/FEEDBACK',
    `version`     varchar(20)  DEFAULT NULL COMMENT '版本号',
    `operator`    varchar(50)  DEFAULT NULL COMMENT '操作人',
    `note`        varchar(500) DEFAULT NULL COMMENT '说明',
    `create_by`   bigint       DEFAULT NULL COMMENT '创建者',
    `create_time` datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint       DEFAULT NULL COMMENT '更新者',
    `update_time` datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`log_id`) USING BTREE,
    KEY `idx_plan_template_log` (`template_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急预案模板修改记录表';

-- 模板使用反馈
CREATE TABLE `emg_plan_template_feedback` (
    `feedback_id` bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`      bigint       NOT NULL COMMENT '机构ID',
    `template_id` bigint       NOT NULL COMMENT '模板ID',
    `user_name`   varchar(50)  DEFAULT NULL COMMENT '反馈人',
    `role_name`   varchar(50)  DEFAULT NULL COMMENT '岗位',
    `score`       decimal(3,1) DEFAULT NULL COMMENT '评分 1-5',
    `content`     varchar(500) DEFAULT NULL COMMENT '反馈内容',
    `feedback_date` date       DEFAULT NULL COMMENT '反馈日期',
    `create_by`   bigint       DEFAULT NULL COMMENT '创建者',
    `create_time` datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint       DEFAULT NULL COMMENT '更新者',
    `update_time` datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`feedback_id`) USING BTREE,
    KEY `idx_plan_template_feedback` (`template_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急预案模板反馈表';

-- 应急预案
CREATE TABLE `emg_plan_doc` (
    `plan_id`        bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`         bigint       NOT NULL COMMENT '机构ID',
    `plan_code`      varchar(40)  NOT NULL COMMENT '预案编号',
    `plan_name`      varchar(200) NOT NULL COMMENT '预案名称',
    `category`       varchar(20)  NOT NULL DEFAULT '专项预案' COMMENT '预案类型',
    `event_type`     varchar(30)  NOT NULL COMMENT '事件类别',
    `levels`         varchar(100) DEFAULT NULL COMMENT '适用级别，逗号分隔',
    `impacts`        varchar(100) DEFAULT NULL COMMENT '影响程度，逗号分隔',
    `impact_scope`   varchar(20)  DEFAULT NULL COMMENT '影响范围',
    `roads`          varchar(300) DEFAULT NULL COMMENT '适用路段',
    `direction`      varchar(20)  DEFAULT NULL COMMENT '行车方向',
    `region`         varchar(100) DEFAULT NULL COMMENT '管辖区域',
    `env_factors`    varchar(300) DEFAULT NULL COMMENT '环境因素，逗号分隔',
    `keywords`       varchar(300) DEFAULT NULL COMMENT '关键字，逗号分隔',
    `template_id`    bigint       DEFAULT NULL COMMENT '来源模板ID',
    `basis_doc_ids`  varchar(300) DEFAULT NULL COMMENT '编制依据文件ID，逗号分隔',
    `version`        varchar(20)  NOT NULL DEFAULT 'V1.0' COMMENT '版本号',
    `status`         varchar(20)  NOT NULL DEFAULT 'DRAFT' COMMENT '状态 DRAFT/PENDING/TO_PUBLISH/PUBLISHED/ABOLISHED',
    `effective_date` date         DEFAULT NULL COMMENT '生效日期',
    `expire_date`    date         DEFAULT NULL COMMENT '失效日期',
    `review_due_date` date        DEFAULT NULL COMMENT '下次复审日期',
    `owner_name`     varchar(50)  DEFAULT NULL COMMENT '编制人',
    `owner_id`       bigint       DEFAULT NULL COMMENT '编制人ID',
    `description`    varchar(1000) DEFAULT NULL COMMENT '说明',
    `nodes_json`     mediumtext   COMMENT '处置流程节点JSON',
    `tasks_json`     mediumtext   COMMENT '任务规则JSON',
    `resources_json` mediumtext   COMMENT '联动物资JSON',
    `staff_json`     mediumtext   COMMENT '联动人员规则JSON',
    `source`         varchar(20)  NOT NULL DEFAULT 'MANUAL' COMMENT '来源 MANUAL/TEMPLATE/BATCH/EVENT',
    `publish_by`     varchar(50)  DEFAULT NULL COMMENT '发布人',
    `publish_time`   datetime     DEFAULT NULL COMMENT '发布时间',
    `approver`       varchar(50)  DEFAULT NULL COMMENT '审核人',
    `approve_time`   datetime     DEFAULT NULL COMMENT '审核时间',
    `approve_remark` varchar(500) DEFAULT NULL COMMENT '审核意见',
    `abolish_reason` varchar(300) DEFAULT NULL COMMENT '废止原因',
    `create_by`      bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`    datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`      bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`    datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`        int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`plan_id`) USING BTREE,
    KEY `idx_plan_doc_org` (`org_id`),
    KEY `idx_plan_doc_status` (`status`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急预案表';

-- 预案版本记录
CREATE TABLE `emg_plan_version` (
    `version_id`   bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`       bigint       NOT NULL COMMENT '机构ID',
    `plan_id`      bigint       NOT NULL COMMENT '预案ID',
    `version`      varchar(20)  NOT NULL COMMENT '版本号',
    `status`       varchar(20)  DEFAULT NULL COMMENT '版本状态',
    `operator`     varchar(50)  DEFAULT NULL COMMENT '操作人',
    `change_note`  varchar(500) DEFAULT NULL COMMENT '变更说明',
    `content_json` mediumtext   COMMENT '版本内容快照JSON',
    `create_by`    bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`  datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`    bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`  datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`version_id`) USING BTREE,
    KEY `idx_plan_version_plan` (`plan_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急预案版本表';

-- 突发事件（上游推送或人工登记）
CREATE TABLE `emg_plan_event` (
    `event_id`         bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`           bigint       NOT NULL COMMENT '机构ID',
    `event_no`         varchar(40)  NOT NULL COMMENT '事件编号',
    `title`            varchar(200) NOT NULL COMMENT '事件标题',
    `category`         varchar(30)  NOT NULL COMMENT '事件类别',
    `event_type`       varchar(50)  DEFAULT NULL COMMENT '事件细类',
    `level`            varchar(10)  DEFAULT NULL COMMENT '事件级别',
    `level_source`     varchar(20)  DEFAULT NULL COMMENT '级别来源',
    `impact_degree`    varchar(20)  DEFAULT NULL COMMENT '影响程度',
    `impact_source`    varchar(20)  DEFAULT NULL COMMENT '影响程度来源',
    `impact_scope`     varchar(200) DEFAULT NULL COMMENT '影响范围',
    `road`             varchar(200) DEFAULT NULL COMMENT '路线',
    `direction`        varchar(20)  DEFAULT NULL COMMENT '方向',
    `region`           varchar(100) DEFAULT NULL COMMENT '区域',
    `location`         varchar(200) DEFAULT NULL COMMENT '位置',
    `occurred_at`      datetime     DEFAULT NULL COMMENT '发生时间',
    `source_system`    varchar(100) DEFAULT NULL COMMENT '来源系统',
    `reporter`         varchar(100) DEFAULT NULL COMMENT '上报人',
    `status`           varchar(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/GENERATED/PUSHED/HANDLING/CLOSED',
    `description`      varchar(1000) DEFAULT NULL COMMENT '事件描述',
    `keywords`         varchar(300) DEFAULT NULL COMMENT '关键字，逗号分隔',
    `casualties`       varchar(100) DEFAULT NULL COMMENT '伤亡情况',
    `weather`          varchar(50)  DEFAULT NULL COMMENT '天气',
    `vehicles`         varchar(100) DEFAULT NULL COMMENT '车辆情况',
    `linked_plan_id`   bigint       DEFAULT NULL COMMENT '关联预案ID',
    `linked_template_id` bigint     DEFAULT NULL COMMENT '匹配模板ID',
    `generated_at`     datetime     DEFAULT NULL COMMENT '方案生成时间',
    `pushed_at`        datetime     DEFAULT NULL COMMENT '推送时间',
    `receipt`          varchar(300) DEFAULT NULL COMMENT '推送回执',
    `create_by`        bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`      datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`        bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`      datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`          int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`event_id`) USING BTREE,
    KEY `idx_plan_event_org` (`org_id`),
    KEY `idx_plan_event_status` (`status`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急预案关联事件表';

-- 事件时间线
CREATE TABLE `emg_plan_event_log` (
    `log_id`      bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`      bigint       NOT NULL COMMENT '机构ID',
    `event_id`    bigint       NOT NULL COMMENT '事件ID',
    `action`      varchar(30)  NOT NULL COMMENT '动作',
    `title`       varchar(100) NOT NULL COMMENT '节点标题',
    `content`     varchar(500) DEFAULT NULL COMMENT '节点说明',
    `operator`    varchar(50)  DEFAULT NULL COMMENT '操作人',
    `log_time`    datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间',
    `create_by`   bigint       DEFAULT NULL COMMENT '创建者',
    `create_time` datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint       DEFAULT NULL COMMENT '更新者',
    `update_time` datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`log_id`) USING BTREE,
    KEY `idx_plan_event_log` (`event_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急预案事件时间线表';

-- 预案附件（参考文件、事件过程视频/轨迹/指令）
CREATE TABLE `emg_plan_attachment` (
    `attachment_id` bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`        bigint       NOT NULL COMMENT '机构ID',
    `biz_type`      varchar(30)  NOT NULL COMMENT '业务类型 BASIS_DOC/EVENT/DISPOSAL',
    `biz_id`        bigint       NOT NULL COMMENT '业务ID',
    `category`      varchar(20)  DEFAULT NULL COMMENT '类别 视频/指令/轨迹/其他',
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
    KEY `idx_plan_attachment_biz` (`biz_type`, `biz_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急预案附件表';

-- 应急处置方案
CREATE TABLE `emg_plan_disposal` (
    `disposal_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`          bigint       NOT NULL COMMENT '机构ID',
    `disposal_no`     varchar(40)  NOT NULL COMMENT '方案编号',
    `event_id`        bigint       NOT NULL COMMENT '事件ID',
    `template_id`     bigint       DEFAULT NULL COMMENT '模板ID',
    `plan_id`         bigint       DEFAULT NULL COMMENT '预案ID',
    `plan_version`    varchar(20)  DEFAULT NULL COMMENT '预案版本',
    `status`          varchar(20)  NOT NULL DEFAULT 'DRAFT' COMMENT '状态 DRAFT/PUSHED',
    `created_by_name` varchar(50)  DEFAULT NULL COMMENT '生成人',
    `nodes_json`      mediumtext   COMMENT '流程节点快照JSON',
    `tasks_json`      mediumtext   COMMENT '任务快照JSON',
    `resources_json`  mediumtext   COMMENT '物资快照JSON',
    `staff_json`      mediumtext   COMMENT '人员快照JSON',
    `adjustments_json` mediumtext  COMMENT '人工调整JSON',
    `pushed_at`       datetime     DEFAULT NULL COMMENT '推送时间',
    `push_target`     varchar(100) DEFAULT NULL COMMENT '推送目标',
    `push_tasks`      int          DEFAULT NULL COMMENT '推送任务数',
    `push_nodes`      int          DEFAULT NULL COMMENT '推送节点数',
    `receipt`         varchar(300) DEFAULT NULL COMMENT '回执',
    `create_by`       bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`     datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`       bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`     datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`         int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`disposal_id`) USING BTREE,
    KEY `idx_plan_disposal_event` (`event_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急处置方案表';

-- 推送记录
CREATE TABLE `emg_plan_push` (
    `push_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`      bigint       NOT NULL COMMENT '机构ID',
    `event_id`    bigint       NOT NULL COMMENT '事件ID',
    `disposal_id` bigint       DEFAULT NULL COMMENT '方案ID',
    `target`      varchar(100) DEFAULT NULL COMMENT '推送目标',
    `tasks`       int          DEFAULT NULL COMMENT '任务数',
    `nodes`       int          DEFAULT NULL COMMENT '节点数',
    `operator`    varchar(50)  DEFAULT NULL COMMENT '操作人',
    `push_time`   datetime     DEFAULT NULL COMMENT '推送时间',
    `status`      varchar(20)  DEFAULT NULL COMMENT '状态',
    `receipt`     varchar(300) DEFAULT NULL COMMENT '回执',
    `create_by`   bigint       DEFAULT NULL COMMENT '创建者',
    `create_time` datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint       DEFAULT NULL COMMENT '更新者',
    `update_time` datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`push_id`) USING BTREE,
    KEY `idx_plan_push_event` (`event_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急预案推送记录表';

-- 专家评价
CREATE TABLE `emg_plan_review` (
    `review_id`    bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`       bigint       NOT NULL COMMENT '机构ID',
    `event_id`     bigint       NOT NULL COMMENT '事件ID',
    `disposal_id`  bigint       DEFAULT NULL COMMENT '方案ID',
    `expert_name`  varchar(50)  NOT NULL COMMENT '专家姓名',
    `expert_field` varchar(50)  DEFAULT NULL COMMENT '专业领域',
    `score`        decimal(5,2) DEFAULT NULL COMMENT '评分',
    `opinion`      varchar(1000) DEFAULT NULL COMMENT '评价意见',
    `review_date`  date         DEFAULT NULL COMMENT '评价日期',
    `create_by`    bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`  datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`    bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`  datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`review_id`) USING BTREE,
    KEY `idx_plan_review_event` (`event_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急预案专家评价表';

-- 历史案例
CREATE TABLE `emg_plan_case` (
    `case_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`      bigint       NOT NULL COMMENT '机构ID',
    `title`       varchar(200) NOT NULL COMMENT '案例标题',
    `event_type`  varchar(30)  NOT NULL COMMENT '事件类别',
    `level`       varchar(10)  DEFAULT NULL COMMENT '事件级别',
    `case_date`   date         DEFAULT NULL COMMENT '发生日期',
    `location`    varchar(200) DEFAULT NULL COMMENT '发生地点',
    `plan_id`     bigint       DEFAULT NULL COMMENT '关联预案ID',
    `duration`    varchar(50)  DEFAULT NULL COMMENT '处置时长',
    `summary`     varchar(1000) DEFAULT NULL COMMENT '案例摘要',
    `resources`   varchar(500) DEFAULT NULL COMMENT '使用资源',
    `evaluation`  varchar(1000) DEFAULT NULL COMMENT '复盘结论',
    `keywords`    varchar(300) DEFAULT NULL COMMENT '关键字，逗号分隔',
    `steps_json`  mediumtext   COMMENT '处置步骤JSON',
    `create_by`   bigint       DEFAULT NULL COMMENT '创建者',
    `create_time` datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint       DEFAULT NULL COMMENT '更新者',
    `update_time` datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`case_id`) USING BTREE,
    KEY `idx_plan_case_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急预案历史案例表';

-- 演练与培训
CREATE TABLE `emg_plan_drill` (
    `drill_id`      bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`        bigint       NOT NULL COMMENT '机构ID',
    `plan_id`       bigint       DEFAULT NULL COMMENT '关联预案ID',
    `drill_name`    varchar(200) NOT NULL COMMENT '演练/培训名称',
    `drill_type`    varchar(20)  NOT NULL DEFAULT 'DRILL' COMMENT '类型 DRILL演练/TRAINING培训',
    `planned_date`  date         DEFAULT NULL COMMENT '计划日期',
    `actual_date`   date         DEFAULT NULL COMMENT '实际日期',
    `organizer`     varchar(100) DEFAULT NULL COMMENT '组织单位',
    `participants`  varchar(300) DEFAULT NULL COMMENT '参加人员',
    `status`        varchar(20)  NOT NULL DEFAULT 'PLANNED' COMMENT '状态 PLANNED/DONE/CANCELED',
    `result`        varchar(1000) DEFAULT NULL COMMENT '演练结果',
    `issues`        varchar(1000) DEFAULT NULL COMMENT '发现问题与改进',
    `create_by`     bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`   datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`     bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`   datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`       int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`drill_id`) USING BTREE,
    KEY `idx_plan_drill_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急预案演练培训表';

-- 菜单：应急预案目录 30 下新增五个页面
INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`)
VALUES (7400, 30, 1, '预案库', 'M', '/plan/library', 'plan/PlanLibraryView', 'plan:doc:list', 'Document', 1, 1),
       (7410, 30, 2, '预案模板', 'M', '/plan/templates', 'plan/PlanTemplateView', 'plan:template:list', 'Files', 1, 1),
       (7420, 30, 3, '预案编制', 'M', '/plan/editor', 'plan/PlanEditorView', 'plan:doc:compose', 'EditPen', 1, 1),
       (7430, 30, 4, '方案生成', 'M', '/plan/generate', 'plan/PlanGenerateView', 'plan:event:list', 'MagicStick', 1, 1),
       (7440, 30, 5, '回溯与比对', 'M', '/plan/trace', 'plan/PlanTraceView', 'plan:trace:view', 'Clock', 1, 1);

INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`) VALUES
(7401, 7400, 1, '新增预案', 'F', 'plan:doc:create', 1, 1),
(7402, 7400, 2, '编辑预案', 'F', 'plan:doc:edit', 1, 1),
(7403, 7400, 3, '删除预案', 'F', 'plan:doc:delete', 1, 1),
(7404, 7400, 4, '提交审核', 'F', 'plan:doc:submit', 1, 1),
(7405, 7400, 5, '审核预案', 'F', 'plan:doc:approve', 1, 1),
(7406, 7400, 6, '发布预案', 'F', 'plan:doc:publish', 1, 1),
(7407, 7400, 7, '废止预案', 'F', 'plan:doc:abolish', 1, 1),
(7408, 7400, 8, '导出预案', 'F', 'plan:doc:export', 1, 1),
(7409, 7400, 9, '维护参考文件', 'F', 'plan:ref:edit', 1, 1),
(7411, 7410, 1, '新增模板', 'F', 'plan:template:create', 1, 1),
(7412, 7410, 2, '编辑模板', 'F', 'plan:template:edit', 1, 1),
(7413, 7410, 3, '删除模板', 'F', 'plan:template:delete', 1, 1),
(7414, 7410, 4, '发布模板', 'F', 'plan:template:publish', 1, 1),
(7415, 7410, 5, '模板反馈', 'F', 'plan:template:feedback', 1, 1),
(7416, 7410, 6, '导出模板记录', 'F', 'plan:template:export', 1, 1),
(7421, 7420, 1, '批量生成预案', 'F', 'plan:doc:batch', 1, 1),
(7431, 7430, 1, '登记事件', 'F', 'plan:event:create', 1, 1),
(7432, 7430, 2, '确认事件级别', 'F', 'plan:event:confirm', 1, 1),
(7433, 7430, 3, '生成处置方案', 'F', 'plan:event:generate', 1, 1),
(7434, 7430, 4, '推送协同调度', 'F', 'plan:event:push', 1, 1),
(7435, 7430, 5, '专家评价', 'F', 'plan:event:review', 1, 1),
(7436, 7430, 6, '事件闭环', 'F', 'plan:event:close', 1, 1),
(7441, 7440, 1, '导出回溯记录', 'F', 'plan:trace:export', 1, 1),
(7442, 7440, 2, '维护案例库', 'F', 'plan:case:edit', 1, 1),
(7443, 7440, 3, '维护演练计划', 'F', 'plan:drill:edit', 1, 1),
(7451, 70, 12, '保存预案配置', 'F', 'plan:setting:edit', 1, 1);

-- 管理员：目录、页面与全部按钮
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id FROM `sys_role` r JOIN `sys_menu` m
WHERE r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN')
  AND (m.menu_id IN (30, 7400, 7410, 7420, 7430, 7440, 7451) OR m.menu_id BETWEEN 7401 AND 7499)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);

-- 值班长：查看预案与模板、审核发布、事件匹配生成推送、回溯与专家评价
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id FROM `sys_role` r JOIN `sys_menu` m
WHERE r.role_code = 'DUTY_LEADER'
  AND m.menu_id IN (30, 7400, 7410, 7430, 7440,
      7405, 7406, 7408, 7415, 7432, 7433, 7434, 7435, 7436, 7441)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);

-- 值班员：查看预案、编制与提交、查看事件与回溯
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id FROM `sys_role` r JOIN `sys_menu` m
WHERE r.role_code = 'DUTY_OPERATOR'
  AND m.menu_id IN (30, 7400, 7420, 7430, 7440,
      7401, 7402, 7404, 7408, 7431, 7441)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);

-- 通知模板（全局兜底）
INSERT INTO `emg_template`
(`org_id`, `template_type`, `template_code`, `template_name`, `title_template`, `content_template`, `headers`, `description`, `enabled`)
VALUES
(0, 'NOTICE', 'PLAN_SUBMIT', '预案待审核', '{orgName} 预案 {planName} 待审核',
 '{owner} 提交的预案 {planNo}（版本 {version}）待审核，请及时处理。', NULL, '预案提交审核后通知审核人', 1),
(0, 'NOTICE', 'PLAN_PUBLISHED', '预案发布', '{orgName} 预案 {planName} 已发布',
 '预案 {planNo} 版本 {version} 已发布，生效日期 {effectiveDate}。', NULL, '预案发布后通知本级人员', 1),
(0, 'NOTICE', 'PLAN_APPROVE_RESULT', '预案审核结果', '{orgName} 预案 {planName} 审核结果',
 '预案 {planNo} 版本 {version} {result}。', NULL, '预案审核完成后通知编制人', 1),
(0, 'NOTICE', 'PLAN_TEMPLATE_PUBLISHED', '预案模板发布', '{orgName} 预案模板 {templateName} 已发布',
 '模板 {templateCode} 版本 {version} 已发布，可用于预案编制。', NULL, '预案模板发布后通知编制人员', 1),
(0, 'NOTICE', 'PLAN_DRILL_REMIND', '演练培训提醒', '{orgName} 演练提醒：{drillName}',
 '计划日期 {plannedDate}，组织单位 {organizer}，请提前准备。', NULL, '演练或培训临近时提醒', 1),
(0, 'NOTICE', 'PLAN_REVIEW_REMIND', '预案复审提醒', '{orgName} 预案复审提醒：{planName}',
 '预案 {planNo} 按 {cycle} 个月复审周期，应于 {dueDate} 前完成复审。', NULL, '预案临近复审日期时提醒', 1);

-- 通知规则（接收人由业务按权限解析，规则控制场景开关与渠道）
INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'PLAN_SUBMIT', '预案待审核', '应急预案', 'INFO', 1, NULL, NULL, 'SITE', 0, NULL, 15, '预案提交后提醒审核人', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'PLAN_SUBMIT' AND `org_id` = 0);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'PLAN_PUBLISHED', '预案发布', '应急预案', 'INFO', 1, NULL, NULL, 'SITE', 0, NULL, 16, '预案发布后通知编制与值班人员', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'PLAN_PUBLISHED' AND `org_id` = 0);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'PLAN_TEMPLATE_PUBLISHED', '预案模板发布', '应急预案', 'INFO', 1, NULL, NULL, 'SITE', 0, NULL, 17, '模板发布后通知编制人员', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'PLAN_TEMPLATE_PUBLISHED' AND `org_id` = 0);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'PLAN_APPROVE_RESULT', '预案审核结果', '应急预案', 'INFO', 1, NULL, NULL, 'SITE', 0, NULL, 20, '预案审核完成后通知编制人', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'PLAN_APPROVE_RESULT' AND `org_id` = 0);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'PLAN_DRILL_REMIND', '演练培训提醒', '应急预案', 'INFO', 1, NULL, NULL, 'SITE', 0, NULL, 18, '演练计划临近时提醒', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'PLAN_DRILL_REMIND' AND `org_id` = 0);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'PLAN_REVIEW_REMIND', '预案复审提醒', '应急预案', 'WARN', 1, NULL, NULL, 'SITE', 0, NULL, 19, '预案临近复审日期时提醒', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'PLAN_REVIEW_REMIND' AND `org_id` = 0);

-- 默认配置：各机构 12 个月复审、提前 30 天提醒、演练提前 7 天提醒
INSERT INTO `emg_plan_setting` (`org_id`, `review_cycle_months`, `review_warn_days`, `drill_warn_days`, `remark`)
SELECT o.org_id, 12, 30, 7, '默认预案配置'
FROM `sys_org` o
WHERE o.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM `emg_plan_setting` s WHERE s.org_id = o.org_id AND s.deleted = 0);
