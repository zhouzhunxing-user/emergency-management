-- 演示数据人员姓名规范化：把“省厅值班长01”等占位名替换为真实姓名。
-- 仅用于本项目演示库；生产环境如接入真实人员，应以人事主数据为准，不应执行本脚本。
CREATE TEMPORARY TABLE `tmp_user_name_map` (
    `username` VARCHAR(50) NOT NULL,
    `old_name` VARCHAR(50) NOT NULL,
    `new_name` VARCHAR(50) NOT NULL
);

INSERT INTO `tmp_user_name_map` (`username`, `old_name`, `new_name`) VALUES
('prov_admin', '省厅管理员', '张建国'),
('prov_leader', '省厅值班长01', '李文博'),
('prov_leader02', '省厅值班长02', '王志远'),
('prov_leader03', '省厅值班长03', '赵海峰'),
('prov_leader04', '省厅值班长04', '孙立新'),
('prov_operator', '省厅值班员', '陈晓东'),
('prov_o02', '省厅值班员02', '刘天成'),
('prov_o03', '省厅值班员03', '杨春林'),
('prov_o04', '省厅值班员04', '郭建华'),
('prov_o05', '省厅值班员05', '何俊杰'),
('prov_o06', '省厅值班员06', '高峰'),
('prov_o07', '省厅值班员07', '罗晓峰'),
('prov_o08', '省厅值班员08', '梁志强'),
('prov_o09', '省厅值班员09', '宋文杰'),
('prov_o10', '省厅值班员10', '唐海涛'),
('prov_o11', '省厅值班员11', '韩立军'),
('prov_o12', '省厅值班员12', '曹永强'),
('jt_admin', '交投管理员', '周振国'),
('jt_leader', '交投值班长01', '马国庆'),
('jt_leader02', '交投值班长02', '杜文涛'),
('jt_leader03', '交投值班长03', '贾志刚'),
('jt_leader04', '交投值班长04', '魏建东'),
('jt_operator', '交投值班员', '冯海龙'),
('jt_o02', '交投值班员02', '董晓军'),
('jt_o03', '交投值班员03', '程立新'),
('jt_o04', '交投值班员04', '曹俊峰'),
('jt_o05', '交投值班员05', '袁春生'),
('jt_o06', '交投值班员06', '邓志勇'),
('jt_o07', '交投值班员07', '许文斌'),
('jt_o08', '交投值班员08', '傅晓东'),
('jt_o09', '交投值班员09', '沈国华'),
('jt_o10', '交投值班员10', '卢建平'),
('jt_o11', '交投值班员11', '蒋海峰'),
('jt_o12', '交投值班员12', '蔡志刚'),
('gs_admin', '高速管理员', '郑海涛'),
('gs_leader', '高速值班长01', '吴春雷'),
('gs_leader02', '高速值班长02', '石永强'),
('gs_leader03', '高速值班长03', '潘立新'),
('gs_leader04', '高速值班长04', '崔建国'),
('gs_operator', '高速值班员', '范晓东'),
('gs_o02', '高速值班员02', '段文军'),
('gs_o03', '高速值班员03', '侯志强'),
('gs_o04', '高速值班员04', '邵海峰'),
('gs_o05', '高速值班员05', '孟庆国'),
('gs_o06', '高速值班员06', '龙建军'),
('gs_o07', '高速值班员07', '万晓春'),
('gs_o08', '高速值班员08', '顾立军'),
('gs_o09', '高速值班员09', '赖文斌'),
('gs_o10', '高速值班员10', '覃志勇'),
('gs_o11', '高速值班员11', '武海涛'),
('gs_o12', '高速值班员12', '戴国栋'),
('js_admin', '京石管理员', '刘振华'),
('js_leader', '京石值班长01', '高鹏'),
('js_leader02', '京石值班长02', '张永刚'),
('js_leader03', '京石值班长03', '李春生'),
('js_leader04', '京石值班长04', '王海峰'),
('js_operator', '京石值班员', '赵晓东'),
('js_o02', '京石值班员02', '陈立军'),
('js_o03', '京石值班员03', '孙志刚'),
('js_o04', '京石值班员04', '周文杰'),
('js_o05', '京石值班员05', '吴海龙'),
('js_o06', '京石值班员06', '郑建军'),
('js_o07', '京石值班员07', '冯晓峰'),
('js_o08', '京石值班员08', '陈国华'),
('js_o09', '京石值班员09', '褚海涛'),
('js_o10', '京石值班员10', '卫志强'),
('js_o11', '京石值班员11', '蒋文军'),
('js_o12', '京石值班员12', '沈立新'),
('sa_admin', '石安管理员', '何志强'),
('sa_leader', '石安值班长01', '许文军'),
('sa_leader02', '石安值班长02', '邓立新'),
('sa_leader03', '石安值班长03', '曹海峰'),
('sa_leader04', '石安值班长04', '彭建国'),
('sa_operator', '石安值班员', '曾晓东'),
('sa_o02', '石安值班员02', '萧文涛'),
('sa_o03', '石安值班员03', '田志刚'),
('sa_o04', '石安值班员04', '董海龙'),
('sa_o05', '石安值班员05', '袁立军'),
('sa_o06', '石安值班员06', '潘晓峰'),
('sa_o07', '石安值班员07', '于国华'),
('sa_o08', '石安值班员08', '蒋海涛'),
('sa_o09', '石安值班员09', '蔡志强'),
('sa_o10', '石安值班员10', '余文军'),
('sa_o11', '石安值班员11', '杜立新'),
('sa_o12', '石安值班员12', '叶海峰');

