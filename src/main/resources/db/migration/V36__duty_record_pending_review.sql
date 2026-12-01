-- Normalize records submitted under the initial review flow.
UPDATE `emg_duty_record`
SET `record_status` = 'PENDING_REVIEW', `completed_at` = NULL
WHERE `record_status` = 'COMPLETED' AND `review_status` = 'PENDING';

UPDATE `emg_duty_record` r
JOIN `emg_duty_patrol_task` t ON t.`record_id` = r.`record_id` AND t.`org_id` = r.`org_id`
SET r.`correction_deadline` = t.`deadline`
WHERE r.`source` = 'PATROL' AND r.`record_status` IN ('PENDING', 'PROCESSING', 'PENDING_REVIEW')
  AND r.`correction_deadline` IS NULL AND t.`deadline` IS NOT NULL;
