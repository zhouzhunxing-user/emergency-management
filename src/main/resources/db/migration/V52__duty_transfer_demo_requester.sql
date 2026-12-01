UPDATE emg_duty_transfer_task t
JOIN (
  SELECT task.task_id, MIN(u.user_id) AS creator_id
  FROM emg_duty_transfer_task task
  JOIN sys_user u ON u.org_id = task.org_id AND u.user_id <> task.assignee_id
    AND u.deleted = 0 AND u.status = 1
  JOIN sys_user_role ur ON ur.user_id = u.user_id
  JOIN sys_role r ON r.role_id = ur.role_id AND r.deleted = 0 AND r.status = 1
    AND r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER')
  JOIN sys_role_menu rm ON rm.role_id = r.role_id
  JOIN sys_menu m ON m.menu_id = rm.menu_id AND m.deleted = 0 AND m.status = 1
    AND m.perms IN ('emg:duty:transfer:dispatch', 'emg:duty:transfer:approve')
  WHERE task.task_no LIKE 'ZB-DEMO-%' AND task.status = 'PENDING_APPROVAL'
  GROUP BY task.task_id
  HAVING COUNT(DISTINCT m.perms) = 2
) requester ON requester.task_id = t.task_id
SET t.create_by = requester.creator_id,
    t.update_by = requester.creator_id,
    t.update_time = NOW()
WHERE t.task_no LIKE 'ZB-DEMO-%' AND t.status = 'PENDING_APPROVAL';
