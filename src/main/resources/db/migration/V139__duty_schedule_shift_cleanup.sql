-- 批 1A 返修 · F-01：清理草稿排班中残留的已停用「备勤」班次。
--
-- 背景：V138 停用了全天「备勤」班次（00:00:00-23:59:59）并删掉了对应的排班格子，
--      但漏删了 emg_duty_schedule_shift 关联行。草稿排班回显时仍按 4 个班次渲染，
--      发现备勤班次 status = 0，直接生成 BLOCKER「备勤不可用」，把发布按钮锁死。
--
-- 原则：只动 DRAFT，绝不改 PUBLISHED 历史排班（历史列由排班快照保证）。
-- 本脚本幂等，可重复执行。

-- 1) 先清理草稿排班里停用全天班次的格子，避免关联行删除后留下孤立方格。
DELETE `c`
FROM `emg_duty_schedule_cell` `c`
         JOIN `emg_duty_schedule` `s` ON `s`.`schedule_id` = `c`.`schedule_id` AND `s`.`deleted` = 0
         JOIN `emg_duty_shift` `sh` ON `sh`.`shift_id` = `c`.`shift_id` AND `sh`.`deleted` = 0
WHERE `s`.`status` = 'DRAFT'
  AND `sh`.`status` = 0
  AND `sh`.`start_time` = '00:00:00'
  AND `sh`.`end_time` = '23:59:59';

-- 2) 删除草稿排班与停用全天班次的关联行，草稿回显即只剩白/中/夜。
DELETE `ss`
FROM `emg_duty_schedule_shift` `ss`
         JOIN `emg_duty_schedule` `s` ON `s`.`schedule_id` = `ss`.`schedule_id` AND `s`.`deleted` = 0
         JOIN `emg_duty_shift` `sh` ON `sh`.`shift_id` = `ss`.`shift_id` AND `sh`.`deleted` = 0
WHERE `s`.`status` = 'DRAFT'
  AND `sh`.`status` = 0
  AND `sh`.`start_time` = '00:00:00'
  AND `sh`.`end_time` = '23:59:59';

-- 3) 自检（手工执行，勿放入迁移）：以下查询应返回空。
-- SELECT `s`.`org_id`, `s`.`schedule_month`, `sh`.`shift_name`
-- FROM `emg_duty_schedule_shift` `ss`
--          JOIN `emg_duty_schedule` `s` ON `s`.`schedule_id` = `ss`.`schedule_id` AND `s`.`deleted` = 0
--          JOIN `emg_duty_shift` `sh` ON `sh`.`shift_id` = `ss`.`shift_id` AND `sh`.`deleted` = 0
-- WHERE `s`.`status` = 'DRAFT' AND `sh`.`status` = 0;
