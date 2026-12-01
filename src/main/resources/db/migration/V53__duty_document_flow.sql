CREATE TABLE emg_duty_document (
  document_id BIGINT NOT NULL AUTO_INCREMENT COMMENT '收发文ID',
  org_id BIGINT NOT NULL COMMENT '所属机构',
  document_no VARCHAR(80) NOT NULL COMMENT '文号',
  document_type VARCHAR(12) NOT NULL COMMENT 'INCOMING收文/OUTGOING发文',
  category VARCHAR(40) NOT NULL COMMENT '文件分类',
  title VARCHAR(200) NOT NULL COMMENT '文件主题',
  content LONGTEXT NOT NULL COMMENT '文件正文摘要或内容',
  confidentiality VARCHAR(20) NOT NULL DEFAULT 'PUBLIC' COMMENT '密级',
  status VARCHAR(24) NOT NULL DEFAULT 'DRAFT' COMMENT '生命周期状态',
  version INT NOT NULL DEFAULT 0 COMMENT '并发版本',
  approved_by BIGINT NULL COMMENT '审批人',
  approved_at DATETIME NULL COMMENT '审批时间',
  archived_at DATETIME NULL COMMENT '归档时间',
  retention_until DATE NULL COMMENT '保留期限',
  create_by BIGINT NULL COMMENT '创建人',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_by BIGINT NULL COMMENT '更新人',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted INT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (document_id),
  UNIQUE KEY uk_duty_document_no (org_id, document_no),
  KEY idx_duty_document_status (org_id, status, create_time),
  KEY idx_duty_document_type (org_id, document_type, category),
  KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='值班收发文台账';

CREATE TABLE emg_duty_document_recipient (
  recipient_id BIGINT NOT NULL AUTO_INCREMENT COMMENT '分发签收ID',
  document_id BIGINT NOT NULL COMMENT '收发文ID',
  org_id BIGINT NOT NULL COMMENT '所属机构',
  user_id BIGINT NOT NULL COMMENT '接收人账号',
  user_name VARCHAR(100) NOT NULL COMMENT '接收人姓名快照',
  received_at DATETIME NULL COMMENT '签收时间',
  receipt_remark VARCHAR(500) NULL COMMENT '签收意见',
  create_by BIGINT NULL COMMENT '创建人',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_by BIGINT NULL COMMENT '更新人',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted INT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (recipient_id),
  UNIQUE KEY uk_duty_document_recipient (document_id, user_id),
  KEY idx_duty_document_recipient_user (org_id, user_id, received_at),
  CONSTRAINT fk_duty_document_recipient_doc FOREIGN KEY (document_id) REFERENCES emg_duty_document(document_id),
  KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='收发文传阅签收';

CREATE TABLE emg_duty_document_log (
  log_id BIGINT NOT NULL AUTO_INCREMENT COMMENT '流转日志ID',
  document_id BIGINT NOT NULL COMMENT '收发文ID',
  org_id BIGINT NOT NULL COMMENT '所属机构',
  action VARCHAR(24) NOT NULL COMMENT '动作',
  actor_id BIGINT NOT NULL COMMENT '操作人账号',
  actor_name VARCHAR(100) NOT NULL COMMENT '操作人姓名快照',
  remark VARCHAR(1000) NULL COMMENT '操作意见',
  from_status VARCHAR(24) NULL COMMENT '原状态',
  to_status VARCHAR(24) NULL COMMENT '目标状态',
  create_by BIGINT NULL COMMENT '创建人',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  update_by BIGINT NULL COMMENT '更新人',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted INT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (log_id),
  KEY idx_duty_document_log (org_id, document_id, log_id),
  CONSTRAINT fk_duty_document_log_doc FOREIGN KEY (document_id) REFERENCES emg_duty_document(document_id),
  KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='收发文流程审计';

INSERT INTO sys_menu (menu_id,parent_id,sort_order,menu_name,menu_type,route,component,perms,icon,visible,status,is_cache)
VALUES (2219,22,10,'查询收发文','F',NULL,NULL,'emg:duty:document:list',NULL,0,1,0),
       (2220,22,11,'登记收发文','F',NULL,NULL,'emg:duty:document:create',NULL,0,1,0),
       (2221,22,12,'审批收发文','F',NULL,NULL,'emg:duty:document:approve',NULL,0,1,0),
       (2222,22,13,'分发归档收发文','F',NULL,NULL,'emg:duty:document:distribute',NULL,0,1,0);
INSERT INTO sys_role_menu (role_id,menu_id)
SELECT r.role_id,m.menu_id FROM sys_role r CROSS JOIN sys_menu m
WHERE r.deleted=0 AND r.status=1 AND m.menu_id BETWEEN 2219 AND 2222
AND ((m.menu_id=2219 AND r.role_code IN ('SYS_ADMIN','BUSINESS_ADMIN','DUTY_LEADER','DUTY_OPERATOR'))
OR (m.menu_id=2220 AND r.role_code IN ('SYS_ADMIN','BUSINESS_ADMIN','DUTY_LEADER','DUTY_OPERATOR'))
OR (m.menu_id=2221 AND r.role_code IN ('SYS_ADMIN','BUSINESS_ADMIN','DUTY_LEADER'))
OR (m.menu_id=2222 AND r.role_code IN ('SYS_ADMIN','BUSINESS_ADMIN','DUTY_LEADER','DUTY_OPERATOR')));
