ALTER TABLE emg_duty_attendance
    ADD COLUMN data_source varchar(16) NOT NULL DEFAULT 'EXTERNAL' COMMENT 'EXTERNAL 实际推送，DEMO 演示';
UPDATE emg_duty_attendance SET data_source = 'DEMO' WHERE external_record_id LIKE 'SEED-%';

ALTER TABLE emg_duty_patrol_task
    ADD COLUMN camera_code varchar(64) NULL COMMENT '视频巡查摄像机编号快照',
    ADD COLUMN camera_name varchar(120) NULL COMMENT '摄像机名称快照',
    ADD COLUMN video_source varchar(16) NULL COMMENT '视频目录来源：DEMO 或实际服务',
    ADD COLUMN video_quality varchar(16) NULL COMMENT '人工画质评价',
    ADD COLUMN plan_review_status varchar(16) NULL COMMENT '本地任务审批状态',
    ADD COLUMN plan_review_by bigint NULL COMMENT '审批人账号',
    ADD COLUMN plan_review_name varchar(100) NULL COMMENT '审批人姓名快照',
    ADD COLUMN plan_review_at datetime NULL COMMENT '审批时间',
    ADD COLUMN plan_review_remark varchar(500) NULL COMMENT '审批意见';
