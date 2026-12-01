-- 重建基础演示数据：1 个省厅 + 2 个集团 + 2 个分公司，机构各自维护三角色和人员。
-- 保留现有机构 ID、考勤外部工号和业务表有效人员引用，清理历史接口测试垃圾数据。

DELETE FROM `emg_duty_record_log` WHERE `record_id` IN (1, 2, 3, 4);
DELETE FROM `emg_duty_record_attachment` WHERE `record_id` IN (1, 2, 3, 4);
DELETE FROM `emg_duty_record` WHERE `record_id` IN (1, 2, 3, 4);

DELETE FROM `sys_user_role`;
DELETE FROM `sys_role_menu`;
DELETE FROM `sys_user`;
DELETE FROM `sys_role`;
DELETE FROM `sys_dept`;
DELETE FROM `sys_org` WHERE `org_id` = 6;

UPDATE `sys_org`
SET `parent_id` = 0, `org_path` = '/1', `org_level` = 1, `sort_order` = 1,
    `org_name` = '河北省交通运输厅', `status` = 1, `deleted` = 0
WHERE `org_id` = 1;
UPDATE `sys_org`
SET `parent_id` = 1, `org_path` = '/1/2', `org_level` = 2, `sort_order` = 1,
    `org_name` = '河北交投集团', `status` = 1, `deleted` = 0
WHERE `org_id` = 2;
UPDATE `sys_org`
SET `parent_id` = 1, `org_path` = '/1/3', `org_level` = 2, `sort_order` = 2,
    `org_name` = '河北高速集团', `status` = 1, `deleted` = 0
WHERE `org_id` = 3;
UPDATE `sys_org`
SET `parent_id` = 2, `org_path` = '/1/2/4', `org_level` = 3, `sort_order` = 1,
    `org_name` = '京石公司', `status` = 1, `deleted` = 0
WHERE `org_id` = 4;
UPDATE `sys_org`
SET `parent_id` = 3, `org_path` = '/1/3/5', `org_level` = 3, `sort_order` = 2,
    `org_name` = '石安公司', `status` = 1, `deleted` = 0
WHERE `org_id` = 5;

INSERT INTO `sys_dept`
(`dept_id`, `org_id`, `parent_id`, `dept_name`, `leader_id`, `sort_order`, `status`, `deleted`) VALUES
(1, 1, 0, '省厅综合值班室', 102, 1, 1, 0),
(2, 2, 0, '交投综合值班室', 105, 1, 1, 0),
(3, 3, 0, '高速综合值班室', 108, 1, 1, 0),
(4, 4, 0, '京石综合值班室', 111, 1, 1, 0),
(5, 5, 0, '石安综合值班室', 114, 1, 1, 0);

INSERT INTO `sys_role`
(`role_id`, `org_id`, `role_code`, `role_name`, `data_scope`, `status`, `remark`, `deleted`) VALUES
(1, 1, 'SYS_ADMIN', '系统管理员', 1, 1, '全平台系统管理', 0),
(2001, 1, 'BUSINESS_ADMIN', '省厅管理员', 2, 1, '省厅本级全部权限', 0),
(2002, 1, 'DUTY_LEADER', '省厅值班长', 2, 1, '省厅本级值守监督', 0),
(2003, 1, 'DUTY_OPERATOR', '省厅值班员', 4, 1, '省厅本级本人事项', 0),
(2004, 2, 'BUSINESS_ADMIN', '交投管理员', 2, 1, '交投本级全部权限', 0),
(2005, 2, 'DUTY_LEADER', '交投值班长', 2, 1, '交投本级值守监督', 0),
(2006, 2, 'DUTY_OPERATOR', '交投值班员', 4, 1, '交投本级本人事项', 0),
(2007, 3, 'BUSINESS_ADMIN', '高速管理员', 2, 1, '高速本级全部权限', 0),
(2008, 3, 'DUTY_LEADER', '高速值班长', 2, 1, '高速本级值守监督', 0),
(2009, 3, 'DUTY_OPERATOR', '高速值班员', 4, 1, '高速本级本人事项', 0),
(2010, 4, 'BUSINESS_ADMIN', '京石管理员', 2, 1, '京石本级全部权限', 0),
(2011, 4, 'DUTY_LEADER', '京石值班长', 2, 1, '京石本级值守监督', 0),
(2012, 4, 'DUTY_OPERATOR', '京石值班员', 4, 1, '京石本级本人事项', 0),
(2013, 5, 'BUSINESS_ADMIN', '石安管理员', 2, 1, '石安本级全部权限', 0),
(2014, 5, 'DUTY_LEADER', '石安值班长', 2, 1, '石安本级值守监督', 0),
(2015, 5, 'DUTY_OPERATOR', '石安值班员', 4, 1, '石安本级本人事项', 0);

