-- WP-26 报告摘要文案模板。

INSERT INTO `emg_template`
(`org_id`, `template_type`, `template_code`, `template_name`, `title_template`, `content_template`, `headers`, `description`, `enabled`)
SELECT 0, 'REPORT', 'REPORT_EVAL_SYSTEM', '应急体系评估报告摘要', NULL,
       '{orgName}对{period}应急体系情况开展了评估，综合得分{score}分，评价为{grade}。',
       NULL, '应急体系评估报告摘要', 1
WHERE NOT EXISTS (SELECT 1 FROM `emg_template` WHERE `template_type` = 'REPORT' AND `template_code` = 'REPORT_EVAL_SYSTEM' AND `org_id` = 0);

INSERT INTO `emg_template`
(`org_id`, `template_type`, `template_code`, `template_name`, `title_template`, `content_template`, `headers`, `description`, `enabled`)
SELECT 0, 'REPORT', 'REPORT_EVAL_CAPABILITY', '应急能力评估报告摘要', NULL,
       '{orgName}对{period}应急能力开展了评估，综合得分{score}分，评价为{grade}。',
       NULL, '应急能力评估报告摘要', 1
WHERE NOT EXISTS (SELECT 1 FROM `emg_template` WHERE `template_type` = 'REPORT' AND `template_code` = 'REPORT_EVAL_CAPABILITY' AND `org_id` = 0);

INSERT INTO `emg_template`
(`org_id`, `template_type`, `template_code`, `template_name`, `title_template`, `content_template`, `headers`, `description`, `enabled`)
SELECT 0, 'REPORT', 'REPORT_EVAL_PLAN', '预案评估报告摘要', NULL,
       '对《{planName}》（版本{version}）开展了评估，综合得分{score}分。',
       NULL, '预案评估报告摘要', 1
WHERE NOT EXISTS (SELECT 1 FROM `emg_template` WHERE `template_type` = 'REPORT' AND `template_code` = 'REPORT_EVAL_PLAN' AND `org_id` = 0);

INSERT INTO `emg_template`
(`org_id`, `template_type`, `template_code`, `template_name`, `title_template`, `content_template`, `headers`, `description`, `enabled`)
SELECT 0, 'REPORT', 'REPORT_EVAL_EFFECT', '处置效果评估报告摘要', NULL,
       '对事件“{eventTitle}”的处置效果开展了评估，综合得分{score}分，评价为{grade}。',
       NULL, '处置效果评估报告摘要', 1
WHERE NOT EXISTS (SELECT 1 FROM `emg_template` WHERE `template_type` = 'REPORT' AND `template_code` = 'REPORT_EVAL_EFFECT' AND `org_id` = 0);

INSERT INTO `emg_template`
(`org_id`, `template_type`, `template_code`, `template_name`, `title_template`, `content_template`, `headers`, `description`, `enabled`)
SELECT 0, 'REPORT', 'REPORT_EVAL_LOSS', '灾害损失评估报告摘要', NULL,
       '对事件“{eventTitle}”开展了灾害损失评估，处置成本{cost}元，灾害损失{loss}万元。',
       NULL, '灾害损失评估报告摘要', 1
WHERE NOT EXISTS (SELECT 1 FROM `emg_template` WHERE `template_type` = 'REPORT' AND `template_code` = 'REPORT_EVAL_LOSS' AND `org_id` = 0);

INSERT INTO `emg_template`
(`org_id`, `template_type`, `template_code`, `template_name`, `title_template`, `content_template`, `headers`, `description`, `enabled`)
SELECT 0, 'REPORT', 'REPORT_EVAL_REPLAY', '再现报告摘要', NULL,
       '还原了事件“{eventTitle}”从上报到结束的全过程，共{nodeCount}个节点，其中关键节点{keyCount}个。',
       NULL, '事件流程再现报告摘要', 1
WHERE NOT EXISTS (SELECT 1 FROM `emg_template` WHERE `template_type` = 'REPORT' AND `template_code` = 'REPORT_EVAL_REPLAY' AND `org_id` = 0);
