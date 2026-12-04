package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 交接单响应。
 */
@Data
public class DutyHandoverVO {

    private Long handoverId;

    private String handoverNo;

    private LocalDate handoverDate;

    private Long shiftId;

    private String shiftName;

    private Long outgoingLeaderId;

    private String outgoingLeaderName;

    private Long incomingLeaderId;

    private String incomingLeaderName;

    /** 代班说明 */
    private String handoverNote;

    private String handoverStatus;

    private String notes;

    private Integer itemTotal;

    private Integer focusTotal;

    private Integer checkedTotal;

    private Boolean faceVerified;

    private String confirmationMethod;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime dueAt;

    /** NONE/DUE_SOON/OVERDUE，均由后端按业务时间计算。 */
    private String urgency;

    /** REVIEW/SIGN/REVISE，权限、机构及经办人均匹配时才返回。 */
    private String pendingAction;

    private List<DutyHandoverEventVO> events;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime submittedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime confirmedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;

    private List<DutyHandoverItemVO> items;

    private List<DutyHandoverAttachmentVO> attachments;
}
