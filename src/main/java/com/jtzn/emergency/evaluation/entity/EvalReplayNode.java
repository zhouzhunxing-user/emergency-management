package com.jtzn.emergency.evaluation.entity;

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
 * 过程再现节点：按时间排列的事件处理节点。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_eval_replay_node")
public class EvalReplayNode extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long nodeId;
    private Long replayId;
    /** REPORT/TRANSFER/DISPOSE/COMMAND/OTHER */
    private String stage;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime nodeTime;
    private String title;
    private String detail;
    private String actor;
    private Integer durationMinutes;
    /** TEXT/AUDIO/VIDEO/IMAGE/CHART */
    private String mediaType;
    private String attachmentIds;
    private Integer isKey;
    /** AUTO/MANUAL */
    private String sourceType;
    private Long sourceLogId;
    private Integer sortOrder;
}
