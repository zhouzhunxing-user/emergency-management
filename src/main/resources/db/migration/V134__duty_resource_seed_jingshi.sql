-- V134 集中京石公司演示数据（WP-41 补充）。
-- 目标：用同一家公司（京石公司，org_id=4）完成五大模块功能测试。
-- 本脚本补充京石公司的值班记录、交接班、收发文、考勤申请、历史排班，以及专家、车辆、知识文献和一份危化品专项预案。

INSERT INTO `emg_duty_record` (`record_no`, `record_title`, `record_type`, `record_content`, `source`,
    `record_status`, `focus_flag`, `happen_time`, `location`, `involved_unit`, `contact_name`, `contact_phone`,
    `process_result`, `completed_at`, `archived_at`, `review_status`, `org_id`, `shift_id`, `shift_date`,
    `shift_name`, `owner_id`, `owner_name`, `assignee_id`, `assignee_name`, `create_by`, `create_time`,
    `update_by`, `update_time`)
VALUES
('XX-JS-202612-001', '群众来电：K220 附近车辆故障求助', 'PHONE', '司机反映车辆在京港澳高速 K220 附近抛锚，需要救援。',
 'CUSTOMER', 'PENDING', 0, '2026-12-03 09:15:00', '京港澳高速 K220', NULL, '王先生', '138****6101',
 NULL, NULL, NULL, 'NOT_REQUIRED', 4, 4, '2026-12-03', '白班', 112, '赵晓东', 112, '赵晓东', 112, '2026-12-03 09:16:00', 112, '2026-12-03 09:16:00'),
('XX-JS-202612-002', '保定收费站 ETC 车道设备异常', 'EQUIPMENT', '保定收费站 3 号 ETC 车道无法正常抬杆，需现场检修。',
 'PATROL', 'PENDING', 0, '2026-12-03 08:40:00', '保定收费站 3 号车道', '机电维护组', '维护值班员', '139****3202',
 NULL, NULL, NULL, 'NOT_REQUIRED', 4, 4, '2026-12-03', '白班', 110, '刘振华', 14002, '陈立军', 110, '2026-12-03 08:42:00', 110, '2026-12-03 08:42:00'),
('XX-JS-202612-003', '巡查发现 K305 路面散落物', 'PATROL', '巡查发现 K305 行车道有散落铁皮，存在安全隐患。',
 'PATROL', 'PENDING', 1, '2026-12-03 07:50:00', '京港澳高速 K305', '养护工区', NULL, NULL,
 NULL, NULL, NULL, 'NOT_REQUIRED', 4, 4, '2026-12-03', '白班', 111, '高鹏', 112, '赵晓东', 111, '2026-12-03 07:52:00', 111, '2026-12-03 07:52:00'),
('XX-JS-202612-004', '高速交警通报 K180 两车剐蹭', 'PHONE', '高速交警通报 K180 发生两车剐蹭，无人员受伤，需路政配合处置。',
 'PHONE', 'COMPLETED', 0, '2026-12-02 10:20:00', '京港澳高速 K180', '高速交警保定大队', '交警值班室', '0312-****110',
 '已通知路政到场处置，现场恢复通行。', '2026-12-02 11:05:00', NULL, 'NOT_REQUIRED', 4, 4, '2026-12-02', '白班', 112, '赵晓东', 112, '赵晓东', 112, '2026-12-02 10:22:00', 112, '2026-12-02 11:05:00'),
('XX-JS-202612-005', 'K260 情报板黑屏', 'EQUIPMENT', 'K260 龙门架情报板黑屏，无法发布路况信息。',
 'PATROL', 'COMPLETED', 0, '2026-12-02 14:10:00', '京港澳高速 K260', '机电维护组', NULL, NULL,
 '已更换电源模块，情报板恢复正常。', '2026-12-02 16:30:00', NULL, 'NOT_REQUIRED', 4, 4, '2026-12-02', '白班', 14002, '陈立军', 14002, '陈立军', 14002, '2026-12-02 14:12:00', 14002, '2026-12-02 16:30:00'),
('XX-JS-202612-006', '市应急管理局来电了解除雪准备', 'VISIT', '市应急管理局来电了解京石公司除雪保畅物资与队伍准备情况。',
 'PHONE', 'COMPLETED', 0, '2026-12-01 15:00:00', NULL, '保定市应急管理局', '李处长', '0312-****220',
 '已反馈除雪物资和队伍准备情况。', '2026-12-01 15:20:00', NULL, 'NOT_REQUIRED', 4, 4, '2026-12-01', '白班', 111, '高鹏', 111, '高鹏', 111, '2026-12-01 15:02:00', 111, '2026-12-01 15:20:00'),
