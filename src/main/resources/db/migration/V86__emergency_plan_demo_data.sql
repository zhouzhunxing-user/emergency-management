-- 6.2.3 应急预案演示数据：参考文件、模板、预案、事件、方案、案例与演练。

-- ------------------------------------------------------------------ 参考文件
INSERT INTO `emg_plan_basis_doc` (`org_id`, `title`, `category`, `issuer`, `doc_no`, `doc_version`, `issued_at`, `status`, `summary`, `file_name`) VALUES
(1, '河北省交通运输突发事件总体应急预案（指导稿）', '总体预案参考', '河北省交通运输厅', '冀交应急〔2026〕12 号', '2026 修订', '2026-03-18', 'CURRENT',
 '明确省域交通运输突发事件的组织体系、响应分级、信息报告和协同机制，作为各分公司编制预案的框架依据。', '河北省交通运输突发事件总体应急预案（指导稿）.pdf'),
(1, '关于加强公路应急预案体系建设的指导意见', '指导意见', '河北省交通运输厅', '冀交应急〔2026〕25 号', 'V1.0', '2026-06-10', 'CURRENT',
 '要求各路段管理单位结合地域风险完善专项预案和现场处置方案，强化模板化、数字化和演练评估。', '关于加强公路应急预案体系建设的指导意见.pdf'),
(2, '交投集团应急预案编制与演练管理办法', '管理办法', '河北交通投资集团', '冀交投安〔2026〕8 号', 'V2.0', '2026-02-20', 'CURRENT',
 '规范所属单位预案编制、审核、发布、备案和演练管理，明确预案修订周期。', '交投集团应急预案编制与演练管理办法.pdf'),
(3, '高速集团应急值守与预案联动工作指引', '工作指引', '河北高速公路集团', '冀高集安〔2026〕6 号', 'V1.2', '2026-04-08', 'CURRENT',
 '明确值守事件与预案匹配、处置方案生成和协同指挥调度的衔接要求。', '高速集团应急值守与预案联动工作指引.pdf');

-- ------------------------------------------------------------------ 预案模板（京石公司）
INSERT INTO `emg_plan_template`
(`org_id`, `template_code`, `template_name`, `category`, `event_type`, `levels`, `impacts`, `impact_scope`, `roads`, `direction`,
 `region`, `env_factors`, `keywords`, `version`, `status`, `effective_date`, `usage_count`, `owner_name`, `description`,
 `nodes_json`, `tasks_json`, `resources_json`, `staff_json`, `variables_json`) VALUES
(4, 'MB-JS-2026-01', '京石公司恶劣天气（雾）专项预案模板', '专项预案', '恶劣天气', 'Ⅱ级,Ⅲ级,Ⅳ级', '严重,较严重,一般', '路段级',
 'G4 京港澳高速 K45—K230', '双向', '保定段', '大雾,冰雪,暴雨,大风', '雾,能见度,保畅,管制', 'V2.1', 'PUBLISHED', '2026-11-01', 3, '刘洋',
 '适用于京石段雾、冰雪、暴雨等恶劣天气下的巡查、管制、除雪融冰和恢复通行。',
 '[{"no":1,"name":"接收气象预警与路网监测","duration":"0—10 分钟","owner":"应急值守室","output":"预警确认单","standard":"核对预警等级、影响路段和能见度"},{"no":2,"name":"会商研判与响应分级","duration":"10—20 分钟","owner":"值班长 / 养护部","output":"响应指令","standard":"确定响应级别、管制范围和作业力量"},{"no":3,"name":"路段巡查与交通管制","duration":"20—40 分钟","owner":"养护工区 / 高速交警","output":"管制方案","standard":"按能见度实施限速、间断放行或封闭"},{"no":4,"name":"除雪融冰 / 雾天诱导","duration":"40—120 分钟","owner":"养护作业队","output":"作业记录","standard":"按路段循环作业并回传现场情况"},{"no":5,"name":"恢复通行与信息发布","duration":"120—180 分钟","owner":"调度中心","output":"恢复报告","standard":"确认通行条件后发布恢复信息"}]',
 '[{"no":1,"task":"路段巡查","owner":"养护工区","due":"30 分钟内","standard":"每 1 小时回传能见度与路况"},{"no":2,"task":"交通管制","owner":"高速交警 / 路政","due":"40 分钟内","standard":"按能见度落实限速、间断放行或封闭"},{"no":3,"task":"物资调拨","owner":"仓库管理员","due":"60 分钟内","standard":"融雪剂、锥桶、照明设备到场"},{"no":4,"task":"信息发布","owner":"调度中心","due":"15 分钟内","standard":"通过可变情报板、导航和媒体发布"}]',
 '[{"name":"环保融雪剂","qty":30,"unit":"袋","note":"按路段消耗补充"},{"name":"反光锥桶","qty":120,"unit":"个","note":"管制点布设"},{"name":"移动照明灯","qty":2,"unit":"台","note":"夜间或低能见度作业"}]',
 '[{"role":"养护人员","count":5,"post":"抢险队员","note":"京石公司养护工区抢险队"},{"role":"调度人员","count":1,"post":"现场指挥员","note":"调度中心"},{"role":"医疗人员","count":1,"post":"急救医生","note":"伤员先期处置"}]',
 '[{"name":"适用路段","value":"G4 K45—K230"},{"name":"能见度阈值","value":"200 米 / 100 米 / 50 米"}]'),
(4, 'MB-JS-2026-02', '京石公司交通事故现场处置模板', '现场处置方案', '交通事故', 'Ⅱ级,Ⅲ级,Ⅳ级', '严重,较严重', '路段级',
 'G4 京港澳高速 K45—K230', '双向', '保定段', '晴,雨,雾,夜间', '追尾,侧翻,占道,清障', 'V1.6', 'PUBLISHED', '2026-09-01', 2, '王志强',
 '适用于京石段交通事故的现场警戒、伤员救治、清障和恢复通行。',
 '[{"no":1,"name":"接警核实与位置定位","duration":"0—5 分钟","owner":"应急值守室","output":"事件确认单","standard":"核实事故位置、车型、伤亡和占道情况"},{"no":2,"name":"现场警戒与交通疏导","duration":"5—20 分钟","owner":"养护工区 / 高速交警","output":"现场布置记录","standard":"设置警戒区，发布后方诱导信息"},{"no":3,"name":"伤员救治与车辆清障","duration":"20—60 分钟","owner":"医疗急救 / 清障队","output":"救援记录","standard":"先救人后清障，防止二次事故"},{"no":4,"name":"路产核查与现场清理","duration":"60—120 分钟","owner":"路产中队 / 养护","output":"路产损失单","standard":"完成路产取证、油污和散落物清理"},{"no":5,"name":"恢复通行与信息发布","duration":"120—180 分钟","owner":"调度中心","output":"恢复报告","standard":"确认路面条件后恢复通行"}]',
 '[{"no":1,"task":"现场警戒","owner":"养护工区 / 高速交警","due":"20 分钟内","standard":"设置警戒区并完成后方诱导"},{"no":2,"task":"医疗救援","owner":"急救中心","due":"30 分钟内","standard":"伤员检伤分类并转运"},{"no":3,"task":"车辆清障","owner":"清障救援队","due":"60 分钟内","standard":"按车型调用清障设备"},{"no":4,"task":"路产核查","owner":"路产中队","due":"120 分钟内","standard":"完成现场取证和损失登记"}]',
 '[{"name":"反光锥桶","qty":80,"unit":"个","note":"现场警戒"},{"name":"医用急救包","qty":5,"unit":"套","note":"先期急救"},{"name":"移动照明灯","qty":2,"unit":"台","note":"夜间处置"}]',
 '[{"role":"养护人员","count":4,"post":"抢险队员","note":"现场警戒与清理"},{"role":"清障人员","count":1,"post":"抢险队员","note":"清障救援队"},{"role":"医疗人员","count":1,"post":"急救医生","note":"伤员先期处置"}]',
 '[{"name":"适用路段","value":"G4 K45—K230"},{"name":"清障响应时限","value":"60 分钟"}]'),
