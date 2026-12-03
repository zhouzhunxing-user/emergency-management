-- V133 修正 V132 的机构交换：事件 141 为Ⅲ级，不应作为Ⅳ级交换。
-- 141 回到石安公司（5），改由Ⅳ级事件 140 交换到京石公司（4）。
-- 交换后两家机构仍为 36 起与 30 起，级别总量为Ⅰ级 2、Ⅱ级 5、Ⅲ级 21、Ⅳ级 38。

UPDATE `emg_plan_event` SET `org_id` = 5 WHERE `event_id` = 141 AND `org_id` = 4;
UPDATE `emg_event_outcome` SET `org_id` = 5 WHERE `event_id` = 141;
UPDATE `emg_plan_event_log` SET `org_id` = 5 WHERE `event_id` = 141;

UPDATE `emg_plan_event` SET `org_id` = 4 WHERE `event_id` = 140 AND `org_id` = 5;
UPDATE `emg_event_outcome` SET `org_id` = 4 WHERE `event_id` = 140;
UPDATE `emg_plan_event_log` SET `org_id` = 4 WHERE `event_id` = 140;
