package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import lombok.Data;

/**
 * 交接班查询参数。
 */
@Data
public class DutyHandoverQueryRequest {

    /** DRAFT/PENDING/CONFIRMED，空为全部 */
    private String handoverStatus;

    /** 仅查询当前用户可办理的本级待办。 */
    private Boolean myPending;

    /** 是否包含下级机构 */
    private Boolean includeChildren = false;

    /** 当前页 */
    private Integer pageNum = 1;

    /** 每页大小 */
    private Integer pageSize = 10;
}
