-- 现场可手工补录；既有来源没有可核验的渠道元数据，不将其标为网关接入。
ALTER TABLE emg_duty_call
    ADD COLUMN intake_mode VARCHAR(12) NOT NULL DEFAULT 'LEGACY' COMMENT '来源方式：MANUAL手工补录/LEGACY既有记录',
    ADD COLUMN event_category VARCHAR(32) DEFAULT NULL COMMENT '受理分类';
