-- Stable key for initialization and future external voice history synchronization.
ALTER TABLE emg_duty_call
    ADD COLUMN source_record_id VARCHAR(100) NULL COMMENT '来源记录稳定ID；手工补录为空',
    ADD UNIQUE KEY uk_duty_call_source (org_id,channel,intake_mode,source_record_id),
    ADD KEY idx_duty_call_org_channel_time (org_id,channel,deleted,call_time),
    MODIFY COLUMN intake_mode VARCHAR(12) NOT NULL DEFAULT 'LEGACY'
        COMMENT '来源方式：MANUAL手工补录/LEGACY既有记录/DEMO初始化';
