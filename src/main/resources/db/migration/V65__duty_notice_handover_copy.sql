-- 交接超时提醒文案补充接班人：让管理员一眼看出该催谁。
UPDATE `emg_duty_notice` `n`
JOIN `emg_duty_handover` `h` ON `h`.`handover_id` = `n`.`biz_id`
SET `n`.`content` = CASE
    WHEN `n`.`dedup_key` LIKE 'HANDOVER_OVERDUE_ESC:%' THEN
        CONCAT(CASE WHEN `h`.`handover_status` = 'REVIEW'
                    THEN '审核人仍未审核'
                    ELSE CONCAT('接班人 ', COALESCE(`h`.`incoming_leader_name`, '未指定'), '仍未签字') END,
               '，请督促处理；确认截止 ',
               DATE_FORMAT(`h`.`due_at`, '%m-%d %H:%i'))
    ELSE
        CONCAT('交班人 ', COALESCE(`h`.`outgoing_leader_name`, ''),
               ' → 接班人 ', COALESCE(`h`.`incoming_leader_name`, '未指定'),
               '，当前等待', CASE WHEN `h`.`handover_status` = 'REVIEW' THEN '审核' ELSE '接班签字' END,
               '，确认截止 ', DATE_FORMAT(`h`.`due_at`, '%m-%d %H:%i'))
END
WHERE `n`.`scene_code` = 'HANDOVER_OVERDUE' AND `n`.`biz_type` = 'HANDOVER'
  AND `h`.`due_at` IS NOT NULL;
