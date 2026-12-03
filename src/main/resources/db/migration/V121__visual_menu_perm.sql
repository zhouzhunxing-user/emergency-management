-- V121 数据可视化菜单与按钮权限（WP-33）。
-- 区域坐标已由 V120 预置，本脚本只补菜单与权限。

INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`)
VALUES
(51, 50, 1, '综合态势', 'M', '/visualization/dashboard', 'visualization/VisualDashboardView', 'emg:visual:dashboard:list', 'DataBoard', 1, 1),
(52, 50, 2, '查询统计', 'M', '/visualization/query', 'visualization/VisualQueryView', 'emg:visual:query:list', 'DataLine', 1, 1),
(53, 50, 3, '数据分析', 'M', '/visualization/analysis', 'visualization/VisualAnalysisView', 'emg:visual:analysis:list', 'TrendCharts', 1, 1),
(54, 50, 4, '一张图', 'M', '/visualization/map', 'visualization/VisualMapView', 'emg:visual:map:list', 'Location', 1, 1),
(55, 50, 5, '报表与报告', 'M', '/visualization/reports', 'visualization/ReportView', 'emg:visual:report:list', 'Document', 1, 1);

INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
VALUES
(7701, 51, 1, '导出统计数据', 'F', 'visual:export', 0, 1),
(7711, 55, 11, '生成评估报告', 'F', 'visual:report:generate', 0, 1),
(7712, 55, 12, '编辑报告', 'F', 'visual:report:edit', 0, 1),
(7713, 55, 13, '确认报告', 'F', 'visual:report:confirm', 0, 1),
(7714, 55, 14, '归档报告', 'F', 'visual:report:archive', 0, 1),
(7715, 55, 15, '导出报告', 'F', 'visual:report:export', 0, 1),
(7716, 55, 16, '上传外部报告', 'F', 'visual:report:upload', 0, 1),
(7717, 55, 17, '查看报告', 'F', 'visual:report:list', 0, 1),
(7721, 55, 21, '维护区域坐标', 'F', 'visual:region:edit', 0, 1);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id
FROM `sys_role` r
         JOIN `sys_menu` m
WHERE r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN')
  AND m.menu_id IN (51, 52, 53, 54, 55, 7701, 7711, 7712, 7713, 7714, 7715, 7716, 7717, 7721)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id
FROM `sys_role` r
         JOIN `sys_menu` m
WHERE r.role_code IN ('DUTY_LEADER', 'DUTY_OPERATOR')
  AND m.menu_id IN (51, 52, 53, 54, 55, 7701, 7715, 7717)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);
