-- 修正 WP22 验收测试事件的时间顺序。
-- 原数据中上报、到场、恢复通行时间早于事件发生时间，导致统计报表出现负时长。
-- 仅按事件编号与标题定位测试数据，避免影响其他环境中的同 ID 事件。

UPDATE `emg_plan_event`
SET `occurred_at` = '2026-12-03 08:00:00',
    `reported_at` = '2026-12-03 08:06:47',
    `started_at`  = '2026-12-03 08:21:47'
WHERE `event_id` = 12
  AND `event_no` = 'EV-20261203-006'
  AND `title` = 'WP22 评估测试事件';

UPDATE `emg_plan_event`
SET `occurred_at` = '2026-12-03 08:00:00',
    `reported_at` = '2026-12-03 08:17:03',
    `started_at`  = '2026-12-03 08:27:03'
WHERE `event_id` = 13
  AND `event_no` = 'EV-20261203-013'
  AND `title` = 'WP22 四级测试事件';
