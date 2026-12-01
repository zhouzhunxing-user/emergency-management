-- 档案仍保留在同一审计表，记录归档方式，不清理历史审计数据。
ALTER TABLE sys_operation_log
    ADD COLUMN archive_mode VARCHAR(12) DEFAULT NULL COMMENT '归档方式 AUTO/MANUAL';
