package com.jtzn.emergency.integration.port.mock;

import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.KnowledgeSharePort;
import com.jtzn.emergency.integration.service.IntegrationOutboundLogService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 行业知识文献共享站内闭环实现：提供标准高速公路应急知识资料并登记出站日志。
 */
@Service
public class KnowledgeShareMockPort implements KnowledgeSharePort {

    @Autowired(required = false)
    private IntegrationOutboundLogService outboundLogService;

    @Override
    public List<Map<String, Object>> pull(String dataset, LocalDate from, LocalDate to) {
        List<Map<String, Object>> docs = List.of(
                doc("恶劣天气高速公路保通处置指南", "预案规范", "恶劣天气,冰雪,大雾,封闭管控",
                        "明确强降雪、团雾、强降雨分级响应阈值、情报板诱导与收费站管控联动要点。",
                        "一、适用范围\n适用于省域高速公路强降雪、路面结冰、团雾及强降雨等高影响恶劣天气。\n"
                                + "二、分级响应与管控\n蓝/黄/橙/红四级预警对应限速、间断放行、主线分流与封路。\n"
                                + "三、信息双向反馈\n每30分钟上报路面能见度、摩擦系数与滞留车辆数。"),
                doc("危化品运输事故应急操作规范", "危化处置", "危化品,泄漏,防火,隔离",
                        "规范危险货物运输车辆发生碰撞、侧翻、泄漏时的安全警戒、疏散与环保联动处置流程。",
                        "一、先期警戒\n迅速划定上风向安全警戒区，严禁无关车辆与火源接近。\n"
                                + "二、专业联动\n第一时间通报应急管理、消防救援、生态环境及交警部门协同处置。\n"
                                + "三、次生防范\n同步封堵排水沟并开展空气/水质监测，防止污染物扩散。"),
                doc("特大桥梁与隧道突发事件处置要点", "工程抢险", "桥梁,隧道,火灾,疏散",
                        "针对桥隧受阻、车辆自燃、结构受损等场景，明确排烟、广播诱导、人员逃生与检测评估要点。",
                        "一、隧道火灾响应\n启动射流风机排烟、洞口红灯禁入、广播指引司乘就近通过横通道疏散。\n"
                                + "二、桥梁异常处置\n立即限制重载车辆通行，通知养护检测单位开展结构安全初评估。\n"
                                + "三、恢复条件\n完成机电设施及主体结构复核合格后方可逐步恢复通行。"),
                doc("节假日大流量保通保畅经验汇编", "经验案例", "大流量,潮汐车道,清障前置,保通",
                        "汇总历年重大节假日与大型活动期间收费站复式放行、主线前置清障与远端诱导典型做法。",
                        "一、高峰前置部署\n在易堵枢纽、服务区入口与收费广场前置清障车及应急保畅小组。\n"
                                + "二、潮汐与复式放行\n根据车流饱和度动态开启潮汐车道和移动便携终端。\n"
                                + "三、快处快撤机制\n推行轻微事故线上快处，缩短主线占用时间，严防次生拥堵。")
        );
        if (outboundLogService != null) {
            outboundLogService.record(ExternalCapability.KNOWLEDGE_SHARE, "KNOWLEDGE_PULL", null,
                    dataset == null ? "HIGHWAY_EMG_STD" : dataset,
                    "同步行业应急知识资料 " + docs.size() + " 篇",
                    PortResult.simulated("已同步行业标准知识资料 " + docs.size() + " 篇"));
        }
        return docs;
    }

    private Map<String, Object> doc(String title, String category, String tags, String summary, String content) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("title", title);
        row.put("category", category);
        row.put("tags", tags);
        row.put("summary", summary);
        row.put("content", content);
        return row;
    }
}
