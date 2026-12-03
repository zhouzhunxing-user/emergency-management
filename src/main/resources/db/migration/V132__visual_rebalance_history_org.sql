-- V132 历史事件机构分布均衡。
-- V123 生成时Ⅰ级、Ⅱ级事件集中在京石公司，本脚本做等量交换：
-- 京石公司（4）转出 1 起Ⅰ级（102）与 2 起Ⅱ级（108、109）到石安公司（5）；
-- 石安公司（5）转出 3 起Ⅳ级（137、139、141）到京石公司。
-- 两家机构事件总数仍为 36 起与 30 起，级别总量不变（Ⅰ级 2、Ⅱ级 5、Ⅲ级 20、Ⅳ级 39）。
-- V130/V131 引用的评估事件 101、110 不受影响。

UPDATE `emg_plan_event` SET `org_id` = 5 WHERE `event_id` IN (102, 108, 109) AND `org_id` = 4;
UPDATE `emg_event_outcome` SET `org_id` = 5 WHERE `event_id` IN (102, 108, 109);
UPDATE `emg_plan_event_log` SET `org_id` = 5 WHERE `event_id` IN (102, 108, 109);

UPDATE `emg_plan_event` SET `org_id` = 4 WHERE `event_id` IN (137, 139, 141) AND `org_id` = 5;
UPDATE `emg_event_outcome` SET `org_id` = 4 WHERE `event_id` IN (137, 139, 141);
UPDATE `emg_plan_event_log` SET `org_id` = 4 WHERE `event_id` IN (137, 139, 141);
