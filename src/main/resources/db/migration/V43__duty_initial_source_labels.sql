-- Device registration and hardware connectivity are separate. Keep the source available for later synchronization.
ALTER TABLE emg_duty_attendance_device
    ADD COLUMN data_source VARCHAR(16) NOT NULL DEFAULT 'MANUAL' COMMENT 'MANUAL 人工登记，DEMO 初始化，EXTERNAL 外部同步';

UPDATE emg_duty_attendance_sync_log
SET source = 'DEMO'
WHERE batch_no = 'SEED-20261129' AND source = 'EXTERNAL';
