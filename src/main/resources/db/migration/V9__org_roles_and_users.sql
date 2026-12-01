-- 按省厅、集团、分公司三级机构重建演示用户与机构内角色。
-- 角色编码在机构内唯一，数据范围仍由 data_scope 控制；旧演示账号采用逻辑停用保留。

ALTER TABLE `sys_role`
    ADD COLUMN `org_id` bigint NULL COMMENT '所属机构ID' AFTER `role_id`;

UPDATE `sys_role`
SET `org_id` = CASE `role_id`
    WHEN 1 THEN 1
    WHEN 2 THEN 2
    WHEN 3 THEN 4
    WHEN 4 THEN 4
    ELSE 1
END;

ALTER TABLE `sys_role`
    MODIFY COLUMN `org_id` bigint NOT NULL COMMENT '所属机构ID',
    DROP INDEX `uk_sys_role_code`,
    ADD UNIQUE KEY `uk_sys_role_org_code` (`org_id`, `role_code`),
    ADD KEY `idx_sys_role_org` (`org_id`);

UPDATE `sys_role` SET `role_name` = '交投业务管理员' WHERE `role_id` = 2;
UPDATE `sys_role` SET `role_name` = '京石值班长' WHERE `role_id` = 3;
UPDATE `sys_role` SET `role_name` = '京石值班员' WHERE `role_id` = 4;

INSERT INTO `sys_role` (`role_id`, `org_id`, `role_code`, `role_name`, `data_scope`, `status`, `remark`) VALUES
(101, 1, 'BUSINESS_ADMIN', '省厅业务管理员', 3, 1, '省厅本级及全省业务数据'),
(102, 1, 'DUTY_LEADER', '省厅值班长', 2, 1, '省厅本级值守监督'),
(103, 1, 'DUTY_OPERATOR', '省厅值班员', 4, 1, '省厅本级本人事项'),
(104, 2, 'DUTY_LEADER', '交投值班长', 2, 1, '交投集团本级值守监督'),
(105, 2, 'DUTY_OPERATOR', '交投值班员', 4, 1, '交投集团本级本人事项'),
(106, 3, 'BUSINESS_ADMIN', '高速业务管理员', 3, 1, '高速集团本级及下级业务数据'),
(107, 3, 'DUTY_LEADER', '高速值班长', 2, 1, '高速集团本级值守监督'),
(108, 3, 'DUTY_OPERATOR', '高速值班员', 4, 1, '高速集团本级本人事项'),
(109, 4, 'BUSINESS_ADMIN', '京石业务管理员', 3, 1, '京石公司本级业务数据'),
(110, 5, 'BUSINESS_ADMIN', '石安业务管理员', 3, 1, '石安公司本级业务数据'),
(111, 5, 'DUTY_LEADER', '石安值班长', 2, 1, '石安公司本级值守监督'),
(112, 5, 'DUTY_OPERATOR', '石安值班员', 4, 1, '石安公司本级本人事项');

-- 新机构角色沿用对应模板角色的菜单和按钮授权。
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT `new_role`.`role_id`, `template_menu`.`menu_id`
FROM `sys_role` `new_role`
INNER JOIN `sys_role` `template_role`
    ON `template_role`.`role_id` = CASE `new_role`.`role_code`
        WHEN 'BUSINESS_ADMIN' THEN 2
        WHEN 'DUTY_LEADER' THEN 3
        WHEN 'DUTY_OPERATOR' THEN 4
    END
INNER JOIN `sys_role_menu` `template_menu`
    ON `template_menu`.`role_id` = `template_role`.`role_id`
WHERE `new_role`.`role_id` >= 101;

DELETE FROM `sys_user_role` WHERE `user_id` IN (2, 3, 4);
UPDATE `sys_user` SET `status` = 0, `deleted` = 1 WHERE `user_id` IN (2, 3, 4);

