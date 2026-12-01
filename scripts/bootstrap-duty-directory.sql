-- Optional test fixtures: run in the target development database after V50.
-- Source keys use the existing employees' external numbers, not a generated account ID.
INSERT INTO emg_duty_contact
    (org_id, owner_id, display_name, phone, category, remark, data_source, source_key, create_by, update_by)
SELECT owner.org_id, owner.user_id, peer.nick_name, peer.phone, '值守联络',
       '初始化联络样本；企业通讯录更新不会修改个人保存的号码。',
       'DEMO', CONCAT('DIRECTORY:PEER:', peer.external_employee_no), owner.user_id, owner.user_id
FROM sys_user owner
JOIN (
    SELECT user_id, org_id, nick_name, phone, external_employee_no,
           ROW_NUMBER() OVER (PARTITION BY org_id ORDER BY user_id) AS position_no
    FROM sys_user
    WHERE deleted = 0 AND status = 1 AND phone REGEXP '^[0-9]{7,25}$'
      AND external_employee_no IS NOT NULL AND external_employee_no <> ''
) peer ON peer.org_id = owner.org_id AND peer.user_id <> owner.user_id AND peer.position_no <= 2
WHERE owner.deleted = 0 AND owner.status = 1
  AND owner.external_employee_no IS NOT NULL AND owner.external_employee_no <> ''
  AND EXISTS (SELECT 1 FROM sys_user_role ur JOIN sys_role r ON r.role_id = ur.role_id
              WHERE ur.user_id = owner.user_id AND r.deleted = 0 AND r.status = 1
                AND r.role_code IN ('BUSINESS_ADMIN', 'DUTY_LEADER'))
ON DUPLICATE KEY UPDATE contact_id = emg_duty_contact.contact_id;