(4, 'MB-JS-2026-03', '京石公司收费站拥堵现场处置模板', '现场处置方案', '交通拥堵', 'Ⅲ级,Ⅳ级', '较严重,一般', '点位级',
 '定州收费站', '出入口', '定州', '节假日,高峰,恶劣天气', '拥堵,排队,分流,车道', 'V1.2', 'PUBLISHED', '2026-06-01', 1, '周雪',
 '适用于定州收费站及相邻匝道拥堵的车道疏导、分流和原因处置。',
 '[{"no":1,"name":"拥堵告警接收","duration":"0—5 分钟","owner":"应急值守室","output":"拥堵确认单","standard":"确认拥堵位置、长度和原因"},{"no":2,"name":"原因核查与分级","duration":"5—15 分钟","owner":"收费站 / 调度中心","output":"核查记录","standard":"区分流量、事故、管制或设施原因"},{"no":3,"name":"现场疏导与分流","duration":"15—40 分钟","owner":"收费站 / 高速交警","output":"疏导方案","standard":"开启备用车道，发布诱导信息"},{"no":4,"name":"综合处置","duration":"40—90 分钟","owner":"养护 / 救援 / 机电","output":"处置记录","standard":"快速处置事故、故障或设施异常"},{"no":5,"name":"恢复与复盘","duration":"90 分钟以后","owner":"调度中心","output":"复盘记录","standard":"车流恢复后总结拥堵原因"}]',
 '[{"no":1,"task":"拥堵核查","owner":"收费站 / 调度中心","due":"15 分钟内","standard":"确认原因和排队长度"},{"no":2,"task":"车道疏导","owner":"收费站","due":"15 分钟内","standard":"开启备用车道并增派人员"},{"no":3,"task":"分流诱导","owner":"高速交警 / 调度中心","due":"30 分钟内","standard":"发布诱导信息并组织分流"},{"no":4,"task":"原因处置","owner":"养护 / 救援 / 机电","due":"60 分钟内","standard":"快速排除事故或设施故障"}]',
 '[{"name":"反光锥桶","qty":40,"unit":"个","note":"匝道分流"},{"name":"移动照明灯","qty":1,"unit":"台","note":"夜间疏导"}]',
 '[{"role":"收费人员","count":1,"post":"现场指挥员","note":"开启备用车道"},{"role":"路政人员","count":1,"post":"现场指挥员","note":"现场疏导"}]',
 '[{"name":"适用站点","value":"定州收费站"},{"name":"排队长度阈值","value":"500 米"}]'),
(4, 'MB-JS-2026-04', '京石公司道路施工养护现场处置模板', '现场处置方案', '施工养护', 'Ⅲ级,Ⅳ级', '较严重,一般', '点位级',
 'G4 京港澳高速 K45—K230', '单幅', '保定段', '夜间,占道,封闭', '施工,养护,占道,封闭', 'V0.9', 'DRAFT', NULL, 0, '周雪',
 '适用于京石段施工养护作业期间的现场布控、交通疏导和异常处置。',
 '[{"no":1,"name":"施工报备核实","duration":"0—10 分钟","owner":"养护部","output":"施工确认单","standard":"核对施工计划、占道范围和许可"},{"no":2,"name":"现场安全布控","duration":"10—30 分钟","owner":"养护工区 / 施工单位","output":"布控记录","standard":"按规范设置警示、锥桶和缓冲区"},{"no":3,"name":"交通疏导","duration":"30—60 分钟","owner":"高速交警 / 路政","output":"疏导方案","standard":"高峰时段加强疏导或暂停占道"},{"no":4,"name":"突发事件处置","duration":"即时","owner":"现场负责人 / 应急队伍","output":"处置记录","standard":"人员伤害、设施损坏等异常立即上报"},{"no":5,"name":"恢复与总结","duration":"完工后","owner":"养护部","output":"总结报告","standard":"恢复道路，复盘施工安全管理"}]',
 '[{"no":1,"task":"现场布控","owner":"养护工区 / 施工单位","due":"30 分钟内","standard":"按规范设置警示和缓冲区"},{"no":2,"task":"交通疏导","owner":"高速交警 / 路政","due":"60 分钟内","standard":"高峰时段加强疏导"},{"no":3,"task":"异常处置","owner":"现场负责人","due":"即时","standard":"人员伤害或设施损坏立即上报"},{"no":4,"task":"恢复确认","owner":"养护部","due":"完工后","standard":"清理现场并恢复通行"}]',
 '[{"name":"反光锥桶","qty":60,"unit":"个","note":"施工布控"},{"name":"移动照明灯","qty":2,"unit":"台","note":"夜间作业"}]',
 '[{"role":"施工人员","count":2,"post":"抢险队员","note":"现场布控"},{"role":"养护人员","count":1,"post":"抢险队员","note":"现场监管"}]',
 '[{"name":"占道方式","value":"封闭车道 / 单幅封闭"}]');

-- ------------------------------------------------------------------ 预案模板（石安公司）
INSERT INTO `emg_plan_template`
(`org_id`, `template_code`, `template_name`, `category`, `event_type`, `levels`, `impacts`, `impact_scope`, `roads`, `direction`,
 `region`, `env_factors`, `keywords`, `version`, `status`, `effective_date`, `usage_count`, `owner_name`, `description`,
 `nodes_json`, `tasks_json`, `resources_json`, `staff_json`, `variables_json`) VALUES
(5, 'MB-SA-2026-01', '石安公司隧道事故专项预案模板', '专项预案', '隧道事故', 'Ⅰ级,Ⅱ级,Ⅲ级', '严重,较严重', '点位级',
 'G4 京港澳高速 K320—K380（石安段）', '双向', '邯郸段', '火灾,交通事故,停电', '隧道,火灾,排烟,疏散', 'V2.0', 'PUBLISHED', '2026-10-01', 3, '孙志刚',
 '适用于石安段隧道火灾、交通事故和停电等突发事件的排烟、疏散和救援。',
 '[{"no":1,"name":"接警与隧道定位","duration":"0—5 分钟","owner":"隧道监控中心","output":"事件确认单","standard":"确认隧道名称、桩号、事故类型"},{"no":2,"name":"交通管制与入口封闭","duration":"5—10 分钟","owner":"高速交警 / 隧道管理站","output":"管制指令","standard":"封闭事故方向入口，组织后方分流"},{"no":3,"name":"排烟通风与人员疏散","duration":"10—30 分钟","owner":"隧道管理站 / 消防","output":"疏散记录","standard":"启动排烟风机，按逃生通道疏散"},{"no":4,"name":"消防救援与伤员救治","duration":"30—90 分钟","owner":"消防救援 / 医疗急救","output":"救援记录","standard":"控制火源，搜救被困人员"},{"no":5,"name":"现场清理与恢复通行","duration":"90—180 分钟","owner":"养护 / 机电维护","output":"恢复报告","standard":"检测隧道结构、机电和通风设备"}]',
 '[{"no":1,"task":"入口封闭","owner":"隧道管理站 / 高速交警","due":"10 分钟内","standard":"封闭事故方向入口并分流"},{"no":2,"task":"排烟通风","owner":"机电维护","due":"10 分钟内","standard":"启动排烟风机和应急照明"},{"no":3,"task":"人员疏散","owner":"隧道管理站","due":"15 分钟内","standard":"引导人员经逃生通道撤离"},{"no":4,"task":"消防救援","owner":"消防救援","due":"30 分钟内","standard":"控制火源并搜救被困人员"}]',
 '[{"name":"防护服","qty":10,"unit":"套","note":"进入隧道救援"},{"name":"移动抽水泵","qty":2,"unit":"台","note":"消防补水"},{"name":"反光锥桶","qty":60,"unit":"个","note":"入口管制"}]',
 '[{"role":"隧道救援人员","count":2,"post":"抢险队员","note":"石安隧道救援队"},{"role":"机电人员","count":1,"post":"现场指挥员","note":"排烟与照明"},{"role":"医疗人员","count":1,"post":"急救医生","note":"伤员救治"}]',
 '[{"name":"适用隧道","value":"石安段隧道群"},{"name":"排烟启动时限","value":"10 分钟"}]'),