('XX-JS-202612-007', '收到省厅冬季保畅文件', 'DOCUMENT', '收到省交通运输厅关于加强冬季高速公路保畅工作的通知。',
 'MANUAL', 'ARCHIVED', 1, '2026-12-01 09:00:00', NULL, '河北省交通运输厅', NULL, NULL,
 '已转办养护与指挥中心落实。', '2026-12-01 09:30:00', '2026-12-01 10:00:00', 'NOT_REQUIRED', 4, 4, '2026-12-01', '白班', 110, '刘振华', 111, '高鹏', 110, '2026-12-01 09:02:00', 110, '2026-12-01 10:00:00'),
('XX-JS-202612-008', '投诉：服务区停车秩序', 'PHONE', '司乘反映保定服务区货车停车秩序混乱。',
 'CUSTOMER', 'ARCHIVED', 0, '2026-11-30 16:20:00', '保定服务区', '服务区管理公司', '刘女士', '137****8808',
 '已协调服务区加强疏导并回访。', '2026-11-30 17:10:00', '2026-11-30 17:30:00', 'NOT_REQUIRED', 4, 4, '2026-11-30', '白班', 111, '高鹏', 112, '赵晓东', 111, '2026-11-30 16:22:00', 111, '2026-11-30 17:30:00'),
('XX-JS-202612-009', '巡查发现 K410 隔离栅损坏', 'PATROL', '巡查发现 K410 外侧隔离栅破损，存在行人上高速风险。',
 'PATROL', 'COMPLETED', 1, '2026-11-30 10:30:00', '京港澳高速 K410', '养护工区', NULL, NULL,
 '养护工区已完成修复。', '2026-11-30 15:00:00', NULL, 'NOT_REQUIRED', 4, 4, '2026-11-30', '白班', 112, '赵晓东', 112, '赵晓东', 112, '2026-11-30 10:32:00', 112, '2026-11-30 15:00:00'),
('XX-JS-202612-010', '集团值班室抽查在岗情况', 'VISIT', '交投集团值班室电话抽查京石公司值班在岗情况。',
 'PHONE', 'PENDING', 1, '2026-12-03 10:05:00', NULL, '河北交投集团', '集团值班员', '0311-****330',
 NULL, NULL, NULL, 'NOT_REQUIRED', 4, 4, '2026-12-03', '白班', 110, '刘振华', 110, '刘振华', 110, '2026-12-03 10:06:00', 110, '2026-12-03 10:06:00');

INSERT INTO `emg_duty_handover` (`org_id`, `handover_no`, `handover_date`, `shift_id`, `shift_name`,
    `outgoing_leader_id`, `outgoing_leader_name`, `incoming_leader_id`, `incoming_leader_name`,
    `handover_status`, `notes`, `item_total`, `focus_total`, `checked_total`, `face_verified`,
    `submitted_at`, `confirmed_at`, `create_by`, `create_time`, `update_by`, `update_time`,
    `confirmation_method`)
VALUES
(4, 'JJ-JS-202612-001', '2026-12-01', 4, '白班', 111, '高鹏', 112, '赵晓东', 'CONFIRMED',
 '当班设备运行正常，未闭环事项已逐项交接。', 4, 1, 4, 0, '2026-12-01 16:05:00', '2026-12-01 16:08:00',
 111, '2026-12-01 16:05:00', 112, '2026-12-01 16:08:00', 'LEGACY_PASSWORD'),
(4, 'JJ-JS-202612-002', '2026-12-03', 4, '白班', 112, '赵晓东', 14002, '陈立军', 'DRAFT',
 '当班遗留路面散落物与设备异常两项待跟进。', 2, 0, 0, 0, NULL, NULL,
 112, '2026-12-03 16:02:00', 112, '2026-12-03 16:02:00', NULL);

INSERT INTO `emg_duty_document` (`org_id`, `document_no`, `document_type`, `category`, `title`, `content`,
    `confidentiality`, `status`, `version`, `approved_by`, `approved_at`, `archived_at`, `retention_until`,
    `create_by`, `create_time`, `update_by`, `update_time`)
VALUES
(4, 'SW-JS-2026-001', 'INCOMING', '综合文件', '关于做好冬季除雪保畅工作的通知',
 '各收费站、养护工区：请于 11 月 30 日前完成除雪物资盘点、设备检修和队伍备勤，确保降雪后 2 小时内完成主线路面清理。',
 'INTERNAL', 'DISTRIBUTED', 1, 111, '2026-12-01 10:20:00', NULL, NULL, 110, '2026-12-01 09:30:00', 111, '2026-12-01 10:20:00'),
(4, 'SW-JS-2026-002', 'OUTGOING', '综合文件', '关于报送十二月份值班安排的函',
 '交投集团值班室：现将京石公司十二月份值班安排报送如下，请审阅。',
 'INTERNAL', 'DRAFT', 1, NULL, NULL, NULL, NULL, 110, '2026-12-02 09:10:00', 110, '2026-12-02 09:10:00');

