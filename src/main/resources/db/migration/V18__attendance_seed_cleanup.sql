-- 清理接口联调测试数据，并重置演示考勤异常处理状态。

DELETE FROM `emg_duty_attendance`
WHERE `external_record_id` = 'TEST-20261129-1-1';

DELETE FROM `emg_duty_attendance_sync_log`
WHERE `batch_no` = 'TEST-20261129-1';

UPDATE `emg_duty_attendance`
SET `exception_handled` = 0,
    `exception_remark` = NULL,
    `handled_by` = NULL,
    `handled_time` = NULL
WHERE `external_record_id` LIKE 'SEED-%';