(5, 'MB-SA-2026-02', '石安公司防汛现场处置模板', '现场处置方案', '水毁灾害', 'Ⅱ级,Ⅲ级', '严重,较严重', '区域级',
 'G4 京港澳高速 K320—K380（石安段）', '双向', '邯郸段', '暴雨,积水,边坡', '积水,排水,边坡,水毁', 'V1.1', 'PUBLISHED', '2026-07-20', 1, '张伟',
 '适用于石安段暴雨积水、边坡冲刷等水毁灾害的先期处置。',
 '[{"no":1,"name":"接收暴雨预警与告警","duration":"0—10 分钟","owner":"应急值守室","output":"预警确认单","standard":"核对雨情、积水和边坡监测告警"},{"no":2,"name":"积水点与边坡排查","duration":"10—30 分钟","owner":"养护工区","output":"排查记录","standard":"锁定积水点、边坡和桥涵风险点"},{"no":3,"name":"排水抢险与边坡处置","duration":"30—120 分钟","owner":"养护作业队","output":"抢险记录","standard":"布设泵机、清理边沟、临时支护"},{"no":4,"name":"交通管制与绕行","duration":"30—120 分钟","owner":"高速交警 / 路政","output":"管制方案","standard":"积水深度超限时封闭并组织绕行"},{"no":5,"name":"恢复通行与评估","duration":"120 分钟以后","owner":"养护部 / 调度中心","output":"恢复报告","standard":"确认排水和结构安全后恢复"}]',
 '[{"no":1,"task":"积水排查","owner":"养护工区","due":"30 分钟内","standard":"锁定积水点和边坡风险"},{"no":2,"task":"排水抢险","owner":"养护作业队","due":"60 分钟内","standard":"泵机、沙袋和边沟清理到位"},{"no":3,"task":"交通管制","owner":"高速交警 / 路政","due":"40 分钟内","standard":"积水超限时封闭并绕行"},{"no":4,"task":"结构复核","owner":"养护部","due":"120 分钟内","standard":"复核路基、边坡和桥涵"}]',
 '[{"name":"移动抽水泵","qty":2,"unit":"台","note":"积水抽排"},{"name":"反光锥桶","qty":40,"unit":"个","note":"积水点管制"}]',
 '[{"role":"养护人员","count":2,"post":"抢险队员","note":"排水抢险"},{"role":"路政人员","count":1,"post":"现场指挥员","note":"交通管制"}]',
 '[{"name":"积水深度阈值","value":"20 厘米 / 30 厘米"}]'),
(5, 'MB-SA-2026-03', '石安公司交通事故现场处置模板', '现场处置方案', '交通事故', 'Ⅱ级,Ⅲ级,Ⅳ级', '严重,较严重,一般', '路段级',
 'G4 京港澳高速 K320—K380（石安段）', '双向', '邯郸段', '晴,雨,雾,夜间', '追尾,侧翻,占道,清障', 'V1.2', 'PUBLISHED', '2026-09-10', 2, '孙志刚',
 '适用于石安段交通事故的现场警戒、伤员救治、清障和恢复通行。',
 '[{"no":1,"name":"接警核实与位置定位","duration":"0—5 分钟","owner":"应急值守室","output":"事件确认单","standard":"核实事故位置、车型、伤亡和占道情况"},{"no":2,"name":"现场警戒与交通疏导","duration":"5—20 分钟","owner":"养护工区 / 高速交警","output":"现场布置记录","standard":"设置警戒区，发布后方诱导信息"},{"no":3,"name":"伤员救治与车辆清障","duration":"20—60 分钟","owner":"医疗急救 / 清障队","output":"救援记录","standard":"先救人后清障，防止二次事故"},{"no":4,"name":"路产核查与现场清理","duration":"60—120 分钟","owner":"路产中队 / 养护","output":"路产损失单","standard":"完成路产取证、油污和散落物清理"},{"no":5,"name":"恢复通行与信息发布","duration":"120—180 分钟","owner":"调度中心","output":"恢复报告","standard":"确认路面条件后恢复通行"}]',
 '[{"no":1,"task":"现场警戒","owner":"养护工区 / 高速交警","due":"20 分钟内","standard":"设置警戒区并完成后方诱导"},{"no":2,"task":"医疗救援","owner":"急救中心","due":"30 分钟内","standard":"伤员检伤分类并转运"},{"no":3,"task":"车辆清障","owner":"清障救援队","due":"60 分钟内","standard":"按车型调用清障设备"},{"no":4,"task":"路产核查","owner":"路产中队","due":"120 分钟内","standard":"完成现场取证和损失登记"}]',
 '[{"name":"反光锥桶","qty":80,"unit":"个","note":"现场警戒"},{"name":"医用急救包","qty":2,"unit":"套","note":"先期急救"},{"name":"移动照明灯","qty":2,"unit":"台","note":"夜间处置"}]',
 '[{"role":"养护人员","count":2,"post":"抢险队员","note":"现场警戒与清理"},{"role":"医疗人员","count":1,"post":"急救医生","note":"伤员先期处置"}]',
 '[{"name":"清障响应时限","value":"60 分钟"}]'),
(5, 'MB-SA-2026-04', '石安公司危险货物运输事故现场处置模板', '现场处置方案', '危险货物运输', 'Ⅰ级,Ⅱ级,Ⅲ级', '严重', '路段级',
 'G4 京港澳高速 K320—K380（石安段）', '双向', '邯郸段', '泄漏,火灾,有毒气体', '危化品,泄漏,疏散,环境监测', 'V1.0', 'PUBLISHED', '2026-08-01', 0, '张伟',
 '适用于石安段危险货物运输车辆泄漏、起火等事故的先期警戒和处置。',
 '[{"no":1,"name":"接警核实与危化识别","duration":"0—5 分钟","owner":"应急值守室","output":"事件确认单","standard":"确认货物名称、数量和泄漏情况"},{"no":2,"name":"现场警戒与人员疏散","duration":"5—20 分钟","owner":"高速交警 / 路政","output":"警戒疏散记录","standard":"设置大范围警戒，疏散下风向人员"},{"no":3,"name":"危化处置","duration":"20—90 分钟","owner":"危化救援队 / 消防","output":"处置记录","standard":"按货物特性实施堵漏、稀释或转移"},{"no":4,"name":"环境监测","duration":"30—120 分钟","owner":"生态环境部门","output":"监测报告","standard":"监测空气、土壤和水体"},{"no":5,"name":"清理与恢复通行","duration":"90 分钟以后","owner":"专业队伍 / 养护","output":"恢复报告","standard":"确认无残留风险后恢复"}]',
 '[{"no":1,"task":"警戒疏散","owner":"高速交警 / 路政","due":"20 分钟内","standard":"设置警戒并疏散下风向人员"},{"no":2,"task":"危化处置","owner":"危化救援队","due":"90 分钟内","standard":"按货物特性堵漏或转移"},{"no":3,"task":"环境监测","owner":"生态环境部门","due":"120 分钟内","standard":"监测空气、土壤和水体"},{"no":4,"task":"清理恢复","owner":"专业队伍 / 养护","due":"90 分钟以后","standard":"确认无残留后恢复通行"}]',
 '[{"name":"防护服","qty":10,"unit":"套","note":"进入警戒区"},{"name":"反光锥桶","qty":60,"unit":"个","note":"警戒区布设"}]',
 '[{"role":"危化救援人员","count":2,"post":"抢险队员","note":"专业救援队"},{"role":"医疗人员","count":1,"post":"急救医生","note":"现场急救"}]',
 '[{"name":"警戒半径","value":"按货物特性确定"}]');