INSERT INTO `emg_duty_attendance_application` (`org_id`, `applicant_id`, `application_type`, `attendance_id`,
    `start_time`, `end_time`, `reason`, `status`, `reviewer_id`, `review_remark`, `reviewed_at`, `withdrawn_at`,
    `create_time`)
VALUES
(4, 112, 'LEAVE', NULL, '2026-12-05 09:00:00', '2026-12-05 12:00:00', '事假半天，家中有事。', 'APPROVED',
 111, '同意', '2026-12-03 17:00:00', NULL, '2026-12-03 16:40:00'),
(4, 14002, 'OVERTIME', NULL, '2026-12-06 18:00:00', '2026-12-06 21:00:00', '除雪备勤加班。', 'PENDING',
 NULL, NULL, NULL, NULL, '2026-12-03 17:20:00');

INSERT INTO `emg_duty_schedule` (`org_id`, `schedule_month`, `status`, `create_by`, `create_time`, `update_by`, `update_time`)
SELECT 4, '2026-11', 'PUBLISHED', 110, '2026-10-28 10:00:00', 110, '2026-10-28 10:00:00'
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_schedule` WHERE `org_id` = 4 AND `schedule_month` = '2026-11');

INSERT INTO `emg_resource_expert` (`org_id`, `expert_name`, `unit`, `birth_month`, `gender`, `title`, `post`,
    `phone`, `address`, `field`, `specialties`, `audit_status`, `data_source`, `create_by`, `create_time`)
VALUES
(4, '李国强', '河北交投集团京石公司', '1972-08', '男', '高级工程师', '养护部主任', '139****3101',
 '保定市莲池区', '道路养护', '路面养护,路基病害', 'APPROVED', 'DEMO', 110, '2026-12-03 11:00:00'),
(4, '赵敏', '京石公司指挥中心', '1980-03', '女', '高级工程师', '指挥中心主任', '137****5202',
 '石家庄市桥西区', '应急指挥', '调度指挥,应急处置', 'APPROVED', 'DEMO', 110, '2026-12-03 11:01:00'),
(4, '孙浩', '保定市应急管理局', '1975-11', '男', '工程师', '应急协调处处长', '136****7303',
 '保定市竞秀区', '应急管理', '预案管理,应急联动', 'APPROVED', 'DEMO', 110, '2026-12-03 11:02:00');

INSERT INTO `emg_resource_transport_vehicle` (`org_id`, `plate`, `vehicle_type`, `capacity`, `company_id`,
    `driver`, `vehicle_status`, `audit_status`, `location`, `longitude`, `latitude`, `mileage`,
    `insurance_expire`, `inspection_expire`, `create_by`, `create_time`)
VALUES
(4, '冀A·E4102', '重型清障车', '50t', 4, '刘建军', 'AVAILABLE', 'APPROVED', '京石公司保定养护工区',
 115.480000, 38.860000, 18650.00, '2027-08-20', '2027-04-15', 110, '2026-12-03 11:10:00');

INSERT INTO `emg_resource_knowledge_doc` (`org_id`, `title`, `category`, `tags`, `version`, `owner_name`,
    `doc_status`, `shared`, `summary`, `content`, `data_source`, `downloads`, `reviewer`, `review_note`,
    `publish_time`, `create_by`, `create_time`)
VALUES
(4, '冬季除雪保畅处置要点', '处置经验', '恶劣天气 / 除雪 / 保畅', 'V1.0', '刘振华', 'PUBLISHED', 1,
 '小雪、中雪、大雪分级响应与除雪作业组织要点。',
 '一、小雪：巡查为主，重点路段预撒融雪剂；二、中雪：启动除雪车梯队作业，限速 60；三、大雪：全线除雪，必要时分流管制；四、作业完成后核查路面与情报板发布。',
 'DEMO', 45, '高鹏', '内容与现行预案一致，同意发布', '2026-11-20 10:00:00', 110, '2026-11-20 09:30:00');

INSERT INTO `emg_plan_doc` (`org_id`, `plan_code`, `plan_name`, `category`, `event_type`, `levels`, `impacts`,
    `impact_scope`, `roads`, `direction`, `region`, `env_factors`, `keywords`, `version`, `status`,
    `owner_name`, `owner_id`, `description`, `source`, `data_source`, `create_by`, `create_time`)
VALUES
(4, 'YA-JS-2026-006', '京石公司危险货物运输事故专项应急预案', '专项预案', '危险货物运输', 'Ⅱ级,Ⅲ级',
 '人员伤亡,环境污染', '路段', '京港澳高速', '双向', '保定段', '泄漏,燃爆', '危化品,泄漏,处置',
 'V1.0', 'DRAFT', '刘振华', 110, '用于危险货物运输车辆泄漏、燃爆等事故的现场处置与联动。',
 'MANUAL', 'DEMO', 110, '2026-12-03 11:20:00');