INSERT INTO `sys_user`
(`user_id`, `username`, `external_employee_no`, `password`, `nick_name`, `org_id`, `dept_id`, `phone`, `status`, `deleted`) VALUES
(1, 'admin', 'EMP0001', '$2b$10$ySi3C4saJddD7KMLhMcKZe9CyrzWblPcHzosiNeG3aw13sipbAWKW', '系统管理员', 1, 1, '13800000001', 1, 0),
(101, 'prov_admin', 'EMP0101', '$2b$10$gbu7q49XeKB3DGvlUBkvDutotVLS02bFBRv1uFr0C9gG1JHMX0VOG', '省厅管理员', 1, 1, '13900000101', 1, 0),
(102, 'prov_leader', 'EMP0102', '$2b$10$cjxferL7Vg6eH58cXTNHyOlxdRLlckkbSwPjeZar3A5tYgCCi1Myi', '省厅值班长', 1, 1, '13900000102', 1, 0),
(103, 'prov_operator', 'EMP0103', '$2b$10$OwFJIcWZ5GHEgR1zDUDq8e9uShqGYD4XXPIfKC7fpPpwYCGV4Z7sO', '省厅值班员', 1, 1, '13900000103', 1, 0),
(104, 'jt_admin', 'EMP0104', '$2b$10$gbu7q49XeKB3DGvlUBkvDutotVLS02bFBRv1uFr0C9gG1JHMX0VOG', '交投管理员', 2, 2, '13900000104', 1, 0),
(105, 'jt_leader', 'EMP0105', '$2b$10$cjxferL7Vg6eH58cXTNHyOlxdRLlckkbSwPjeZar3A5tYgCCi1Myi', '交投值班长', 2, 2, '13900000105', 1, 0),
(106, 'jt_operator', 'EMP0106', '$2b$10$OwFJIcWZ5GHEgR1zDUDq8e9uShqGYD4XXPIfKC7fpPpwYCGV4Z7sO', '交投值班员', 2, 2, '13900000106', 1, 0),
(107, 'gs_admin', 'EMP0107', '$2b$10$gbu7q49XeKB3DGvlUBkvDutotVLS02bFBRv1uFr0C9gG1JHMX0VOG', '高速管理员', 3, 3, '13900000107', 1, 0),
(108, 'gs_leader', 'EMP0108', '$2b$10$cjxferL7Vg6eH58cXTNHyOlxdRLlckkbSwPjeZar3A5tYgCCi1Myi', '高速值班长', 3, 3, '13900000108', 1, 0),
(109, 'gs_operator', 'EMP0109', '$2b$10$OwFJIcWZ5GHEgR1zDUDq8e9uShqGYD4XXPIfKC7fpPpwYCGV4Z7sO', '高速值班员', 3, 3, '13900000109', 1, 0),
(110, 'js_admin', 'EMP0110', '$2b$10$gbu7q49XeKB3DGvlUBkvDutotVLS02bFBRv1uFr0C9gG1JHMX0VOG', '京石管理员', 4, 4, '13900000110', 1, 0),
(111, 'js_leader', 'EMP0111', '$2b$10$cjxferL7Vg6eH58cXTNHyOlxdRLlckkbSwPjeZar3A5tYgCCi1Myi', '京石值班长', 4, 4, '13900000111', 1, 0),
(112, 'js_operator', 'EMP0112', '$2b$10$OwFJIcWZ5GHEgR1zDUDq8e9uShqGYD4XXPIfKC7fpPpwYCGV4Z7sO', '京石值班员', 4, 4, '13900000112', 1, 0),
(113, 'sa_admin', 'EMP0113', '$2b$10$gbu7q49XeKB3DGvlUBkvDutotVLS02bFBRv1uFr0C9gG1JHMX0VOG', '石安管理员', 5, 5, '13900000113', 1, 0),
(114, 'sa_leader', 'EMP0114', '$2b$10$cjxferL7Vg6eH58cXTNHyOlxdRLlckkbSwPjeZar3A5tYgCCi1Myi', '石安值班长', 5, 5, '13900000114', 1, 0),
(115, 'sa_operator', 'EMP0115', '$2b$10$OwFJIcWZ5GHEgR1zDUDq8e9uShqGYD4XXPIfKC7fpPpwYCGV4Z7sO', '石安值班员', 5, 5, '13900000115', 1, 0);

INSERT INTO `sys_user_role` (`user_id`, `role_id`) VALUES
(1, 1), (1, 2001),
(101, 2001),
(102, 2002), (102, 2003),
(103, 2003),
(104, 2004),
(105, 2005), (105, 2006),
(106, 2006),
(107, 2007),
(108, 2008), (108, 2009),
(109, 2009),
(110, 2010),
(111, 2011), (111, 2012),
(112, 2012),
(113, 2013),
(114, 2014), (114, 2015),
(115, 2015);

-- 系统管理员与各级机构管理员拥有全部已上线权限。
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN')
  AND r.`deleted` = 0 AND r.`status` = 1
  AND m.`deleted` = 0 AND m.`status` = 1;

-- 值班长：全组监督、排班只读、考勤处理、交接全流程、记录处理、通信/巡查管理。
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`role_code` = 'DUTY_LEADER'
  AND r.`deleted` = 0 AND r.`status` = 1
  AND m.`menu_id` IN (1, 17, 1704, 18, 1800, 1801,
                      19, 1900, 1904, 1905, 1906, 1907, 1908,
                      22, 2200, 23, 2300, 2301, 2302,
                      24, 2400, 2401, 2402, 2403, 2404);

-- 值班员：工作台、本人考勤、信息记录闭环、通信受理、巡查上报。
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`role_code` = 'DUTY_OPERATOR'
  AND r.`deleted` = 0 AND r.`status` = 1
  AND m.`menu_id` IN (1, 18,
                      19, 1900, 1901, 1902, 1903, 1904, 1905, 1908, 1909,
                      22, 2200, 23, 2300);
