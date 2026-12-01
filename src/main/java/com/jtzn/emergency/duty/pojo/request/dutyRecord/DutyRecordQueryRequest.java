package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import lombok.Data;

import java.time.LocalDate;

/**
 * 信息记录查询参数
 */
@Data
public class DutyRecordQueryRequest {

    /** 编号、标题、内容、记录人模糊查询 */
    private String keyword;

    /** 记录类型 */
    private String recordType;

    /** 来源：SYSTEM/VOICE/CUSTOMER/PATROL/MANUAL */
    private String source;

    /** 记录状态 */
    private String recordStatus;

    /** 复核状态：PENDING/APPROVED/RETURNED */
    private String reviewStatus;

    /** 只看未闭环（待处理、处理中、待复核） */
    private Boolean openOnly = false;

    /** 班次日期 */
    private LocalDate shiftDate;

    /** 是否重点关注 */
    private Boolean focusFlag;

    /** 归属当班值班员ID */
    private Long ownerId;

    /** 责任人ID */
    private Long assigneeId;

    /** 只看本人登记或被指派 */
    private Boolean mine;

    /** 只看待我处理 */
    private Boolean todo;

    /** 是否查看本班组全部事项（值班员只读视图，写权限仍按本人/被指派判断） */
    private Boolean groupView = false;

    /** 是否导出请求，仅用于留痕标记，不影响查询结果 */
    private Boolean exportFlag = false;

    /** 是否包含下级机构，默认false；含下级为只读视图 */
    private Boolean includeChildren = false;

    /** 当前页 */
    private Integer pageNum = 1;

    /** 每页大小，小于等于 0 时查全部 */
    private Integer pageSize = 10;
}
