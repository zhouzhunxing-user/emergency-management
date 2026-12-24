-- 精简四类评估默认指标体系，严格对齐施工图 6.2.4 核心评价点：
-- 体系评估：5 维度 10 项；能力评估：4 维度 11 项；预案评估：3 组 9 项；处置效果：5 项。

-- =====================================================================
-- 1. 应急体系评估（9001）：10 维度 21 项 -> 5 维度 10 项（权重合计 100）
-- =====================================================================
UPDATE `emg_eval_indicator_system`
SET `cycle_type` = 'HALF_YEAR',
    `description` = '按组织与职责、制度与预案、值守与运行、队伍与物资、演练与改进五个维度评估应急体系。'
WHERE `system_id` = 9001;

UPDATE `emg_eval_indicator` SET `indicator_name` = '组织机构与职责', `weight` = 20, `sort_order` = 1, `standard_desc` = '领导机构、指挥场所、岗位职责与外部协同' WHERE `indicator_id` = 910101;
UPDATE `emg_eval_indicator` SET `indicator_name` = '制度与预案体系', `weight` = 20, `sort_order` = 2, `standard_desc` = '预案体系完整性与管理制度操作规程' WHERE `indicator_id` = 910103;
UPDATE `emg_eval_indicator` SET `indicator_name` = '值守与运行', `weight` = 20, `sort_order` = 3, `standard_desc` = '值班值守、交接班与信息报送流转' WHERE `indicator_id` = 910104;
UPDATE `emg_eval_indicator` SET `indicator_name` = '队伍与物资保障', `weight` = 20, `sort_order` = 4, `standard_desc` = '应急队伍配置与物资装备储备保障' WHERE `indicator_id` = 910105;
UPDATE `emg_eval_indicator` SET `indicator_name` = '演练培训与改进', `weight` = 20, `sort_order` = 5, `standard_desc` = '演练计划落实、监测培训与整改闭环' WHERE `indicator_id` = 910108;

UPDATE `emg_eval_indicator` SET `parent_id` = 910101, `indicator_name` = '领导机构与指挥保障', `weight` = 10, `sort_order` = 1, `standard_desc` = '领导与办事机构健全、指挥场所及通信设备可用' WHERE `indicator_id` = 920101;
UPDATE `emg_eval_indicator` SET `parent_id` = 910101, `indicator_name` = '岗位职责与外部协同', `weight` = 10, `sort_order` = 2, `standard_desc` = '岗位职责清单明确，与交警、路政、养护等协同顺畅' WHERE `indicator_id` = 920103;
UPDATE `emg_eval_indicator` SET `parent_id` = 910103, `indicator_name` = '应急预案体系完整性', `weight` = 10, `sort_order` = 1, `standard_desc` = '总体预案、专项预案与现场处置方案齐全有效' WHERE `indicator_id` = 920105;
UPDATE `emg_eval_indicator` SET `parent_id` = 910103, `indicator_name` = '管理制度与操作规程', `weight` = 10, `sort_order` = 2, `standard_desc` = '值守、培训、演练制度及关键岗位操作规程健全' WHERE `indicator_id` = 920106;
UPDATE `emg_eval_indicator` SET `parent_id` = 910104, `indicator_name` = '值班值守与交接班执行', `weight` = 10, `sort_order` = 1, `standard_desc` = '按考勤数据计算值守到位率' WHERE `indicator_id` = 920108;
UPDATE `emg_eval_indicator` SET `parent_id` = 910104, `indicator_name` = '信息报送与按期办结', `weight` = 10, `sort_order` = 2, `standard_desc` = '按值班记录计算按期办结率' WHERE `indicator_id` = 920109;
UPDATE `emg_eval_indicator` SET `parent_id` = 910105, `indicator_name` = '应急队伍与持证配置', `weight` = 10, `sort_order` = 1, `standard_desc` = '按救援人员持证情况计算持证率' WHERE `indicator_id` = 920110;
UPDATE `emg_eval_indicator` SET `parent_id` = 910105, `indicator_name` = '物资储备与装备保障', `weight` = 10, `sort_order` = 2, `standard_desc` = '按物资预警情况计算储备达标率' WHERE `indicator_id` = 920111;
UPDATE `emg_eval_indicator` SET `parent_id` = 910108, `indicator_name` = '演练计划完成情况', `weight` = 10, `sort_order` = 1, `standard_desc` = '按演练计划完成情况自动计算' WHERE `indicator_id` = 920116;
UPDATE `emg_eval_indicator` SET `parent_id` = 910108, `indicator_name` = '监测预警、培训与整改闭环', `weight` = 10, `sort_order` = 2, `standard_desc` = '重点路段监测预警有效，培训落实且复盘问题整改闭环' WHERE `indicator_id` = 920120;

UPDATE `emg_eval_indicator`
SET `deleted` = 1
WHERE `system_id` = 9001
  AND `indicator_id` IN (
    910102, 910106, 910107, 910109, 910110,
    920102, 920104, 920107, 920112, 920113, 920114, 920115, 920117, 920118, 920119, 920121
  );

-- =====================================================================
-- 2. 应急能力评估（9002）：4 维度 31 项 -> 4 维度 11 项（权重合计 100）
-- =====================================================================
UPDATE `emg_eval_indicator_system`
SET `cycle_type` = 'HALF_YEAR'
WHERE `system_id` = 9002;

