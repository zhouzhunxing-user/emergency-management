-- 平台系统表、RBAC 菜单与演示数据。系统表统一使用 sys_ 前缀。
CREATE TABLE `sys_dept` (
    `dept_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '机构ID',
    `parent_id`   bigint       NOT NULL DEFAULT 0 COMMENT '上级机构ID，顶级为0',
    `dept_name`   varchar(100) NOT NULL COMMENT '机构名称',
    `dept_level`  int          NOT NULL DEFAULT 1 COMMENT '机构层级',
    `sort_order`  int          NOT NULL DEFAULT 0 COMMENT '排序',
    `status`      int          NOT NULL DEFAULT 1 COMMENT '状态：1启用，0停用',
    `create_by`   bigint                DEFAULT NULL COMMENT '创建者',
    `create_time` datetime             DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint                DEFAULT NULL COMMENT '更新者',
    `update_time` datetime             DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`dept_id`) USING BTREE,
    KEY `idx_dept_parent` (`parent_id`),
    KEY `idx_dept_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='平台系统-机构表';

CREATE TABLE `sys_user` (
    `user_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    `username`    varchar(50)  NOT NULL COMMENT '用户名',
    `password`    varchar(100) NOT NULL COMMENT 'BCrypt密码哈希',
    `nick_name`   varchar(50)  NOT NULL COMMENT '昵称',
    `dept_id`     bigint       NOT NULL COMMENT '所属机构ID',
    `phone`       varchar(20)           DEFAULT NULL COMMENT '手机号',
    `status`      int          NOT NULL DEFAULT 1 COMMENT '状态：1启用，0停用',
    `create_by`   bigint                DEFAULT NULL COMMENT '创建者',
    `create_time` datetime             DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint                DEFAULT NULL COMMENT '更新者',
    `update_time` datetime             DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`user_id`) USING BTREE,
    UNIQUE KEY `uk_sys_user_username` (`username`),
    KEY `idx_sys_user_dept` (`dept_id`),
    KEY `idx_sys_user_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='平台系统-用户表';

CREATE TABLE `sys_role` (
    `role_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '角色ID',
    `role_code`   varchar(50)  NOT NULL COMMENT '角色编码',
    `role_name`   varchar(50)  NOT NULL COMMENT '角色名称',
    `data_scope`  int          NOT NULL DEFAULT 2 COMMENT '数据范围：1全部 2本单位 3本单位及下级 4仅本人',
    `status`      int          NOT NULL DEFAULT 1 COMMENT '状态：1启用，0停用',
    `create_by`   bigint                DEFAULT NULL COMMENT '创建者',
    `create_time` datetime             DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint                DEFAULT NULL COMMENT '更新者',
    `update_time` datetime             DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`role_id`) USING BTREE,
    UNIQUE KEY `uk_sys_role_code` (`role_code`),
    KEY `idx_sys_role_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='平台系统-角色表';

CREATE TABLE `sys_menu` (
    `menu_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '菜单ID',
    `parent_id`   bigint       NOT NULL DEFAULT 0 COMMENT '上级菜单ID，顶级为0',
    `sort_order`  int          NOT NULL DEFAULT 0 COMMENT '排序',
    `menu_name`   varchar(50)  NOT NULL COMMENT '菜单名称',
    `menu_type`   varchar(1)   NOT NULL COMMENT '类型：D目录 M页面 F按钮',
    `route`       varchar(200)          DEFAULT NULL COMMENT '路由',
    `component`   varchar(200)          DEFAULT NULL COMMENT '前端组件键',
    `perms`       varchar(100)          DEFAULT NULL COMMENT '权限标识',
    `icon`        varchar(100)          DEFAULT NULL COMMENT '图标',
    `visible`     int          NOT NULL DEFAULT 1 COMMENT '是否可见：1是，0否',
    `status`      int          NOT NULL DEFAULT 1 COMMENT '状态：1启用，0停用',
    `is_cache`    int          NOT NULL DEFAULT 0 COMMENT '页面是否缓存：1是，0否',
    `create_by`   bigint                DEFAULT NULL COMMENT '创建者',
    `create_time` datetime             DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint                DEFAULT NULL COMMENT '更新者',
    `update_time` datetime             DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`menu_id`) USING BTREE,
    UNIQUE KEY `uk_sys_menu_perms` (`perms`),
    KEY `idx_sys_menu_parent` (`parent_id`),
    KEY `idx_sys_menu_type` (`menu_type`),
    KEY `idx_sys_menu_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='平台系统-菜单与按钮表';

CREATE TABLE `sys_user_role` (
    `user_id` bigint NOT NULL COMMENT '用户ID',
    `role_id` bigint NOT NULL COMMENT '角色ID',
    PRIMARY KEY (`user_id`, `role_id`) USING BTREE,
    KEY `idx_sys_user_role_role` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='平台系统-用户角色关联表';

CREATE TABLE `sys_role_menu` (
    `role_id` bigint NOT NULL COMMENT '角色ID',
    `menu_id` bigint NOT NULL COMMENT '菜单ID',
    PRIMARY KEY (`role_id`, `menu_id`) USING BTREE,
    KEY `idx_sys_role_menu_menu` (`menu_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='平台系统-角色菜单关联表';

CREATE TABLE `sys_dict_type` (
    `dict_type_id` bigint       NOT NULL AUTO_INCREMENT COMMENT '字典类型ID',
    `dict_type`    varchar(100) NOT NULL COMMENT '字典类型',
    `dict_name`    varchar(100) NOT NULL COMMENT '字典名称',
    `status`       int          NOT NULL DEFAULT 1 COMMENT '状态：1启用，0停用',
    `create_by`    bigint                DEFAULT NULL COMMENT '创建者',
    `create_time`  datetime             DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`    bigint                DEFAULT NULL COMMENT '更新者',
    `update_time`  datetime             DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`dict_type_id`) USING BTREE,
    UNIQUE KEY `uk_sys_dict_type` (`dict_type`),
    KEY `idx_sys_dict_type_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='平台系统-字典类型表';

CREATE TABLE `sys_dict_data` (
    `dict_data_id` bigint       NOT NULL AUTO_INCREMENT COMMENT '字典数据ID',
    `dict_type`    varchar(100) NOT NULL COMMENT '字典类型',
    `dict_label`   varchar(100) NOT NULL COMMENT '字典标签',
    `dict_value`   varchar(100) NOT NULL COMMENT '字典值',
    `sort_order`   int          NOT NULL DEFAULT 0 COMMENT '排序',
    `status`       int          NOT NULL DEFAULT 1 COMMENT '状态：1启用，0停用',
    `create_by`    bigint                DEFAULT NULL COMMENT '创建者',
    `create_time`  datetime             DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`    bigint                DEFAULT NULL COMMENT '更新者',
    `update_time`  datetime             DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`dict_data_id`) USING BTREE,
    UNIQUE KEY `uk_sys_dict_data_type_value` (`dict_type`, `dict_value`),
    KEY `idx_sys_dict_data_type` (`dict_type`),
    KEY `idx_sys_dict_data_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='平台系统-字典数据表';

INSERT INTO `sys_dept` (`dept_id`, `parent_id`, `dept_name`, `dept_level`, `sort_order`, `status`) VALUES
(1, 0, '河北省交通运输厅', 1, 1, 1),
(2, 1, '河北交投集团', 2, 1, 1),
(3, 1, '河北高速集团', 2, 2, 1),
(4, 2, '京石公司', 3, 1, 1),
(5, 2, '石安公司', 3, 2, 1);

INSERT INTO `sys_role` (`role_id`, `role_code`, `role_name`, `data_scope`, `status`) VALUES
(1, 'SYS_ADMIN', '系统管理员', 1, 1),
(2, 'BUSINESS_ADMIN', '业务管理员', 3, 1),
(3, 'DUTY_LEADER', '值班长', 2, 1),
(4, 'DUTY_OPERATOR', '值班员', 4, 1);

INSERT INTO `sys_user` (`user_id`, `username`, `password`, `nick_name`, `dept_id`, `phone`, `status`) VALUES
(1, 'admin', '$2b$10$ySi3C4saJddD7KMLhMcKZe9CyrzWblPcHzosiNeG3aw13sipbAWKW', '系统管理员', 1, '13800000001', 1),
(2, 'admin2', '$2b$10$kC.ScPdScn1qTvvt36nsxu5mGYFZ/eWi0TcYfa78dlj2AzXPzgpsi', '业务管理员', 2, '13800000002', 1),
(3, 'leader', '$2b$10$i58Pq5TQeuBFp3Irhgl2PeR3MTP6k06Dg4fPYCQrMhPE1EwQgn6PO', '值班长', 4, '13800000003', 1),
(4, 'operator', '$2b$10$xiM/5n48ST/.Q.8toZC9e.3mxzV7mGlcvGDahbyX2ZATG.5Eii9A6', '值班员', 4, '13800000004', 1);

INSERT INTO `sys_user_role` (`user_id`, `role_id`) VALUES
(1, 1), (2, 2), (3, 3), (4, 4);

INSERT INTO `sys_menu`
(`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`, `is_cache`) VALUES
(1, 0, 1, '工作台', 'M', '/dashboard', 'dashboard/DashboardView', 'emg:dashboard:view', 'HomeFilled', 1, 1, 1),
(10, 0, 2, '应急值守', 'D', '/duty', NULL, NULL, 'Bell', 1, 1, 0),
(11, 10, 1, '排班管理', 'M', '/duty/schedules', 'placeholder/ModulePlaceholder', 'emg:duty:schedule:list', NULL, 1, 1, 1),
(12, 10, 2, '交接班', 'M', '/duty/handovers', 'placeholder/ModulePlaceholder', 'emg:duty:handover:list', NULL, 1, 1, 1),
(13, 10, 3, '信息记录', 'M', '/duty/records', 'duty/DutyRecordList', 'emg:duty:record:list', NULL, 1, 1, 1),
(14, 10, 4, '通信受理', 'M', '/duty/communications', 'placeholder/ModulePlaceholder', 'emg:duty:comm:list', NULL, 1, 1, 1),
(15, 10, 5, '日常巡查', 'M', '/duty/patrols', 'placeholder/ModulePlaceholder', 'emg:duty:patrol:list', NULL, 1, 1, 1),
(16, 10, 6, '日志管理', 'M', '/duty/logs', 'placeholder/ModulePlaceholder', 'emg:duty:log:list', NULL, 1, 1, 1),
(20, 0, 3, '应急资源', 'D', '/resource', NULL, NULL, 'Box', 1, 1, 0),
(21, 20, 1, '资源态势', 'M', '/resource/overview', 'placeholder/ModulePlaceholder', 'emg:resource:overview:list', NULL, 1, 1, 1),
(22, 20, 2, '资源台账', 'M', '/resource/ledger', 'placeholder/ModulePlaceholder', 'emg:resource:ledger:list', NULL, 1, 1, 1),
(23, 20, 3, '物资与库存', 'M', '/resource/materials', 'placeholder/ModulePlaceholder', 'emg:resource:material:list', NULL, 1, 1, 1),
(24, 20, 4, '知识共享', 'M', '/resource/knowledge', 'placeholder/ModulePlaceholder', 'emg:resource:knowledge:list', NULL, 1, 1, 1),
(25, 20, 5, '资源共享', 'M', '/resource/share', 'placeholder/ModulePlaceholder', 'emg:resource:share:list', NULL, 1, 1, 1),
(30, 0, 4, '应急预案', 'D', '/plan', NULL, NULL, 'Document', 1, 1, 0),
(31, 30, 1, '预案库', 'M', '/plan/library', 'placeholder/ModulePlaceholder', 'emg:plan:library:list', NULL, 1, 1, 1),
(32, 30, 2, '预案模板', 'M', '/plan/templates', 'placeholder/ModulePlaceholder', 'emg:plan:template:list', NULL, 1, 1, 1),
(33, 30, 3, '预案匹配与生成', 'M', '/plan/generate', 'placeholder/ModulePlaceholder', 'emg:plan:generate:list', NULL, 1, 1, 1),
(34, 30, 4, '回溯与比对', 'M', '/plan/trace', 'placeholder/ModulePlaceholder', 'emg:plan:trace:list', NULL, 1, 1, 1),
(40, 0, 5, '应急评估', 'D', '/evaluation', NULL, NULL, 'DataAnalysis', 1, 1, 0),
(41, 40, 1, '评估总览', 'M', '/evaluation/overview', 'placeholder/ModulePlaceholder', 'emg:evaluation:overview:list', NULL, 1, 1, 1),
(42, 40, 2, '体系评估', 'M', '/evaluation/system', 'placeholder/ModulePlaceholder', 'emg:evaluation:system:list', NULL, 1, 1, 1),
(43, 40, 3, '能力评估', 'M', '/evaluation/capability', 'placeholder/ModulePlaceholder', 'emg:evaluation:capability:list', NULL, 1, 1, 1),
(44, 40, 4, '预案评估', 'M', '/evaluation/plan', 'placeholder/ModulePlaceholder', 'emg:evaluation:plan:list', NULL, 1, 1, 1),
(45, 40, 5, '处置效果', 'M', '/evaluation/effect', 'placeholder/ModulePlaceholder', 'emg:evaluation:effect:list', NULL, 1, 1, 1),
(46, 40, 6, '灾害损失', 'M', '/evaluation/loss', 'placeholder/ModulePlaceholder', 'emg:evaluation:loss:list', NULL, 1, 1, 1),
(50, 0, 6, '数据可视化', 'D', '/visualization', NULL, NULL, 'TrendCharts', 1, 1, 0),
(51, 50, 1, '综合态势', 'M', '/visualization/dashboard', 'placeholder/ModulePlaceholder', 'emg:visual:dashboard:list', NULL, 1, 1, 1),
(52, 50, 2, '查询统计', 'M', '/visualization/query', 'placeholder/ModulePlaceholder', 'emg:visual:query:list', NULL, 1, 1, 1),
(53, 50, 3, '数据分析', 'M', '/visualization/analysis', 'placeholder/ModulePlaceholder', 'emg:visual:analysis:list', NULL, 1, 1, 1),
(54, 50, 4, '一张图', 'M', '/visualization/map', 'placeholder/ModulePlaceholder', 'emg:visual:map:list', NULL, 1, 1, 1),
(55, 50, 5, '报表与报告', 'M', '/visualization/reports', 'placeholder/ModulePlaceholder', 'emg:visual:report:list', NULL, 1, 1, 1),
(60, 0, 7, '系统管理', 'D', '/system', NULL, 'sys:system:view', 'Setting', 1, 1, 0),
(61, 60, 1, '用户管理', 'M', '/system/users', 'placeholder/ModulePlaceholder', 'sys:user:list', NULL, 1, 1, 1),
(62, 60, 2, '机构管理', 'M', '/system/depts', 'placeholder/ModulePlaceholder', 'sys:dept:list', NULL, 1, 1, 1),
(63, 60, 3, '角色管理', 'M', '/system/roles', 'placeholder/ModulePlaceholder', 'sys:role:list', NULL, 1, 1, 1),
(64, 60, 4, '菜单管理', 'M', '/system/menus', 'placeholder/ModulePlaceholder', 'sys:menu:list', NULL, 1, 1, 1),
(65, 60, 5, '字典管理', 'M', '/system/dicts', 'placeholder/ModulePlaceholder', 'sys:dict:list', NULL, 1, 1, 1),
(1000, 11, 1, '排班管理', 'F', NULL, NULL, 'emg:duty:schedule:manage', NULL, 0, 1, 0),
(1001, 11, 2, '编辑排班', 'F', NULL, NULL, 'emg:duty:schedule:edit', NULL, 0, 1, 0),
(1002, 11, 3, '发布排班', 'F', NULL, NULL, 'emg:duty:schedule:publish', NULL, 0, 1, 0),
(1003, 11, 4, '导出排班', 'F', NULL, NULL, 'emg:duty:schedule:export', NULL, 0, 1, 0),
(1100, 12, 1, '发起交接', 'F', NULL, NULL, 'emg:duty:handover:create', NULL, 0, 1, 0),
(1101, 12, 2, '交接签字', 'F', NULL, NULL, 'emg:duty:handover:sign', NULL, 0, 1, 0),
(1102, 12, 3, '交接指派', 'F', NULL, NULL, 'emg:duty:handover:assign', NULL, 0, 1, 0),
(1103, 12, 4, '导出交接', 'F', NULL, NULL, 'emg:duty:handover:export', NULL, 0, 1, 0),
(1200, 13, 1, '登记记录', 'F', NULL, NULL, 'emg:duty:record:create', NULL, 0, 1, 0),
(1201, 13, 2, '编辑记录', 'F', NULL, NULL, 'emg:duty:record:edit', NULL, 0, 1, 0),
(1202, 13, 3, '删除记录', 'F', NULL, NULL, 'emg:duty:record:delete', NULL, 0, 1, 0),
(1203, 13, 4, '处理记录', 'F', NULL, NULL, 'emg:duty:record:process', NULL, 0, 1, 0),
(1204, 13, 5, '转派记录', 'F', NULL, NULL, 'emg:duty:record:assign', NULL, 0, 1, 0),
(1205, 13, 6, '导出记录', 'F', NULL, NULL, 'emg:duty:record:export', NULL, 0, 1, 0),
(1300, 14, 1, '通信登记', 'F', NULL, NULL, 'emg:duty:comm:register', NULL, 0, 1, 0),
(1301, 14, 2, '通信监控', 'F', NULL, NULL, 'emg:duty:comm:monitor', NULL, 0, 1, 0),
(1400, 15, 1, '新建巡查', 'F', NULL, NULL, 'emg:duty:patrol:create', NULL, 0, 1, 0),
(1401, 15, 2, '分派巡查', 'F', NULL, NULL, 'emg:duty:patrol:assign', NULL, 0, 1, 0),
(1402, 15, 3, '巡查上报', 'F', NULL, NULL, 'emg:duty:patrol:report', NULL, 0, 1, 0),
(1403, 15, 4, '巡查验收', 'F', NULL, NULL, 'emg:duty:patrol:accept', NULL, 0, 1, 0),
(1500, 16, 1, '导出日志', 'F', NULL, NULL, 'emg:duty:log:export', NULL, 0, 1, 0),
(1501, 16, 2, '归档日志', 'F', NULL, NULL, 'emg:duty:log:archive', NULL, 0, 1, 0),
(2000, 22, 1, '资源管理', 'F', NULL, NULL, 'emg:resource:manage', NULL, 0, 1, 0),
(2001, 22, 2, '资源审核', 'F', NULL, NULL, 'emg:resource:audit', NULL, 0, 1, 0),
(2002, 23, 1, '资源调拨', 'F', NULL, NULL, 'emg:resource:transfer', NULL, 0, 1, 0),
(2003, 25, 1, '资源共享', 'F', NULL, NULL, 'emg:resource:share', NULL, 0, 1, 0),
(2100, 31, 1, '预案管理', 'F', NULL, NULL, 'emg:plan:manage', NULL, 0, 1, 0),
(2101, 31, 2, '预案审核', 'F', NULL, NULL, 'emg:plan:audit', NULL, 0, 1, 0),
(2102, 31, 3, '预案发布', 'F', NULL, NULL, 'emg:plan:publish', NULL, 0, 1, 0),
(2103, 33, 1, '生成预案', 'F', NULL, NULL, 'emg:plan:generate', NULL, 0, 1, 0),
(2104, 33, 2, '推送预案', 'F', NULL, NULL, 'emg:plan:push', NULL, 0, 1, 0),
(2105, 34, 1, '修订预案', 'F', NULL, NULL, 'emg:plan:revise', NULL, 0, 1, 0),
(2200, 42, 1, '编辑评估', 'F', NULL, NULL, 'emg:evaluation:edit', NULL, 0, 1, 0),
(2201, 44, 1, '确认评估', 'F', NULL, NULL, 'emg:evaluation:confirm', NULL, 0, 1, 0),
(2202, 41, 1, '生成评估报告', 'F', NULL, NULL, 'emg:evaluation:report', NULL, 0, 1, 0),
(2300, 55, 1, '导出报表', 'F', NULL, NULL, 'emg:visual:export', NULL, 0, 1, 0),
(2301, 55, 2, '编辑报告', 'F', NULL, NULL, 'emg:visual:report:edit', NULL, 0, 1, 0),
(2302, 55, 3, '确认报告', 'F', NULL, NULL, 'emg:visual:report:confirm', NULL, 0, 1, 0),
(2303, 55, 4, '归档报告', 'F', NULL, NULL, 'emg:visual:report:archive', NULL, 0, 1, 0),
(3000, 61, 1, '新增用户', 'F', NULL, NULL, 'sys:user:create', NULL, 0, 1, 0),
(3001, 61, 2, '编辑用户', 'F', NULL, NULL, 'sys:user:edit', NULL, 0, 1, 0),
(3002, 61, 3, '删除用户', 'F', NULL, NULL, 'sys:user:delete', NULL, 0, 1, 0),
(3003, 61, 4, '分配角色', 'F', NULL, NULL, 'sys:user:assign-role', NULL, 0, 1, 0),
(3100, 62, 1, '新增机构', 'F', NULL, NULL, 'sys:dept:create', NULL, 0, 1, 0),
(3101, 62, 2, '编辑机构', 'F', NULL, NULL, 'sys:dept:edit', NULL, 0, 1, 0),
(3102, 62, 3, '删除机构', 'F', NULL, NULL, 'sys:dept:delete', NULL, 0, 1, 0),
(3200, 63, 1, '新增角色', 'F', NULL, NULL, 'sys:role:create', NULL, 0, 1, 0),
(3201, 63, 2, '编辑角色', 'F', NULL, NULL, 'sys:role:edit', NULL, 0, 1, 0),
(3202, 63, 3, '删除角色', 'F', NULL, NULL, 'sys:role:delete', NULL, 0, 1, 0),
(3203, 63, 4, '分配菜单', 'F', NULL, NULL, 'sys:role:assign-menu', NULL, 0, 1, 0),
(3300, 64, 1, '新增菜单', 'F', NULL, NULL, 'sys:menu:create', NULL, 0, 1, 0),
(3301, 64, 2, '编辑菜单', 'F', NULL, NULL, 'sys:menu:edit', NULL, 0, 1, 0),
(3302, 64, 3, '删除菜单', 'F', NULL, NULL, 'sys:menu:delete', NULL, 0, 1, 0),
(3400, 65, 1, '新增字典', 'F', NULL, NULL, 'sys:dict:create', NULL, 0, 1, 0),
(3401, 65, 2, '编辑字典', 'F', NULL, NULL, 'sys:dict:edit', NULL, 0, 1, 0),
(3402, 65, 3, '删除字典', 'F', NULL, NULL, 'sys:dict:delete', NULL, 0, 1, 0);

-- SYS_ADMIN 拥有全部菜单与按钮。
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT 1, `menu_id` FROM `sys_menu`;

-- 业务管理员拥有全部业务页面，以及排班、资源、预案、评估、报表等办理按钮；
-- 信息记录只读，交接班只保留查看与导出。
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT 2, `menu_id`
FROM `sys_menu`
WHERE `menu_id` < 60
   OR (`menu_type` = 'F' AND `menu_id` < 3000
       AND `perms` NOT IN ('emg:duty:record:create', 'emg:duty:record:edit',
                           'emg:duty:record:delete', 'emg:duty:record:process',
                           'emg:duty:record:assign')
       AND `perms` NOT IN ('emg:duty:handover:create', 'emg:duty:handover:sign',
                           'emg:duty:handover:assign'));

-- 值班长：工作台、排班只读、交接班全部、信息记录查看/指派/导出、
-- 通信登记与监控、巡查全部、预案生成/推送、日志。
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT 3, `menu_id`
FROM `sys_menu`
WHERE (`menu_type` IN ('D', 'M')
       AND `menu_id` IN (1, 10, 11, 12, 13, 14, 15, 16, 30, 31, 32, 33, 34))
   OR (`menu_type` = 'F'
       AND (`menu_id` BETWEEN 1100 AND 1103
            OR `menu_id` IN (1204, 1205, 1300, 1301)
            OR `menu_id` BETWEEN 1400 AND 1403
            OR `menu_id` IN (1500, 1501, 2103, 2104)));

-- 值班员：工作台、本人信息记录、通信受理、巡查执行与上报。
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT 4, `menu_id`
FROM `sys_menu`
WHERE (`menu_type` IN ('D', 'M') AND `menu_id` IN (1, 10, 13, 14, 15))
   OR (`menu_type` = 'F'
       AND `menu_id` IN (1200, 1201, 1202, 1203, 1205, 1300, 1400, 1402));

INSERT INTO `sys_dict_type` (`dict_type_id`, `dict_type`, `dict_name`, `status`) VALUES
(1, 'emg_record_status', '信息记录状态', 1),
(2, 'emg_record_source', '信息记录来源', 1);

INSERT INTO `sys_dict_data`
(`dict_data_id`, `dict_type`, `dict_label`, `dict_value`, `sort_order`, `status`) VALUES
(1, 'emg_record_status', '待处理', 'PENDING', 1, 1),
(2, 'emg_record_status', '处理中', 'PROCESSING', 2, 1),
(3, 'emg_record_status', '已办结', 'COMPLETED', 3, 1),
(4, 'emg_record_status', '已归档', 'ARCHIVED', 4, 1),
(5, 'emg_record_source', '系统', 'SYSTEM', 1, 1),
(6, 'emg_record_source', '语音', 'VOICE', 2, 1),
(7, 'emg_record_source', '客服', 'CUSTOMER', 3, 1),
(8, 'emg_record_source', '巡查', 'PATROL', 4, 1),
(9, 'emg_record_source', '手工', 'MANUAL', 5, 1);
