-- 修复 V172 预置四条省级标准共享模板的 5 个 JSON 字段结构，严格对齐后端 POJO 与前端场景参数定义
-- PlanNode: no / name / duration / owner / output / standard
-- PlanTask: no / task / owner / due / standard
-- PlanResourceRef: name / qty / unit / note
-- PlanStaffRule: role / count / post / note
-- PlanVariable: name / value

UPDATE `emg_plan_template`
SET `nodes_json` = '[{"no":1,"name":"气象预警研判与响应启动","duration":"15分钟","owner":"省级值班指挥长","output":"气象预警分级响应令","standard":"核实气象与路况监测信息，按预警等级15分钟内启动对应应急响应"},{"no":2,"name":"路段封闭与分流管控","duration":"30分钟","owner":"路段监控与路政","output":"收费站管控与主线分流方案","standard":"协同交警实施收费站管控、主线分流与可变情报板预警发布"},{"no":3,"name":"除雪融冰与滞留保障","duration":"120分钟","owner":"养护抢险队伍","output":"除雪融冰作业记录与滞留保障清单","standard":"组织融雪撒布与清障作业，落实服务区及收费站滞留人员保暖补给"},{"no":4,"name":"路况评估与双向反馈解除","duration":"30分钟","owner":"应急指挥中心","output":"路面通行复核结论与解除管制通告","standard":"复核路面通行条件，按双向反馈机制逐步解除管制并归档复盘"}]',
    `tasks_json` = '[{"no":1,"task":"发布恶劣天气分级预警及沿线可变情报板提示","owner":"监控中心","due":"15分钟","standard":"覆盖受影响路段全部收费站与枢纽情报板"},{"no":2,"task":"执行路段封闭、近端分流与远端区域交通诱导","owner":"路政协同交警","due":"30分钟","standard":"分流点警示布控规范，无次生拥堵"},{"no":3,"task":"开展机械除雪融冰与重点桥隧防滑处置","owner":"养护抢险队","due":"120分钟","standard":"满足安全行车摩擦系数要求"}]',
    `resources_json` = '[{"name":"融雪剂","qty":20,"unit":"吨","note":"按降雪等级前置布防"},{"name":"防滑料","qty":30,"unit":"吨","note":"急弯陡坡桥隧口预置"},{"name":"反光锥桶","qty":100,"unit":"个","note":"分流管控点布设"}]',
    `staff_json` = '[{"role":"现场指挥长","count":1,"post":"现场指挥员","note":"具备中级以上应急指挥资格"},{"role":"养护除雪抢险队员","count":8,"post":"抢险队员","note":"特种作业及道路安全培训合格"},{"role":"监控诱导员","count":2,"post":"后台调度员","note":"持有路网调度值守上岗证"}]',
    `variables_json` = '[{"name":"预警等级机制","value":"蓝/黄/橙/红四级联动响应"},{"name":"路段封闭方案","value":"收费站入口限行+主线枢纽分流"},{"name":"区域交通诱导方案","value":"跨路段情报板联动+导航平台同步推送"},{"name":"双向反馈要求","value":"每30分钟上报路面状态与滞留车辆数"}]'
WHERE `template_code` = 'MB-PROV-STD-01' AND `org_id` = 1 AND `deleted` = 0;

UPDATE `emg_plan_template`
SET `nodes_json` = '[{"no":1,"name":"接警核实与先期安全布控","duration":"10分钟","owner":"路段监控与巡查","output":"事故桩号核实单与上游警示布控","standard":"锁定桩号与伤亡情况，上游规范布设警示区防止二次事故"},{"no":2,"name":"开辟救援专用车道与联合施救","duration":"20分钟","owner":"现场指挥与交警医疗","output":"救援专用通道与联勤施救指令","standard":"管控应急车道保障120/消防/清障车辆快速抵近"},{"no":3,"name":"现场勘查清障与路面清理","duration":"60分钟","owner":"清障救援队伍","output":"事故车拖移与路面清理验收单","standard":"拖移事故车辆、清理散落物与油污并修复受损交安设施"},{"no":4,"name":"解除临时管制与信息续报","duration":"15分钟","owner":"应急指挥中心","output":"放行指令与事故闭环续报","standard":"确认路面达标后有序放行，完成事故闭环续报"}]',
    `tasks_json` = '[{"no":1,"task":"上游安全警戒区布设与来车预警引导","owner":"路政巡查队","due":"15分钟","standard":"警示区长度符合高速公路养护安全作业规程"},{"no":2,"task":"开辟事故救援专用车道并对接医疗消防","owner":"现场指挥员","due":"20分钟","standard":"救援通道全程畅通无社会车辆占用"},{"no":3,"task":"事故车辆拖离与路面遗撒清理","owner":"清障救援中队","due":"60分钟","standard":"路面无残留油污与尖锐杂物"}]',
    `resources_json` = '[{"name":"清障救援车","qty":2,"unit":"台","note":"重型及平板清障车联动"},{"name":"反光锥桶","qty":80,"unit":"个","note":"上游渐变段安全布控"},{"name":"吸油毡与急救包","qty":10,"unit":"套","note":"防油污扩散及先期止血救护"}]',
    `staff_json` = '[{"role":"现场指挥员","count":1,"post":"现场指挥员","note":"熟悉一路三方联勤联动机制"},{"role":"清障救援操作员","count":4,"post":"清障操作员","note":"持有清障作业及高危路段安全证"},{"role":"路政安全警戒员","count":2,"post":"抢险队员","note":"交通执法及现场布控培训合格"}]',
    `variables_json` = '[{"name":"事故预案区域","value":"事故点上游2公里至下游500米管控区"},{"name":"事故路段","value":"按实际桩号区间填写"},{"name":"事故专用车道","value":"应急车道全程管控为救援专用通道"},{"name":"临时管制措施","value":"压缩受阻车道、必要时主线间断放行或收费站分流"}]'
