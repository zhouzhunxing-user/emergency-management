package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 交接项响应。
 */
@Data
public class DutyHandoverItemVO {

    private Long itemId;

    private Long recordId;

    /** 待办巡查任务ID，其余为空 */
    private Long sourceRefId;

    private String itemGroup;

    private Boolean manualFlag;

    private String recordNo;

    private String recordTitle;

    private String recordStatus;

    private String source;

    private String ownerName;

    private String assigneeName;

    private Boolean focusFlag;

    private String remark;

    private Boolean checkedFlag;

    private Long assignedToId;

    private String assignedToName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime assignedAt;

    /** 关联台账的当前值，不覆盖交接快照 */
    private String currentRecordStatus;

    private String currentAssigneeName;

    private String currentReviewStatus;
}
