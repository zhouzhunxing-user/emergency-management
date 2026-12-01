-- 演示数据修正：两条已签字交接单的交班人与接班人相同，不符合“交接双方不能同一人”的规则。
UPDATE `emg_duty_handover` h
    JOIN `sys_user` u ON u.`username` = 'prov_leader02'
SET h.`incoming_leader_id` = u.`user_id`,
    h.`incoming_leader_name` = u.`nick_name`
WHERE h.`handover_no` IN ('JJ-20261130-001', 'JJ-20261130-002')
  AND h.`outgoing_leader_id` = h.`incoming_leader_id`;
