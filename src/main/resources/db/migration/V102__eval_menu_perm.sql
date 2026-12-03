-- WP-22 评估页面菜单与按钮权限（页面组件在 WP-25 实现）。

INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`)
VALUES
(41, 40, 1, '评估总览', 'M', '/evaluation/overview', 'evaluation/EvaluationOverviewView', 'emg:evaluation:overview:list', 'DataAnalysis', 1, 1),
(42, 40, 2, '体系评估', 'M', '/evaluation/system', 'evaluation/EvaluationSystemView', 'emg:evaluation:system:list', 'OfficeBuilding', 1, 1),
(43, 40, 3, '能力评估', 'M', '/evaluation/capability', 'evaluation/EvaluationCapabilityView', 'emg:evaluation:capability:list', 'User', 1, 1),
(44, 40, 4, '预案评估', 'M', '/evaluation/plan', 'evaluation/EvaluationPlanView', 'emg:evaluation:plan:list', 'Document', 1, 1),
(45, 40, 5, '处置效果', 'M', '/evaluation/effect', 'evaluation/EvaluationEffectView', 'emg:evaluation:effect:list', 'TrendCharts', 1, 1),
(46, 40, 6, '灾害损失', 'M', '/evaluation/loss', 'evaluation/EvaluationLossView', 'emg:evaluation:loss:list', 'Money', 1, 1);

INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
VALUES
(7601, 41, 1, '导出评估数据', 'F', 'eval:export', 0, 1),
(7611, 42, 11, '保存评估', 'F', 'eval:task:score', 0, 1),
(7612, 42, 12, '确认评估结果', 'F', 'eval:task:confirm', 0, 1),
(7613, 42, 13, '维护过程再现', 'F', 'eval:replay:edit', 0, 1),
(7614, 42, 14, '维护评估策略', 'F', 'eval:strategy:edit', 0, 1),
(7615, 42, 15, '生成评估报告', 'F', 'eval:report:generate', 0, 1),
(7616, 42, 16, '查看评估任务', 'F', 'eval:task:view', 0, 1),
(7621, 46, 21, '录入处置成本', 'F', 'eval:cost:edit', 0, 1),
(7622, 46, 22, '核定处置成本', 'F', 'eval:cost:confirm', 0, 1),
(7623, 46, 23, '录入灾害损失', 'F', 'eval:loss:edit', 0, 1),
(7624, 46, 24, '核定灾害损失', 'F', 'eval:loss:confirm', 0, 1),
(7625, 46, 25, '登记奖励与责任', 'F', 'eval:reward:edit', 0, 1),
(7626, 46, 26, '确认奖励与责任', 'F', 'eval:reward:confirm', 0, 1);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id
FROM `sys_role` r
         JOIN `sys_menu` m
WHERE r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN')
  AND (m.menu_id IN (41, 42, 43, 44, 45, 46) OR m.menu_id IN (7601, 7611, 7612, 7613, 7614, 7615, 7616,
       7621, 7622, 7623, 7624, 7625, 7626))
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id
FROM `sys_role` r
         JOIN `sys_menu` m
WHERE r.role_code IN ('DUTY_LEADER', 'DUTY_OPERATOR')
  AND m.menu_id IN (41, 42, 43, 44, 45, 46, 7601, 7616)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);