-- ------------------------------------------------------------------ 预案（京石公司）
INSERT INTO `emg_plan_doc`
(`org_id`, `plan_code`, `plan_name`, `category`, `event_type`, `levels`, `impacts`, `impact_scope`, `roads`, `direction`, `region`,
 `env_factors`, `keywords`, `basis_doc_ids`, `version`, `status`, `effective_date`, `review_due_date`, `owner_name`, `owner_id`,
 `description`, `source`, `publish_by`, `publish_time`, `nodes_json`, `tasks_json`, `resources_json`, `staff_json`) VALUES
(4, 'YA-JS-2026-001', '京石公司突发事件总体应急预案', '总体预案', '综合', 'Ⅰ级,Ⅱ级,Ⅲ级,Ⅳ级', '严重,较严重,一般', '全公司',
 '京石公司管辖全线', '双向', '全公司', '综合', '总体,组织体系,响应分级', '1,3', 'V3.0', 'PUBLISHED', '2026-01-01', '2027-01-01', '刘洋', 110,
 '京石公司应急组织体系、响应分级、指挥协同和恢复评估的总体框架。', 'MANUAL', '刘洋', '2026-10-20 09:00:00',
 '[{"no":1,"name":"接警与信息报告","duration":"0—10 分钟","owner":"应急值守室","output":"事件信息单","standard":"核实事件要素并按程序上报"},{"no":2,"name":"响应分级与指挥启动","duration":"10—30 分钟","owner":"应急领导小组","output":"响应指令","standard":"确定响应级别并启动指挥体系"},{"no":3,"name":"力量调度与协同处置","duration":"30—120 分钟","owner":"各专项工作组","output":"处置记录","standard":"按专项预案调度队伍、物资与运力"},{"no":4,"name":"信息发布与舆情应对","duration":"全过程","owner":"综合协调组","output":"发布记录","standard":"统一口径，按权限发布信息"},{"no":5,"name":"恢复与调查评估","duration":"处置结束后","owner":"应急领导小组","output":"评估报告","standard":"恢复常态并开展复盘评估"}]',
 '[{"no":1,"task":"信息汇总","owner":"应急值守室","due":"10 分钟内","standard":"形成事件信息单并上报"},{"no":2,"task":"响应启动","owner":"应急领导小组","due":"30 分钟内","standard":"明确响应级别与指挥人员"},{"no":3,"task":"力量调度","owner":"各专项工作组","due":"60 分钟内","standard":"队伍、物资、运力到位"},{"no":4,"task":"复盘评估","owner":"应急领导小组","due":"处置结束后","standard":"形成评估报告"}]',
 '[]', '[]'),