INSERT INTO `sys_user`
(`user_id`, `username`, `password`, `nick_name`, `org_id`, `dept_id`, `phone`, `status`) VALUES
(101, 'prov_admin',    '$2b$10$H8ep9GFGBXOxZEvvfyys8eSYPNyoW6SPeEdfi26ZKrtwJ5iiUgYDm', '省厅管理员', 1, NULL, '13900000101', 1),
(102, 'prov_leader',   '$2b$10$H8ep9GFGBXOxZEvvfyys8eSYPNyoW6SPeEdfi26ZKrtwJ5iiUgYDm', '省厅值班长', 1, NULL, '13900000102', 1),
(103, 'prov_operator', '$2b$10$H8ep9GFGBXOxZEvvfyys8eSYPNyoW6SPeEdfi26ZKrtwJ5iiUgYDm', '省厅值班员', 1, NULL, '13900000103', 1),
(104, 'jt_admin',      '$2b$10$H8ep9GFGBXOxZEvvfyys8eSYPNyoW6SPeEdfi26ZKrtwJ5iiUgYDm', '交投管理员', 2, 4,    '13900000104', 1),
(105, 'jt_leader',     '$2b$10$H8ep9GFGBXOxZEvvfyys8eSYPNyoW6SPeEdfi26ZKrtwJ5iiUgYDm', '交投值班长', 2, 4,    '13900000105', 1),
(106, 'jt_operator',   '$2b$10$H8ep9GFGBXOxZEvvfyys8eSYPNyoW6SPeEdfi26ZKrtwJ5iiUgYDm', '交投值班员', 2, 4,    '13900000106', 1),
(107, 'gs_admin',      '$2b$10$H8ep9GFGBXOxZEvvfyys8eSYPNyoW6SPeEdfi26ZKrtwJ5iiUgYDm', '高速管理员', 3, NULL, '13900000107', 1),
(108, 'gs_leader',     '$2b$10$H8ep9GFGBXOxZEvvfyys8eSYPNyoW6SPeEdfi26ZKrtwJ5iiUgYDm', '高速值班长', 3, NULL, '13900000108', 1),
(109, 'gs_operator',   '$2b$10$H8ep9GFGBXOxZEvvfyys8eSYPNyoW6SPeEdfi26ZKrtwJ5iiUgYDm', '高速值班员', 3, NULL, '13900000109', 1),
(110, 'js_admin',      '$2b$10$H8ep9GFGBXOxZEvvfyys8eSYPNyoW6SPeEdfi26ZKrtwJ5iiUgYDm', '京石管理员', 4, 1,    '13900000110', 1),
(111, 'js_leader',     '$2b$10$H8ep9GFGBXOxZEvvfyys8eSYPNyoW6SPeEdfi26ZKrtwJ5iiUgYDm', '京石值班长', 4, 2,    '13900000111', 1),
(112, 'js_operator',   '$2b$10$H8ep9GFGBXOxZEvvfyys8eSYPNyoW6SPeEdfi26ZKrtwJ5iiUgYDm', '京石值班员', 4, 2,    '13900000112', 1),
(113, 'sa_admin',      '$2b$10$H8ep9GFGBXOxZEvvfyys8eSYPNyoW6SPeEdfi26ZKrtwJ5iiUgYDm', '石安管理员', 5, NULL, '13900000113', 1),
(114, 'sa_leader',     '$2b$10$H8ep9GFGBXOxZEvvfyys8eSYPNyoW6SPeEdfi26ZKrtwJ5iiUgYDm', '石安值班长', 5, NULL, '13900000114', 1),
(115, 'sa_operator',   '$2b$10$H8ep9GFGBXOxZEvvfyys8eSYPNyoW6SPeEdfi26ZKrtwJ5iiUgYDm', '石安值班员', 5, NULL, '13900000115', 1);

INSERT INTO `sys_user_role` (`user_id`, `role_id`) VALUES
(101, 101),
(102, 102),
(103, 103),
(104, 2),
(105, 104),
(106, 105),
(107, 106),
(108, 107),
(109, 108),
(110, 109),
(111, 3),
(112, 4),
(113, 110),
(114, 111),
(115, 112);

UPDATE `sys_dept` SET `leader_id` = 104 WHERE `dept_id` = 4;
UPDATE `sys_dept` SET `leader_id` = 111 WHERE `dept_id` = 2;
