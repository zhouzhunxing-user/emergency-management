package com.jtzn.emergency.plan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 处置方案推送记录。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_plan_push")
public class PlanPush extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long pushId;
    private Long orgId;
    private Long eventId;
    private Long disposalId;
    private String target;
    private Integer tasks;
    private Integer nodes;
    private String operator;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime pushTime;
    private String status;
    private String receipt;
    /** 推送完整 JSON 报文，供事件详情返回给前端预览 */
    private String payloadJson;
}
