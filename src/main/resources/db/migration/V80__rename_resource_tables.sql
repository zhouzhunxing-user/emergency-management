-- 统一应急资源模块表名前缀为 emg_resource_*，与值守模块 emg_duty_* 的命名规则保持一致。

RENAME TABLE
    `emg_emergency_org` TO `emg_resource_emergency_org`,
    `emg_emergency_org_link` TO `emg_resource_emergency_org_link`,
    `emg_rescue_team` TO `emg_resource_rescue_team`,
    `emg_rescue_staff` TO `emg_resource_rescue_staff`,
    `emg_staff_cert` TO `emg_resource_staff_cert`,
    `emg_rescue_task` TO `emg_resource_rescue_task`,
    `emg_expert` TO `emg_resource_expert`,
    `emg_transport_company` TO `emg_resource_transport_company`,
    `emg_transport_vehicle` TO `emg_resource_transport_vehicle`,
    `emg_transport_driver` TO `emg_resource_transport_driver`,
    `emg_knowledge_doc` TO `emg_resource_knowledge_doc`,
    `emg_knowledge_version` TO `emg_resource_knowledge_version`;