-- 1) 无人员ID的历史日志与快照，先按旧姓名替换。
UPDATE `emg_duty_transfer_log` l
    JOIN `tmp_user_name_map` m ON l.`actor_name` = m.`old_name`
SET l.`actor_name` = m.`new_name`;
UPDATE `emg_duty_complaint_log` l
    JOIN `tmp_user_name_map` m ON l.`actor_name` = m.`old_name`
SET l.`actor_name` = m.`new_name`;
UPDATE `emg_duty_complaint_log` l
    JOIN `tmp_user_name_map` m ON l.`assignee_name` = m.`old_name`
SET l.`assignee_name` = m.`new_name`;
UPDATE `emg_duty_patrol_review_log` l
    JOIN `tmp_user_name_map` m ON l.`actor_name` = m.`old_name`
SET l.`actor_name` = m.`new_name`;
UPDATE `emg_duty_handover_item` i
    JOIN `tmp_user_name_map` m ON i.`owner_name` = m.`old_name`
SET i.`owner_name` = m.`new_name`;
UPDATE `emg_duty_handover_item` i
    JOIN `tmp_user_name_map` m ON i.`assignee_name` = m.`old_name`
SET i.`assignee_name` = m.`new_name`;

-- 2) 用户姓名。
UPDATE `sys_user` u
    JOIN `tmp_user_name_map` m ON u.`username` = m.`username`
SET u.`nick_name` = m.`new_name`;

-- 3) 带人员ID的当前快照，按ID回写，避免残留旧名。
UPDATE `emg_duty_record` r JOIN `sys_user` u ON u.`user_id` = r.`owner_id`
SET r.`owner_name` = u.`nick_name`;
UPDATE `emg_duty_record` r JOIN `sys_user` u ON u.`user_id` = r.`assignee_id`
SET r.`assignee_name` = u.`nick_name`;
UPDATE `emg_duty_record_log` l JOIN `sys_user` u ON u.`user_id` = l.`operator_id`
SET l.`operator_name` = u.`nick_name`;
UPDATE `emg_duty_handover` h JOIN `sys_user` u ON u.`user_id` = h.`outgoing_leader_id`
SET h.`outgoing_leader_name` = u.`nick_name`;
UPDATE `emg_duty_handover` h JOIN `sys_user` u ON u.`user_id` = h.`incoming_leader_id`
SET h.`incoming_leader_name` = u.`nick_name`;
UPDATE `emg_duty_handover_event` e JOIN `sys_user` u ON u.`user_id` = e.`actor_id`
SET e.`actor_name` = u.`nick_name`;
UPDATE `emg_duty_handover_item` i JOIN `sys_user` u ON u.`user_id` = i.`assigned_to_id`
SET i.`assigned_to_name` = u.`nick_name`;
UPDATE `emg_duty_handover_item` i
    JOIN `emg_duty_record` r ON r.`record_id` = i.`record_id`
    JOIN `sys_user` u ON u.`user_id` = r.`owner_id`
SET i.`owner_name` = u.`nick_name`;
UPDATE `emg_duty_handover_item` i
    JOIN `emg_duty_record` r ON r.`record_id` = i.`record_id`
    JOIN `sys_user` u ON u.`user_id` = r.`assignee_id`
SET i.`assignee_name` = u.`nick_name`;
UPDATE `emg_duty_patrol_task` t JOIN `sys_user` u ON u.`user_id` = t.`owner_id`
SET t.`owner_name` = u.`nick_name`;
UPDATE `emg_duty_patrol_task` t JOIN `sys_user` u ON u.`user_id` = t.`executed_by`
SET t.`executor_name` = u.`nick_name`;
UPDATE `emg_duty_patrol_task` t JOIN `sys_user` u ON u.`user_id` = t.`plan_review_by`
SET t.`plan_review_name` = u.`nick_name`;
UPDATE `emg_duty_transfer_task` t JOIN `sys_user` u ON u.`user_id` = t.`assignee_id`
SET t.`assignee_name` = u.`nick_name`;
UPDATE `emg_duty_complaint` c JOIN `sys_user` u ON u.`user_id` = c.`assignee_id`
SET c.`assignee_name` = u.`nick_name`;
UPDATE `emg_duty_document_log` l JOIN `sys_user` u ON u.`user_id` = l.`actor_id`
SET l.`actor_name` = u.`nick_name`;
UPDATE `emg_duty_document_recipient` r JOIN `sys_user` u ON u.`user_id` = r.`user_id`
SET r.`user_name` = u.`nick_name`;
UPDATE `emg_duty_call` c JOIN `sys_user` u ON u.`user_id` = c.`receiver_id`
SET c.`receiver_name` = u.`nick_name`;
UPDATE `sys_operation_log` l JOIN `sys_user` u ON u.`user_id` = l.`operator_id`
SET l.`operator_name` = u.`nick_name`;

DROP TEMPORARY TABLE `tmp_user_name_map`;
