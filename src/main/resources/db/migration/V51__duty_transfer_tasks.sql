CREATE TABLE emg_duty_transfer_task (
  task_id BIGINT NOT NULL AUTO_INCREMENT,
  task_no VARCHAR(32) NOT NULL,
  org_id BIGINT NOT NULL,
  call_id BIGINT NULL,
  record_id BIGINT NULL,
  channel VARCHAR(20) NULL,
  task_type VARCHAR(24) NOT NULL,
  title VARCHAR(120) NOT NULL,
  description VARCHAR(2000) NOT NULL,
  priority VARCHAR(12) NOT NULL DEFAULT 'NORMAL',
  due_at DATETIME NOT NULL,
  assignee_id BIGINT NOT NULL,
  assignee_name VARCHAR(100) NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'PENDING_APPROVAL',
  approval_opinion VARCHAR(1200) NULL,
  resolution VARCHAR(2000) NULL,
  customer_feedback VARCHAR(1000) NULL,
  satisfaction TINYINT NULL,
  version INT NOT NULL DEFAULT 0,
  create_by BIGINT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_by BIGINT NULL,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted INT NOT NULL DEFAULT 0,
  PRIMARY KEY (task_id),
  UNIQUE KEY uk_duty_transfer_no (task_no),
  KEY idx_duty_transfer_org_status (org_id, status, due_at),
  KEY idx_duty_transfer_assignee (org_id, assignee_id, status),
  KEY idx_duty_transfer_call (call_id),
  CONSTRAINT fk_duty_transfer_call FOREIGN KEY (call_id) REFERENCES emg_duty_call(call_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='值班转接咨诉任务';

CREATE TABLE emg_duty_transfer_log (
  log_id BIGINT NOT NULL AUTO_INCREMENT,
  org_id BIGINT NOT NULL,
  task_id BIGINT NOT NULL,
  action VARCHAR(24) NOT NULL,
  actor_name VARCHAR(100) NOT NULL,
  remark VARCHAR(1200) NULL,
  from_status VARCHAR(24) NULL,
  to_status VARCHAR(24) NULL,
  create_by BIGINT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_by BIGINT NULL,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted INT NOT NULL DEFAULT 0,
  PRIMARY KEY (log_id),
  KEY idx_duty_transfer_log (org_id, task_id, log_id),
  CONSTRAINT fk_duty_transfer_log_task FOREIGN KEY (task_id) REFERENCES emg_duty_transfer_task(task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='值班转接咨诉办理流水';

INSERT INTO sys_menu (menu_id,parent_id,sort_order,menu_name,menu_type,route,component,perms,icon,visible,status,is_cache)
VALUES (2216,22,7,'创建转接咨诉任务','F',NULL,NULL,'emg:duty:transfer:dispatch',NULL,0,1,0),
       (2217,22,8,'审批转接咨诉任务','F',NULL,NULL,'emg:duty:transfer:approve',NULL,0,1,0),
       (2218,22,9,'办理转接咨诉任务','F',NULL,NULL,'emg:duty:transfer:work',NULL,0,1,0);

INSERT INTO sys_role_menu (role_id,menu_id)
SELECT r.role_id,m.menu_id FROM sys_role r CROSS JOIN sys_menu m
WHERE r.deleted=0 AND r.status=1 AND m.menu_id BETWEEN 2216 AND 2218
  AND ((m.menu_id=2216 AND r.role_code IN ('SYS_ADMIN','BUSINESS_ADMIN','DUTY_LEADER','DUTY_OPERATOR'))
    OR (m.menu_id=2217 AND r.role_code IN ('SYS_ADMIN','BUSINESS_ADMIN','DUTY_LEADER'))
    OR (m.menu_id=2218 AND r.role_code IN ('SYS_ADMIN','BUSINESS_ADMIN','DUTY_LEADER','DUTY_OPERATOR')));

-- 为每个含办理人员的机构创建一条可走完整审批链的演练任务；唯一任务编号使迁移/脚本重复执行不重复造数。
INSERT INTO emg_duty_transfer_task
(task_no,org_id,call_id,record_id,channel,task_type,title,description,priority,due_at,assignee_id,assignee_name,status,version,create_by,create_time,update_by,update_time,deleted)
SELECT CONCAT('ZB-DEMO-',u.org_id),u.org_id,NULL,NULL,'CUSTOMER','CONSULTATION',
       '演练事项：汛期服务咨询协同处理',
       '模拟客服转办数据。请核实辖区汛期服务保障安排，联系来电人说明当前处置进度，并将处理结果回填。该数据可由后续客服/工单接口同步替换。',
       'HIGH',DATE_ADD(NOW(),INTERVAL 2 DAY),u.user_id,u.nick_name,'PENDING_APPROVAL',0,u.user_id,NOW(),u.user_id,NOW(),0
FROM sys_user u
WHERE u.deleted=0 AND u.status=1
  AND u.user_id=(
    SELECT MIN(uu.user_id) FROM sys_user uu
    JOIN sys_user_role ur ON ur.user_id=uu.user_id
    JOIN sys_role r ON r.role_id=ur.role_id AND r.deleted=0 AND r.status=1
    JOIN sys_role_menu rm ON rm.role_id=r.role_id
    JOIN sys_menu m ON m.menu_id=rm.menu_id AND m.deleted=0 AND m.status=1
    WHERE uu.org_id=u.org_id AND uu.deleted=0 AND uu.status=1 AND m.perms='emg:duty:transfer:work'
  )
  AND NOT EXISTS (SELECT 1 FROM emg_duty_transfer_task t WHERE t.task_no=CONCAT('ZB-DEMO-',u.org_id));

INSERT INTO emg_duty_transfer_log
(org_id,task_id,action,actor_name,remark,from_status,to_status,create_by,create_time,update_by,update_time,deleted)
SELECT t.org_id,t.task_id,'DEMO_SEED',COALESCE(u.nick_name,'系统演练数据'),
       '初始化演练事项：审批通过后由承办人办理，提交结果并完成客户回访。',NULL,'PENDING_APPROVAL',u.user_id,NOW(),u.user_id,NOW(),0
FROM emg_duty_transfer_task t
LEFT JOIN sys_user u ON u.user_id=t.create_by
WHERE t.task_no LIKE 'ZB-DEMO-%'
  AND NOT EXISTS (SELECT 1 FROM emg_duty_transfer_log l WHERE l.task_id=t.task_id AND l.action='DEMO_SEED');