UPDATE `emg_eval_indicator` SET `indicator_name` = '队伍配置合理性', `weight` = 10, `sort_order` = 1, `standard_desc` = '按在职人员与配置标准比值自动测算，兼顾岗位结构与持证' WHERE `indicator_id` = 920201;
UPDATE `emg_eval_indicator` SET `indicator_name` = '队伍处置效率', `weight` = 10, `sort_order` = 2, `standard_desc` = '按事件到场时长与目标时限比较，衡量响应与处置速度' WHERE `indicator_id` = 920204;
UPDATE `emg_eval_indicator` SET `indicator_name` = '队伍协同能力', `weight` = 10, `sort_order` = 3, `standard_desc` = '多支队伍联合处置时信息传递、分工与现场配合顺畅度' WHERE `indicator_id` = 920209;

UPDATE `emg_eval_indicator` SET `indicator_name` = '物资储备合理性', `weight` = 9, `sort_order` = 1, `standard_desc` = '按物资预警储备达标率测算，兼顾品种匹配与库点布局' WHERE `indicator_id` = 920212;
UPDATE `emg_eval_indicator` SET `indicator_name` = '物资调度效率', `weight` = 8, `sort_order` = 2, `standard_desc` = '按调拨响应时长测算，兼顾运输路径与方式适用性' WHERE `indicator_id` = 920213;
UPDATE `emg_eval_indicator` SET `indicator_name` = '装备性能适配性', `weight` = 8, `sort_order` = 3, `standard_desc` = '应急装备运行稳定性、功能实用性与不同等级事件适配度' WHERE `indicator_id` = 920216;

UPDATE `emg_eval_indicator` SET `indicator_name` = '装备配置完整性', `weight` = 9, `sort_order` = 1, `standard_desc` = '对照各类事件处置标准核查关键装备配置齐全度' WHERE `indicator_id` = 920219;
UPDATE `emg_eval_indicator` SET `indicator_name` = '装备维护有效性', `weight` = 8, `sort_order` = 2, `standard_desc` = '按可用装备完好率测算，兼顾维护计划频率与质量' WHERE `indicator_id` = 920221;
UPDATE `emg_eval_indicator` SET `indicator_name` = '装备技术先进性', `weight` = 8, `sort_order` = 3, `standard_desc` = '应急装备智能化、高效化与便携化水平' WHERE `indicator_id` = 920223;

UPDATE `emg_eval_indicator` SET `indicator_name` = '监测预警覆盖能力', `weight` = 10, `sort_order` = 1, `standard_desc` = '按摄像机在线率自动测算，兼顾预警提前量' WHERE `indicator_id` = 920226;
UPDATE `emg_eval_indicator` SET `indicator_name` = '通信与指挥技术支撑', `weight` = 10, `sort_order` = 2, `standard_desc` = '融合通信保障、数据支撑与智能方案匹配应用实效' WHERE `indicator_id` = 920228;

UPDATE `emg_eval_indicator`
SET `deleted` = 1
WHERE `system_id` = 9002
  AND `indicator_id` IN (
    920202, 920203, 920205, 920206, 920207, 920208,
    920210, 920211, 920214, 920215, 920217, 920218,
    920220, 920222, 920224, 920225,
    920227, 920229, 920230, 920231
  );

-- =====================================================================
-- 3. 应急预案评估（9003）：3 组 14 项 -> 3 组 9 项（权重合计 100 + 0）
-- =====================================================================
UPDATE `emg_eval_indicator` SET `indicator_name` = '事件类型适配性', `weight` = 18, `sort_order` = 1, `standard_desc` = '预案与实际事件类型、等级、场景及适用路段的契合度' WHERE `indicator_id` = 920301;
UPDATE `emg_eval_indicator` SET `indicator_name` = '处置流程合理性', `weight` = 16, `sort_order` = 2, `standard_desc` = '流程节点设置、责任岗位分工与时限要求合理，无冗余缺失' WHERE `indicator_id` = 920303;
UPDATE `emg_eval_indicator` SET `indicator_name` = '资源匹配性', `weight` = 16, `sort_order` = 3, `standard_desc` = '按方案资源缺口测算预案配置与实际可调用资源的一致性' WHERE `indicator_id` = 920306;

UPDATE `emg_eval_indicator` SET `indicator_name` = '事态控制效果', `weight` = 18, `sort_order` = 1, `standard_desc` = '处置措施对控制拥堵范围、影响人数与损失扩大的有效性' WHERE `indicator_id` = 920308;
UPDATE `emg_eval_indicator` SET `indicator_name` = '处置效率', `weight` = 18, `sort_order` = 2, `standard_desc` = '按使用该预案事件的平均响应与处置时长自动测算' WHERE `indicator_id` = 920309;
UPDATE `emg_eval_indicator` SET `indicator_name` = '公众满意度', `weight` = 14, `sort_order` = 3, `standard_desc` = '按回访满意度测算，兼顾信息公开、救援服务与恢复速度' WHERE `indicator_id` = 920310;

UPDATE `emg_eval_indicator`
SET `deleted` = 1
WHERE `system_id` = 9003
  AND `indicator_id` IN (920302, 920304, 920305, 920307, 920311);

-- 清理进行中（DRAFT）草稿任务中对应已停用指标的孤立评分行，确保草稿立即呈现精简后的指标清单
UPDATE `emg_eval_score` s
JOIN `emg_eval_task` t ON s.`task_id` = t.`task_id`
JOIN `emg_eval_indicator` i ON s.`indicator_id` = i.`indicator_id`
SET s.`deleted` = 1
WHERE t.`status` = 'DRAFT'
  AND t.`deleted` = 0
  AND i.`deleted` = 1
  AND s.`deleted` = 0;
