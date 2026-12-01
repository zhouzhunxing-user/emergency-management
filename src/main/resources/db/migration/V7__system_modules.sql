-- 完善用户、机构、部门、角色、菜单、字典六个系统管理模块。
-- 机构继续保存在 sys_org，本脚本新增机构内部部门 sys_dept。

CREATE TABLE `sys_dept` (
    `dept_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '部门ID',
    `org_id`      bigint       NOT NULL COMMENT '所属机构ID',
    `parent_id`   bigint       NOT NULL DEFAULT 0 COMMENT '上级部门ID，顶级为0',
    `dept_name`   varchar(100) NOT NULL COMMENT '部门名称',
    `leader_id`   bigint                DEFAULT NULL COMMENT '负责人用户ID',
    `sort_order`  int          NOT NULL DEFAULT 0 COMMENT '排序',
    `status`      int          NOT NULL DEFAULT 1 COMMENT '状态：1启用，0停用',
    `create_by`   bigint                DEFAULT NULL COMMENT '创建者',
    `create_time` datetime             DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint                DEFAULT NULL COMMENT '更新者',
    `update_time` datetime             DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`dept_id`) USING BTREE,
    KEY `idx_dept_org` (`org_id`),
    KEY `idx_dept_parent` (`parent_id`),
    KEY `idx_dept_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='平台系统-机构内部部门表';

ALTER TABLE `sys_user`
    ADD COLUMN `dept_id` bigint NULL COMMENT '所属部门ID' AFTER `org_id`,
    ADD INDEX `idx_sys_user_dept` (`dept_id`);

ALTER TABLE `sys_role`
    ADD COLUMN `remark` varchar(500) DEFAULT NULL COMMENT '备注' AFTER `status`;

INSERT INTO `sys_dept`
(`dept_id`, `org_id`, `parent_id`, `dept_name`, `leader_id`, `sort_order`, `status`) VALUES
(1, 4, 0, '值班室', NULL, 1, 1),
(2, 4, 1, '监控班组', 3, 2, 1),
(3, 4, 1, '巡查班组', NULL, 3, 1),
(4, 2, 0, '安全应急部', 2, 1, 1);

UPDATE `sys_user` SET `dept_id` = 4 WHERE `username` = 'admin2';
UPDATE `sys_user` SET `dept_id` = 2 WHERE `username` IN ('leader', 'operator');

INSERT INTO `sys_menu`
(`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`, `is_cache`)
VALUES
(66, 60, 3, '部门管理', 'M', '/system/depts', 'system/DeptManagementView', 'sys:dept:list', 'Grid', 1, 1, 1),
(3500, 66, 1, '新增部门', 'F', NULL, NULL, 'sys:dept:create', NULL, 0, 1, 0),
(3501, 66, 2, '编辑部门', 'F', NULL, NULL, 'sys:dept:edit', NULL, 0, 1, 0),
(3502, 66, 3, '删除部门', 'F', NULL, NULL, 'sys:dept:delete', NULL, 0, 1, 0);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT 1, `menu_id`
FROM `sys_menu`
WHERE `menu_id` IN (66, 3500, 3501, 3502);
