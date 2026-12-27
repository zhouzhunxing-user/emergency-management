-- 为四类标准交通预案模板补齐真实占位符变量，使「模板生成预案」时专有交通参数能动态替换并落入节点/任务正文。
-- 仅对尚未包含 {{ 占位符的预置模板生效，幂等安全。

UPDATE `emg_plan_template`
SET `description` = CONCAT(COALESCE(`description`, ''), '；预警机制：{{预警等级机制}}；封闭方案：{{路段封闭方案}}；交通诱导：{{区域交通诱导方案}}；双向反馈：{{双向反馈要求}}'),
    `tasks_json` = REPLACE(`tasks_json`, '执行路段封闭、近端分流与远端区域交通诱导', '按「{{路段封闭方案}}」执行封闭管控，并按「{{区域交通诱导方案}}」开展诱导')
WHERE `template_code` = 'MB-PROV-STD-01' AND `deleted` = 0 AND COALESCE(`description`, '') NOT LIKE '%{{预警等级机制}}%';

UPDATE `emg_plan_template`
SET `description` = CONCAT(COALESCE(`description`, ''), '；预案区域：{{事故预案区域}}；事故路段：{{事故路段}}；专用车道：{{事故专用车道}}；临时管制：{{临时管制措施}}'),
    `tasks_json` = REPLACE(`tasks_json`, '开辟事故救援专用车道并对接医疗消防', '围绕「{{事故路段}}」按「{{事故专用车道}}」开辟通道并落实「{{临时管制措施}}」')
WHERE `template_code` = 'MB-PROV-STD-02' AND `deleted` = 0 AND COALESCE(`description`, '') NOT LIKE '%{{事故预案区域}}%';

UPDATE `emg_plan_template`
SET `description` = CONCAT(COALESCE(`description`, ''), '；施工路段：{{施工路段}}；影响范围：{{施工影响范围}}；占用与关闭方案：{{公路占用与车道关闭方案}}'),
    `tasks_json` = REPLACE(`tasks_json`, '执行应急撤场或临时借道保通措施', '按「{{公路占用与车道关闭方案}}」针对「{{施工路段}}」执行撤场或临时借道保通')
WHERE `template_code` = 'MB-PROV-STD-03' AND `deleted` = 0 AND COALESCE(`description`, '') NOT LIKE '%{{施工路段}}%';

UPDATE `emg_plan_template`
SET `description` = CONCAT(COALESCE(`description`, ''), '；活动区域：{{大型活动区域}}；影响范围：{{影响范围}}；封闭路段：{{封闭路段}}；交通干预：{{周边临时交通干预措施}}'),
    `tasks_json` = REPLACE(`tasks_json`, '落实活动封闭路段警戒与周边替代路线诱导', '围绕「{{封闭路段}}」执行警戒，并按「{{周边临时交通干预措施}}」落实诱导')
WHERE `template_code` = 'MB-PROV-STD-04' AND `deleted` = 0 AND COALESCE(`description`, '') NOT LIKE '%{{大型活动区域}}%';
