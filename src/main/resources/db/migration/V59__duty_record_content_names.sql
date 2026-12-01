-- 两条权限验证记录的正文仍用“值班员02”指代人员，替换为对应姓名。
UPDATE `emg_duty_record`
SET `record_content` = REPLACE(`record_content`, '值班员02', '刘天成')
WHERE `record_content` LIKE '%值班员02%';
