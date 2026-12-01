-- 交接项增加来源对象ID：已到时未执行的巡查任务进交接单时记任务ID（台账记录仍用 record_id）。
ALTER TABLE `emg_duty_handover_item`
    ADD COLUMN `source_ref_id` bigint DEFAULT NULL COMMENT '来源对象ID：待办巡查为巡查任务ID' AFTER `record_id`;
