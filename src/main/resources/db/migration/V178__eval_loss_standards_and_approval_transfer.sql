-- 1. 为预置灾害损失参考标准补齐默认参考单价（仅填充 unit_amount 为空的记录，不覆盖机构已维护单价）
UPDATE `emg_eval_loss_standard` SET `unit_amount` = 80.00 WHERE `category` = 'CASUALTY' AND `item_name` = '死亡' AND `unit_amount` IS NULL;
UPDATE `emg_eval_loss_standard` SET `unit_amount` = 0.12 WHERE `category` = 'ROAD_PROPERTY' AND `item_name` = '护栏' AND `unit_amount` IS NULL;
UPDATE `emg_eval_loss_standard` SET `unit_amount` = 0.08 WHERE `category` = 'ROAD_PROPERTY' AND `item_name` = '路面' AND `unit_amount` IS NULL;
UPDATE `emg_eval_loss_standard` SET `unit_amount` = 1.50 WHERE `category` = 'VEHICLE' AND `item_name` = '车辆施救与维修' AND `unit_amount` IS NULL;
UPDATE `emg_eval_loss_standard` SET `unit_amount` = 2.00 WHERE `category` = 'TOLL' AND `item_name` = '封闭分流' AND `unit_amount` IS NULL;
UPDATE `emg_eval_loss_standard` SET `unit_amount` = 1.20 WHERE `category` = 'ENVIRONMENT' AND `item_name` = '污染物清理' AND `unit_amount` IS NULL;
UPDATE `emg_eval_loss_standard` SET `unit_amount` = 0.50 WHERE `category` = 'SOCIAL' AND `item_name` = '舆情与公共服务' AND `unit_amount` IS NULL;

-- 2. 补齐转接咨诉（DUTY_TRANSFER）平台默认审批流程与一级审批节点，使审批中心统一纳管
INSERT IGNORE INTO `emg_approval_flow_def`
(`org_id`, `biz_type`, `flow_name`, `module_name`, `enabled`, `allow_withdraw`, `remark`)
VALUES
(0, 'DUTY_TRANSFER', '值班转办交办审批', '应急值守', 1, 1, '值班转接咨诉任务提交后由值班长或授权审批人审核并分派办理');

INSERT INTO `emg_approval_flow_node`
(`flow_id`, `step_no`, `node_name`, `approver_type`, `approver_value`, `pass_opinion_required`, `reject_opinion_required`)
SELECT f.`flow_id`, 1, '转办交办审批', 'PERMISSION', 'emg:duty:transfer:approve', 0, 1
FROM `emg_approval_flow_def` f
WHERE f.`org_id` = 0 AND f.`biz_type` = 'DUTY_TRANSFER'
  AND NOT EXISTS (
      SELECT 1 FROM `emg_approval_flow_node` n WHERE n.`flow_id` = f.`flow_id` AND n.`step_no` = 1
  );