WHERE `template_code` = 'MB-PROV-STD-02' AND `org_id` = 1 AND `deleted` = 0;

UPDATE `emg_plan_template`
SET `nodes_json` = '[{"no":1,"name":"施工区险情识别与作业暂停","duration":"10分钟","owner":"施工安全负责人","output":"暂停占道作业指令与人员撤离确认","standard":"发现拥堵溢出或闯入险情时立即暂停占道作业并撤离人员"},{"no":2,"name":"动态调整占道与车道开放方案","duration":"20分钟","owner":"路段路政与养护","output":"临时保通车道开放方案","standard":"压缩非必要占道区域，必要时临时恢复通行车道疏导车流"},{"no":3,"name":"远端诱导分流与防闯入加固","duration":"30分钟","owner":"监控与交通协管","output":"远端缓行提示与防撞加固记录","standard":"联动情报板与导航发布施工缓行提示，增设防撞缓冲设施"},{"no":4,"name":"秩序恢复与施工安全复核","duration":"20分钟","owner":"施工监管单位","output":"施工安全复核合格单","standard":"拥堵消散并复核安全布控达标后方可恢复作业"}]',
    `tasks_json` = '[{"no":1,"task":"核查施工控制区标志标牌及防撞设施完整性","owner":"施工安全员","due":"15分钟","standard":"警告区、上游过渡区、缓冲区长度全部达标"},{"no":2,"task":"执行应急撤场或临时借道保通措施","owner":"养护施工队","due":"30分钟","standard":"20分钟内具备恢复至少1条机动车道通行能力"}]',
    `resources_json` = '[{"name":"防撞缓冲车","qty":1,"unit":"台","note":"作业区上游防闯入保护"},{"name":"移动 LED 导向屏","qty":2,"unit":"套","note":"提前500米变道诱导"},{"name":"反光水马与锥桶","qty":120,"unit":"个","note":"物理隔离施工区"}]',
    `staff_json` = '[{"role":"施工安全指挥员","count":1,"post":"现场指挥员","note":"持有公路水运施工安全员证"},{"role":"现场交通引导员","count":4,"post":"抢险队员","note":"占道作业安全交底合格"}]',
    `variables_json` = '[{"name":"施工路段","value":"按涉路施工许可桩号范围填写"},{"name":"施工影响范围","value":"作业区上游3公里缓行影响带"},{"name":"公路占用与车道关闭方案","value":"单幅封闭行车道、保留超车道通行，高峰期暂停占道"}]'
WHERE `template_code` = 'MB-PROV-STD-03' AND `org_id` = 1 AND `deleted` = 0;

UPDATE `emg_plan_template`
SET `nodes_json` = '[{"no":1,"name":"流量监测预警与分级前置备勤","duration":"15分钟","owner":"路网监测中心","output":"路网饱和度预警与专班备勤表","standard":"实时监测收费站与主线饱和度，达到阈值立即激活保畅专班"},{"no":2,"name":"收费站潮汐车道与外围分流","duration":"20分钟","owner":"收费运营与交警","output":"潮汐车道开启与外围分流指令","standard":"开启复式发卡/潮汐通道，实施外围干线分流与近端限流"},{"no":3,"name":"封闭路段管控与周边交通干预","duration":"30分钟","owner":"现场联合指挥部","output":"封闭管制布控与接驳引导方案","standard":"按活动安保要求实施临时封闭路段管制与摆渡接驳引导"},{"no":4,"name":"散场高峰疏导与常态恢复","duration":"45分钟","owner":"应急指挥中心","output":"散场疏导记录与常态恢复通告","standard":"动态放行散场车流，路网恢复自由流后解除临时干预措施"}]',
    `tasks_json` = '[{"no":1,"task":"开启收费站全部应急复式车道并增派疏导员","owner":"收费站保畅组","due":"15分钟","standard":"站口排队长度控制在安全阈值以内"},{"no":2,"task":"落实活动封闭路段警戒与周边替代路线诱导","owner":"路政协同交警","due":"20分钟","standard":"沿线指示清晰，无车辆误入封闭区"}]',
    `resources_json` = '[{"name":"移动便携式收费终端","qty":4,"unit":"套","note":"收费广场复式放行"},{"name":"扩音引导及反光背心","qty":20,"unit":"套","note":"现场客流车流疏导"},{"name":"临时绕行提示牌","qty":16,"unit":"块","note":"关键交叉口与枢纽前置摆放"}]',
    `staff_json` = '[{"role":"保畅联合指挥长","count":1,"post":"现场指挥员","note":"熟悉区域路网协同调度"},{"role":"现场交通疏导员","count":6,"post":"抢险队员","note":"大客流疏导与应急处置培训合格"},{"role":"清障前置备勤员","count":2,"post":"清障操作员","note":"主线快处快撤驻点值守"}]',
    `variables_json` = '[{"name":"大型活动区域","value":"活动核心场馆及周边5公里路网"},{"name":"影响范围","value":"关联高速收费站、连接线及周边主干道"},{"name":"封闭路段","value":"按公安交管通告明确的管制路段填写"},{"name":"周边临时交通干预措施","value":"外围远端分流、潮汐车道开启、货车限时绕行"}]'
WHERE `template_code` = 'MB-PROV-STD-04' AND `org_id` = 1 AND `deleted` = 0;
