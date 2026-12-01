-- 将平台机构从内部部门中拆出，并为机构增加物化路径。
ALTER TABLE `sys_dept` RENAME TO `sys_org`;

ALTER TABLE `sys_org`
    CHANGE COLUMN `dept_id` `org_id` bigint NOT NULL AUTO_INCREMENT COMMENT '机构ID',
    CHANGE COLUMN `dept_name` `org_name` varchar(100) NOT NULL COMMENT '机构名称',
    CHANGE COLUMN `dept_level` `org_level` int NOT NULL DEFAULT 1 COMMENT '机构层级',
    ADD COLUMN `org_path` varchar(500) NOT NULL DEFAULT '' COMMENT '机构物化路径，如 /1/2/4' AFTER `parent_id`,
    RENAME INDEX `idx_dept_parent` TO `idx_org_parent`,
    RENAME INDEX `idx_dept_create_time` TO `idx_org_create_time`,
    ADD INDEX `idx_org_path` (`org_path`);

ALTER TABLE `sys_user`
    CHANGE COLUMN `dept_id` `org_id` bigint NOT NULL COMMENT '所属机构ID',
    RENAME INDEX `idx_sys_user_dept` TO `idx_sys_user_org`;

-- V2 已存在五条机构数据，仅回填物化路径，不重复插入种子数据。
UPDATE `sys_org`
SET `org_path` = CASE `org_id`
    WHEN 1 THEN '/1'
    WHEN 2 THEN '/1/2'
    WHEN 3 THEN '/1/3'
    WHEN 4 THEN '/1/2/4'
    WHEN 5 THEN '/1/2/5'
    ELSE `org_path`
END
WHERE `org_id` IN (1, 2, 3, 4, 5);

-- 历史菜单同步切换到机构命名，不修改已执行的 V2。
UPDATE `sys_menu`
SET `route` = '/system/orgs',
    `component` = 'system/OrgManagementView'
WHERE `route` = '/system/depts';

UPDATE `sys_menu`
SET `perms` = REPLACE(`perms`, 'sys:dept:', 'sys:org:')
WHERE `perms` LIKE 'sys:dept:%';