(4, 'YA-JS-2026-002', '京石公司恶劣天气专项应急预案', '专项预案', '恶劣天气', 'Ⅱ级,Ⅲ级,Ⅳ级', '严重,较严重,一般', '路段级',
 'G4 京港澳高速 K45—K230', '双向', '保定段', '大雾,冰雪,暴雨,大风', '雾,能见度,保畅,管制', '1,2', 'V2.1', 'PUBLISHED', '2026-11-01', '2027-11-01', '刘洋', 110,
 '京石段恶劣天气下的巡查、交通管制、除雪融冰和恢复通行。', 'TEMPLATE', '刘洋', '2026-10-28 10:00:00',
 (SELECT `nodes_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-JS-2026-01'),
 (SELECT `tasks_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-JS-2026-01'),
 (SELECT `resources_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-JS-2026-01'),
 (SELECT `staff_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-JS-2026-01')),
(4, 'YA-JS-2026-003', '京石公司交通事故专项应急预案', '专项预案', '交通事故', 'Ⅱ级,Ⅲ级,Ⅳ级', '严重,较严重', '路段级',
 'G4 京港澳高速 K45—K230', '双向', '保定段', '晴,雨,雾,夜间', '追尾,侧翻,占道,清障', '1,2', 'V1.6', 'PUBLISHED', '2026-09-01', '2027-09-01', '王志强', 110,
 '京石段交通事故现场警戒、伤员救治、清障和恢复通行。', 'TEMPLATE', '王志强', '2026-10-20 14:00:00',
 (SELECT `nodes_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-JS-2026-02'),
 (SELECT `tasks_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-JS-2026-02'),
 (SELECT `resources_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-JS-2026-02'),
 (SELECT `staff_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-JS-2026-02'));

INSERT INTO `emg_plan_doc`
(`org_id`, `plan_code`, `plan_name`, `category`, `event_type`, `levels`, `impacts`, `impact_scope`, `roads`, `direction`, `region`,
 `env_factors`, `keywords`, `template_id`, `version`, `status`, `owner_name`, `owner_id`, `description`, `source`,
 `nodes_json`, `tasks_json`, `resources_json`, `staff_json`) VALUES
(4, 'YA-JS-2026-004', '京石公司除雪保畅专项应急预案', '专项预案', '恶劣天气', 'Ⅱ级,Ⅲ级', '严重,较严重', '路段级',
 'G4 京港澳高速 K45—K230', '双向', '保定段', '冰雪,低温,寒潮', '降雪,结冰,除雪,融冰',
 (SELECT `template_id` FROM `emg_plan_template` WHERE `template_code` = 'MB-JS-2026-01'),
 'V1.5', 'PENDING', '刘洋', 110, '京石段降雪、结冰和寒潮天气的除雪融冰与保畅组织。', 'TEMPLATE',
 (SELECT `nodes_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-JS-2026-01'),
 (SELECT `tasks_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-JS-2026-01'),
 (SELECT `resources_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-JS-2026-01'),
 (SELECT `staff_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-JS-2026-01')),
(4, 'YA-JS-2026-005', '京石公司收费站拥堵现场处置方案', '现场处置方案', '交通拥堵', 'Ⅲ级,Ⅳ级', '较严重,一般', '点位级',
 '定州收费站', '出入口', '定州', '节假日,高峰', '拥堵,排队,分流', NULL, 'V1.2', 'DRAFT', '周雪', 110,
 '定州收费站及相邻匝道拥堵的车道疏导、分流和原因处置。', 'TEMPLATE',
 (SELECT `nodes_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-JS-2026-03'),
 (SELECT `tasks_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-JS-2026-03'),
 (SELECT `resources_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-JS-2026-03'),
 (SELECT `staff_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-JS-2026-03'));

-- ------------------------------------------------------------------ 预案（石安公司）
INSERT INTO `emg_plan_doc`
(`org_id`, `plan_code`, `plan_name`, `category`, `event_type`, `levels`, `impacts`, `impact_scope`, `roads`, `direction`, `region`,
 `env_factors`, `keywords`, `basis_doc_ids`, `version`, `status`, `effective_date`, `review_due_date`, `owner_name`, `owner_id`,
 `description`, `source`, `publish_by`, `publish_time`, `nodes_json`, `tasks_json`, `resources_json`, `staff_json`) VALUES
(5, 'YA-SA-2026-001', '石安公司突发事件总体应急预案', '总体预案', '综合', 'Ⅰ级,Ⅱ级,Ⅲ级,Ⅳ级', '严重,较严重,一般', '全公司',
 '石安公司管辖全线', '双向', '全公司', '综合', '总体,组织体系,响应分级', '1,4', 'V2.2', 'PUBLISHED', '2026-01-01', '2027-01-01', '孙志刚', 113,
 '石安公司应急组织体系、响应分级、指挥协同和恢复评估的总体框架。', 'MANUAL', '孙志刚', '2026-09-15 09:00:00',
 '[{"no":1,"name":"接警与信息报告","duration":"0—10 分钟","owner":"应急值守室","output":"事件信息单","standard":"核实事件要素并按程序上报"},{"no":2,"name":"响应分级与指挥启动","duration":"10—30 分钟","owner":"应急领导小组","output":"响应指令","standard":"确定响应级别并启动指挥体系"},{"no":3,"name":"力量调度与协同处置","duration":"30—120 分钟","owner":"各专项工作组","output":"处置记录","standard":"按专项预案调度队伍、物资与运力"},{"no":4,"name":"信息发布与舆情应对","duration":"全过程","owner":"综合协调组","output":"发布记录","standard":"统一口径，按权限发布信息"},{"no":5,"name":"恢复与调查评估","duration":"处置结束后","owner":"应急领导小组","output":"评估报告","standard":"恢复常态并开展复盘评估"}]',
 '[{"no":1,"task":"信息汇总","owner":"应急值守室","due":"10 分钟内","standard":"形成事件信息单并上报"},{"no":2,"task":"响应启动","owner":"应急领导小组","due":"30 分钟内","standard":"明确响应级别与指挥人员"},{"no":3,"task":"力量调度","owner":"各专项工作组","due":"60 分钟内","standard":"队伍、物资、运力到位"},{"no":4,"task":"复盘评估","owner":"应急领导小组","due":"处置结束后","standard":"形成评估报告"}]',
 '[]', '[]'),
(5, 'YA-SA-2026-002', '石安公司隧道事故专项应急预案', '专项预案', '隧道事故', 'Ⅰ级,Ⅱ级,Ⅲ级', '严重,较严重', '点位级',
 'G4 京港澳高速 K320—K380（石安段）', '双向', '邯郸段', '火灾,交通事故,停电', '隧道,火灾,排烟,疏散', '1,4', 'V2.0', 'PUBLISHED', '2026-10-01', '2027-10-01', '孙志刚', 113,
 '石安段隧道火灾、交通事故和停电等突发事件的排烟、疏散和救援。', 'TEMPLATE', '孙志刚', '2026-09-30 10:00:00',
 (SELECT `nodes_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-01'),
 (SELECT `tasks_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-01'),
 (SELECT `resources_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-01'),
 (SELECT `staff_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-01')),
(5, 'YA-SA-2026-003', '石安公司防汛现场处置方案', '现场处置方案', '水毁灾害', 'Ⅱ级,Ⅲ级', '严重,较严重', '区域级',
 'G4 京港澳高速 K320—K380（石安段）', '双向', '邯郸段', '暴雨,积水,边坡', '积水,排水,边坡,水毁', '1,4', 'V1.1', 'PUBLISHED', '2026-07-20', '2027-07-20', '张伟', 113,
 '石安段暴雨积水、边坡冲刷等水毁灾害的先期处置。', 'TEMPLATE', '张伟', '2026-09-05 09:00:00',
 (SELECT `nodes_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-02'),
 (SELECT `tasks_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-02'),
 (SELECT `resources_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-02'),
 (SELECT `staff_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-02')),
(5, 'YA-SA-2026-004', '石安公司交通事故专项应急预案', '专项预案', '交通事故', 'Ⅱ级,Ⅲ级,Ⅳ级', '严重,较严重,一般', '路段级',
 'G4 京港澳高速 K320—K380（石安段）', '双向', '邯郸段', '晴,雨,雾,夜间', '追尾,侧翻,占道,清障', '1,4', 'V1.2', 'PUBLISHED', '2026-09-10', '2027-09-10', '孙志刚', 113,
 '石安段交通事故现场警戒、伤员救治、清障和恢复通行。', 'TEMPLATE', '孙志刚', '2026-09-10 09:00:00',
 (SELECT `nodes_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-03'),
 (SELECT `tasks_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-03'),
 (SELECT `resources_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-03'),
 (SELECT `staff_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-03'));

INSERT INTO `emg_plan_doc`
(`org_id`, `plan_code`, `plan_name`, `category`, `event_type`, `levels`, `impacts`, `impact_scope`, `roads`, `direction`, `region`,
 `env_factors`, `keywords`, `version`, `status`, `owner_name`, `owner_id`, `description`, `source`,
 `nodes_json`, `tasks_json`, `resources_json`, `staff_json`) VALUES
(5, 'YA-SA-2026-005', '石安公司桥梁突发事件专项应急预案', '专项预案', '桥梁事故', 'Ⅱ级,Ⅲ级', '严重,较严重', '点位级',
 'G4 京港澳高速 K320—K380（石安段）', '双向', '邯郸段', '撞击,结构异常,超载', '桥梁,结构,检测,限行', 'V1.3', 'PENDING', '张伟', 113,
 '石安段桥梁撞击、结构异常和超载等突发事件的管制、评估和加固。', 'MANUAL',
 '[{"no":1,"name":"接警与桥梁定位","duration":"0—5 分钟","owner":"应急值守室","output":"事件确认单","standard":"确认桥梁名称、桩号和异常类型"},{"no":2,"name":"交通管制与限行","duration":"5—20 分钟","owner":"高速交警 / 路政","output":"管制方案","standard":"设置限载、限行或全封闭措施"},{"no":3,"name":"结构安全评估","duration":"20—60 分钟","owner":"养护部 / 桥梁专家","output":"评估意见","standard":"检查梁体、支座、墩柱和基础"},{"no":4,"name":"抢险加固","duration":"60—180 分钟","owner":"养护工区 / 专业队伍","output":"抢险记录","standard":"按评估意见实施临时加固"},{"no":5,"name":"恢复通行与跟踪监测","duration":"180 分钟以后","owner":"养护部","output":"恢复报告","standard":"确认安全后恢复，并持续监测"}]',
 '[{"no":1,"task":"交通管制","owner":"高速交警 / 路政","due":"20 分钟内","standard":"设置限载、限行或封闭"},{"no":2,"task":"结构评估","owner":"养护部 / 桥梁专家","due":"60 分钟内","standard":"完成初步结构安全评估"},{"no":3,"task":"抢险加固","owner":"养护工区","due":"180 分钟内","standard":"按评估意见实施临时加固"},{"no":4,"task":"跟踪监测","owner":"养护部","due":"持续","standard":"布设监测点并记录变化"}]',
 '[{"name":"反光锥桶","qty":60,"unit":"个","note":"桥头管制"},{"name":"移动照明灯","qty":2,"unit":"台","note":"夜间检测"}]',
 '[{"role":"养护人员","count":2,"post":"抢险队员","note":"现场配合"}]'),
(5, 'YA-SA-2026-006', '石安公司危险货物运输事故现场处置方案', '现场处置方案', '危险货物运输', 'Ⅰ级,Ⅱ级,Ⅲ级', '严重', '路段级',
 'G4 京港澳高速 K320—K380（石安段）', '双向', '邯郸段', '泄漏,火灾,有毒气体', '危化品,泄漏,疏散', 'V1.0', 'DRAFT', '张伟', 113,
 '石安段危险货物运输车辆泄漏、起火等事故的先期警戒和处置。', 'TEMPLATE',
 (SELECT `nodes_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-04'),
 (SELECT `tasks_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-04'),
 (SELECT `resources_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-04'),
 (SELECT `staff_json` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-04'));

-- ------------------------------------------------------------------ 版本记录
INSERT INTO `emg_plan_version` (`org_id`, `plan_id`, `version`, `status`, `operator`, `change_note`, `content_json`)
SELECT p.`org_id`, p.`plan_id`, p.`version`, 'PUBLISH', p.`owner_name`, '发布生效', '{}'
FROM `emg_plan_doc` p WHERE p.`status` = 'PUBLISHED';

-- ------------------------------------------------------------------ 事件（京石公司）
INSERT INTO `emg_plan_event`
(`org_id`, `event_no`, `title`, `category`, `event_type`, `level`, `level_source`, `impact_degree`, `impact_source`,
 `impact_scope`, `road`, `direction`, `region`, `location`, `occurred_at`, `source_system`, `reporter`, `status`,
 `description`, `keywords`, `casualties`, `weather`, `vehicles`) VALUES
(4, 'EV-20261130-001', '京港澳高速 K245 两车追尾', '交通事故', '车辆追尾', 'Ⅲ级', '上游推送', '较严重', '上游推送',
 '路段级（K243—K248）', 'G4 京港澳高速', '北京方向', '保定段', 'K245+300', '2026-11-30 09:12:00', '路网监测预警平台', '省交警总队', 'PENDING',
 '两辆小客车追尾，占用行车道，1 人轻伤，现场车流缓行约 2 公里。', '追尾,占道,缓行', '1 人轻伤', '晴', '2 辆小客车'),
(4, 'EV-20261130-002', '京港澳高速 K230—K290 大雾', '恶劣天气', '大雾', 'Ⅲ级', '上游推送', '较严重', '上游推送',
 '路段级（K230—K290）', 'G4 京港澳高速', '双向', '保定段', 'K230—K290', '2026-11-30 08:40:00', '省气象台 / 路网监测预警平台', '省气象台', 'PUSHED',
 '能见度低于 200 米，部分路段低于 100 米，已启动雾天保畅响应。', '雾,能见度,保畅', '无', '大雾', '—'),
(4, 'EV-20261130-003', '定州收费站市电中断', '设施故障', '供电中断', NULL, '待人工确认', '一般', '上游推送',
 '点位级（定州收费站）', '定州收费站', '出入口', '定州', '定州收费站', '2026-11-30 10:20:00', '收费站上报', '定州收费站', 'PENDING',
 '市电中断，UPS 续航约 2 小时，收费车道运行正常，需确认事件级别并做好发电准备。', '停电,收费站,供电', '无', '晴', '—');

-- ------------------------------------------------------------------ 事件（石安公司）
INSERT INTO `emg_plan_event`
(`org_id`, `event_no`, `title`, `category`, `event_type`, `level`, `level_source`, `impact_degree`, `impact_source`,
 `impact_scope`, `road`, `direction`, `region`, `location`, `occurred_at`, `source_system`, `reporter`, `status`,
 `description`, `keywords`, `casualties`, `weather`, `vehicles`, `linked_plan_id`, `linked_template_id`,
 `generated_at`, `pushed_at`, `receipt`) VALUES
(5, 'EV-20261129-004', '石安高速 K372 路面积水', '水毁灾害', '暴雨积水', 'Ⅳ级', '上游推送', '一般', '上游推送',
 '点位级（K372+100）', 'G4 京港澳高速（石安段）', '石家庄方向', '邯郸段', 'K372+100', '2026-11-29 15:10:00', '路网监测预警平台', '邯郸养护工区', 'CLOSED',
 '短时强降雨导致超车道积水 20 厘米，已封闭超车道并完成抽排。', '积水,排水,暴雨', '无', '暴雨', '—',
 (SELECT `plan_id` FROM `emg_plan_doc` WHERE `plan_code` = 'YA-SA-2026-003'),
 (SELECT `template_id` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-02'),
 '2026-11-29 15:26:00', '2026-11-29 15:31:00', '协同指挥调度已接收，任务 4 项，流程节点 5 个'),
(5, 'EV-20261128-005', '石安高速 K345 货车侧翻', '交通事故', '货车侧翻', 'Ⅱ级', '人工确认', '严重', '人工确认',
 '路段级（K343—K348）', 'G4 京港澳高速（石安段）', '北京方向', '邯郸段', 'K345+600', '2026-11-28 06:48:00', '路网监测预警平台', '省交警总队', 'PUSHED',
 '一辆货车侧翻占用两条行车道，无人员死亡，货物散落，现场清障后恢复通行。', '侧翻,占道,清障', '1 人轻伤', '晴', '1 辆货车',
 (SELECT `plan_id` FROM `emg_plan_doc` WHERE `plan_code` = 'YA-SA-2026-004'),
 (SELECT `template_id` FROM `emg_plan_template` WHERE `template_code` = 'MB-SA-2026-03'),
 '2026-11-28 07:02:00', '2026-11-28 07:08:00', '协同指挥调度已接收，任务 4 项，流程节点 5 个');

-- ------------------------------------------------------------------ 处置方案
INSERT INTO `emg_plan_disposal`
(`org_id`, `disposal_no`, `event_id`, `template_id`, `plan_id`, `plan_version`, `status`, `created_by_name`,
 `nodes_json`, `tasks_json`, `resources_json`, `staff_json`, `adjustments_json`, `pushed_at`, `push_target`,
 `push_tasks`, `push_nodes`, `receipt`)
SELECT e.`org_id`, 'DZ-20261130-001', e.`event_id`, t.`template_id`, p.`plan_id`, p.`version`, 'PUSHED', '刘洋',
 t.`nodes_json`, t.`tasks_json`, t.`resources_json`, t.`staff_json`,
 '[{"time":"09:08","user":"刘洋","content":"将雾天巡查频次由 2 小时调整为 1 小时，在 K245 增设临时值守点。"}]',
 '2026-11-30 09:12:00', '协同指挥调度', 4, 5, '协同指挥调度已接收，任务 4 项，流程节点 5 个'
FROM `emg_plan_event` e
JOIN `emg_plan_template` t ON t.`template_code` = 'MB-JS-2026-01'
JOIN `emg_plan_doc` p ON p.`plan_code` = 'YA-JS-2026-002'
WHERE e.`event_no` = 'EV-20261130-002';

INSERT INTO `emg_plan_disposal`
(`org_id`, `disposal_no`, `event_id`, `template_id`, `plan_id`, `plan_version`, `status`, `created_by_name`,
 `nodes_json`, `tasks_json`, `resources_json`, `staff_json`, `adjustments_json`, `pushed_at`, `push_target`,
 `push_tasks`, `push_nodes`, `receipt`)
SELECT e.`org_id`, 'DZ-20261129-002', e.`event_id`, t.`template_id`, p.`plan_id`, p.`version`, 'PUSHED', '张伟',
 t.`nodes_json`, t.`tasks_json`, t.`resources_json`, t.`staff_json`,
 '[{"time":"15:28","user":"张伟","content":"因积水深度 20 厘米，将封闭范围由应急车道扩大至超车道。"}]',
 '2026-11-29 15:31:00', '协同指挥调度', 4, 5, '协同指挥调度已接收，任务 4 项，流程节点 5 个'
FROM `emg_plan_event` e
JOIN `emg_plan_template` t ON t.`template_code` = 'MB-SA-2026-02'
JOIN `emg_plan_doc` p ON p.`plan_code` = 'YA-SA-2026-003'
WHERE e.`event_no` = 'EV-20261129-004';

INSERT INTO `emg_plan_disposal`
(`org_id`, `disposal_no`, `event_id`, `template_id`, `plan_id`, `plan_version`, `status`, `created_by_name`,
 `nodes_json`, `tasks_json`, `resources_json`, `staff_json`, `adjustments_json`, `pushed_at`, `push_target`,
 `push_tasks`, `push_nodes`, `receipt`)
SELECT e.`org_id`, 'DZ-20261128-003', e.`event_id`, t.`template_id`, p.`plan_id`, p.`version`, 'PUSHED', '孙志刚',
 t.`nodes_json`, t.`tasks_json`, t.`resources_json`, t.`staff_json`, '[]',
 '2026-11-28 07:08:00', '协同指挥调度', 4, 5, '协同指挥调度已接收，任务 4 项，流程节点 5 个'
FROM `emg_plan_event` e
JOIN `emg_plan_template` t ON t.`template_code` = 'MB-SA-2026-03'
JOIN `emg_plan_doc` p ON p.`plan_code` = 'YA-SA-2026-004'
WHERE e.`event_no` = 'EV-20261128-005';

-- ------------------------------------------------------------------ 推送记录
INSERT INTO `emg_plan_push` (`org_id`, `event_id`, `disposal_id`, `target`, `tasks`, `nodes`, `operator`, `push_time`, `status`, `receipt`)
SELECT d.`org_id`, d.`event_id`, d.`disposal_id`, '协同指挥调度', d.`push_tasks`, d.`push_nodes`,
       d.`created_by_name`, d.`pushed_at`, 'SUCCESS', d.`receipt`
FROM `emg_plan_disposal` d;

-- ------------------------------------------------------------------ 专家评价
INSERT INTO `emg_plan_review` (`org_id`, `event_id`, `disposal_id`, `expert_name`, `expert_field`, `score`, `opinion`, `review_date`)
SELECT d.`org_id`, d.`event_id`, d.`disposal_id`, '赵明', '公路养护', 90,
       '积水点先期处置及时，封闭范围调整合理；建议补充 K372 泵机备用电源检查要求。', '2026-11-30'
FROM `emg_plan_disposal` d WHERE d.`disposal_no` = 'DZ-20261129-002';

INSERT INTO `emg_plan_review` (`org_id`, `event_id`, `disposal_id`, `expert_name`, `expert_field`, `score`, `opinion`, `review_date`)
SELECT d.`org_id`, d.`event_id`, d.`disposal_id`, '郑海', '交通安全', 86,
       '现场警戒和清障组织有序，吊车到场时间偏长；建议与属地吊装企业建立快速响应协议。', '2026-11-29'
FROM `emg_plan_disposal` d WHERE d.`disposal_no` = 'DZ-20261128-003';

-- ------------------------------------------------------------------ 事件时间线
INSERT INTO `emg_plan_event_log` (`org_id`, `event_id`, `action`, `title`, `content`, `operator`, `log_time`)
SELECT e.`org_id`, e.`event_id`, 'REPORT', '事件上报', '省气象台与路网监测预警平台推送大雾预警', '上游系统', '2026-11-30 08:40:00'
FROM `emg_plan_event` e WHERE e.`event_no` = 'EV-20261130-002';
INSERT INTO `emg_plan_event_log` (`org_id`, `event_id`, `action`, `title`, `content`, `operator`, `log_time`)
SELECT e.`org_id`, e.`event_id`, 'GENERATE', '生成处置方案', '匹配恶劣天气（雾）模板，自动关联养护与调度人员', '刘洋', '2026-11-30 09:05:00'
FROM `emg_plan_event` e WHERE e.`event_no` = 'EV-20261130-002';
INSERT INTO `emg_plan_event_log` (`org_id`, `event_id`, `action`, `title`, `content`, `operator`, `log_time`)
SELECT e.`org_id`, e.`event_id`, 'PUSH', '推送协同调度', '任务 4 项、流程节点 5 个已下达', '系统', '2026-11-30 09:12:00'
FROM `emg_plan_event` e WHERE e.`event_no` = 'EV-20261130-002';

INSERT INTO `emg_plan_event_log` (`org_id`, `event_id`, `action`, `title`, `content`, `operator`, `log_time`)
SELECT e.`org_id`, e.`event_id`, 'REPORT', '事件上报', '路网监测预警平台推送 K372 积水告警', '上游系统', '2026-11-29 15:10:00'
FROM `emg_plan_event` e WHERE e.`event_no` = 'EV-20261129-004';
INSERT INTO `emg_plan_event_log` (`org_id`, `event_id`, `action`, `title`, `content`, `operator`, `log_time`)
SELECT e.`org_id`, e.`event_id`, 'GENERATE', '生成处置方案', '匹配防汛处置模板，关联抽水泵与锥桶', '张伟', '2026-11-29 15:26:00'
FROM `emg_plan_event` e WHERE e.`event_no` = 'EV-20261129-004';
INSERT INTO `emg_plan_event_log` (`org_id`, `event_id`, `action`, `title`, `content`, `operator`, `log_time`)
SELECT e.`org_id`, e.`event_id`, 'PUSH', '推送协同调度', '任务 4 项、流程节点 5 个已下达', '系统', '2026-11-29 15:31:00'
FROM `emg_plan_event` e WHERE e.`event_no` = 'EV-20261129-004';
INSERT INTO `emg_plan_event_log` (`org_id`, `event_id`, `action`, `title`, `content`, `operator`, `log_time`)
SELECT e.`org_id`, e.`event_id`, 'CLOSE', '事件闭环', '确认无复积风险，事件闭环', '张伟', '2026-11-29 18:10:00'
FROM `emg_plan_event` e WHERE e.`event_no` = 'EV-20261129-004';

INSERT INTO `emg_plan_event_log` (`org_id`, `event_id`, `action`, `title`, `content`, `operator`, `log_time`)
SELECT e.`org_id`, e.`event_id`, 'REPORT', '事件上报', '路网监测预警平台推送货车侧翻告警', '上游系统', '2026-11-28 06:48:00'
FROM `emg_plan_event` e WHERE e.`event_no` = 'EV-20261128-005';
INSERT INTO `emg_plan_event_log` (`org_id`, `event_id`, `action`, `title`, `content`, `operator`, `log_time`)
SELECT e.`org_id`, e.`event_id`, 'CONFIRM', '人工确认级别', '上游未提供级别，值班长结合伤亡和占道情况确认为Ⅱ级', '孙志刚', '2026-11-28 06:55:00'
FROM `emg_plan_event` e WHERE e.`event_no` = 'EV-20261128-005';
INSERT INTO `emg_plan_event_log` (`org_id`, `event_id`, `action`, `title`, `content`, `operator`, `log_time`)
SELECT e.`org_id`, e.`event_id`, 'GENERATE', '生成处置方案', '匹配交通事故模板，关联养护、医疗与清障人员', '孙志刚', '2026-11-28 07:02:00'
FROM `emg_plan_event` e WHERE e.`event_no` = 'EV-20261128-005';
INSERT INTO `emg_plan_event_log` (`org_id`, `event_id`, `action`, `title`, `content`, `operator`, `log_time`)
SELECT e.`org_id`, e.`event_id`, 'PUSH', '推送协同调度', '任务 4 项、流程节点 5 个已下达', '系统', '2026-11-28 07:08:00'
FROM `emg_plan_event` e WHERE e.`event_no` = 'EV-20261128-005';

-- ------------------------------------------------------------------ 历史案例
INSERT INTO `emg_plan_case` (`org_id`, `title`, `event_type`, `level`, `case_date`, `location`, `plan_id`, `duration`,
 `summary`, `resources`, `evaluation`, `keywords`, `steps_json`)
VALUES (4, '京港澳 K210 雾天多车追尾', '恶劣天气', 'Ⅲ级', '2025-12-15', 'G4 京港澳高速 K210+500',
       (SELECT `plan_id` FROM `emg_plan_doc` WHERE `plan_code` = 'YA-JS-2026-002'), '2 小时 35 分',
       '能见度骤降至 80 米，连续发生 3 起追尾，实施 K205—K215 双向管制并分流。',
       '反光锥桶 120 个、移动照明灯 2 台、清障车 2 台',
       '预警前置和分流决策有效，清障力量调度略慢，建议在 K210 增设清障备勤点。', '雾,追尾,管制',
       '[{"no":1,"name":"接收气象预警","time":"07:10","action":"接收省气象台大雾橙色预警，启动雾天巡查","effect":"提前 25 分钟发现能见度下降","diff":"提前"},{"no":2,"name":"会商研判","time":"07:25","action":"与高速交警会商，确定Ⅲ级响应和分流方案","effect":"响应决策用时 15 分钟","diff":"一致"},{"no":3,"name":"交通管制","time":"07:45","action":"封闭 K205—K215 北京方向，远端分流","effect":"管制到位比预案要求提前 5 分钟","diff":"提前"},{"no":4,"name":"现场处置","time":"08:10","action":"清障 3 起事故，救助 2 名轻伤人员","effect":"清障用时 55 分钟","diff":"延后"},{"no":5,"name":"恢复通行","time":"09:45","action":"能见度恢复至 200 米以上，解除管制","effect":"恢复通行，无二次事故","diff":"一致"}]'),
(4, '定州收费站春节返程拥堵', '交通拥堵', 'Ⅳ级', '2026-02-08', '定州收费站',
 (SELECT `plan_id` FROM `emg_plan_doc` WHERE `plan_code` = 'YA-JS-2026-005'), '1 小时 20 分',
 '春节返程高峰，入口排队 800 米，开启 3 条备用车道并实施匝道分流。', '反光锥桶 40 个、移动收费终端 3 台',
 '备用车道开启及时，远端诱导效果明显；建议节假日提前 1 小时启动保畅预案。', '拥堵,收费站,返程',
 '[{"no":1,"name":"拥堵告警接收","time":"16:20","action":"监控发现入口排队超过 500 米","effect":"5 分钟内确认","diff":"一致"},{"no":2,"name":"原因核查与分级","time":"16:26","action":"判定为返程高峰流量，Ⅳ级拥堵","effect":"分级准确","diff":"一致"},{"no":3,"name":"现场疏导与分流","time":"16:35","action":"开启 3 条备用车道，匝道口分流","effect":"排队长度开始下降","diff":"一致"},{"no":4,"name":"综合处置","time":"16:55","action":"协调交警远端诱导，发布导航提示","effect":"流量下降 30%","diff":"新增"},{"no":5,"name":"恢复与复盘","time":"17:40","action":"排队清零，形成节假日保畅复盘","effect":"恢复正常","diff":"一致"}]'),
(5, '石安隧道内车辆起火', '隧道事故', 'Ⅱ级', '2026-02-03', 'G4 京港澳高速石安段隧道 K336+200',
 (SELECT `plan_id` FROM `emg_plan_doc` WHERE `plan_code` = 'YA-SA-2026-002'), '3 小时 10 分',
 '隧道内小客车起火，启动排烟和双向封闭，疏散 28 人，无人员死亡。', '防护服 20 套、排烟风机 2 套、救援担架 6 副、消防车 2 台',
 '排烟和疏散执行到位，结构机电检测耗时较长，建议建立隧道快速检测清单。', '隧道,火灾,排烟',
 '[{"no":1,"name":"接警与隧道定位","time":"10:02","action":"监控发现隧道内起火，定位 K336+200","effect":"2 分钟确认","diff":"提前"},{"no":2,"name":"交通管制与入口封闭","time":"10:08","action":"封闭双向入口，组织后方车辆分流","effect":"6 分钟完成","diff":"提前"},{"no":3,"name":"排烟通风与人员疏散","time":"10:12","action":"启动排烟风机，引导 28 人经横通道撤离","effect":"疏散用时 18 分钟","diff":"一致"},{"no":4,"name":"消防救援与伤员救治","time":"10:25","action":"消防到场灭火，1 名伤员送医","effect":"30 分钟扑灭明火","diff":"一致"},{"no":5,"name":"现场清理与恢复通行","time":"13:12","action":"检测隧道结构机电后恢复通行","effect":"总用时 3 小时 10 分","diff":"延后"}]'),
(5, '石安高速 K345 货车侧翻', '交通事故', 'Ⅱ级', '2025-11-20', 'G4 京港澳高速 K345+600',
 (SELECT `plan_id` FROM `emg_plan_doc` WHERE `plan_code` = 'YA-SA-2026-004'), '2 小时 05 分',
 '货车侧翻占道，货物散落，实施临时管制并调用吊车清障。', '反光锥桶 80 个、吊车 1 台、救援担架 4 副',
 '现场警戒规范，吊车到场较慢；建议与属地吊装企业签订快速响应协议。', '侧翻,货车,清障',
 '[{"no":1,"name":"接警核实与位置定位","time":"06:52","action":"接交警通报，确认 K345+600 货车侧翻","effect":"4 分钟确认","diff":"一致"},{"no":2,"name":"现场警戒与交通疏导","time":"07:10","action":"设置警戒区，封闭两条行车道","effect":"18 分钟到位","diff":"一致"},{"no":3,"name":"伤员救治与车辆清障","time":"07:25","action":"伤员送医，吊车起吊侧翻货车","effect":"清障用时 75 分钟","diff":"延后"},{"no":4,"name":"路产核查与现场清理","time":"08:40","action":"完成路产取证和散落货物清理","effect":"清理用时 25 分钟","diff":"一致"},{"no":5,"name":"恢复通行与信息发布","time":"08:57","action":"恢复通行并发布路况","effect":"总用时 2 小时 05 分","diff":"一致"}]');

-- ------------------------------------------------------------------ 演练与培训
INSERT INTO `emg_plan_drill` (`org_id`, `plan_id`, `drill_name`, `drill_type`, `planned_date`, `actual_date`, `organizer`,
 `participants`, `status`, `result`, `issues`)
SELECT 4, (SELECT `plan_id` FROM `emg_plan_doc` WHERE `plan_code` = 'YA-JS-2026-002'),
       '京石公司冬季恶劣天气联合演练', 'DRILL', '2026-12-05', NULL, '京石公司养护部',
       '养护工区、调度中心、高速交警', 'PLANNED', NULL, NULL
UNION ALL
SELECT 4, (SELECT `plan_id` FROM `emg_plan_doc` WHERE `plan_code` = 'YA-JS-2026-003'),
       '交通事故现场处置培训', 'TRAINING', '2026-11-20', '2026-11-20', '京石公司安全部',
       '值班员、养护班组', 'DONE', '完成事故警戒、伤员急救和清障流程培训，参训 26 人。', '建议增加夜间照明实操。'
UNION ALL
SELECT 5, (SELECT `plan_id` FROM `emg_plan_doc` WHERE `plan_code` = 'YA-SA-2026-002'),
       '石安隧道火灾疏散演练', 'DRILL', '2026-12-10', NULL, '石安公司应急办',
       '隧道管理站、消防、医疗', 'PLANNED', NULL, NULL;
