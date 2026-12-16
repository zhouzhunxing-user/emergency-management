package com.jtzn.emergency.duty.pojo.response.directory;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 通讯录仅返回业务需要的字段，不返回系统登录凭证或散列。 */
public final class DutyDirectoryVO {
    private DutyDirectoryVO() {}

    /** 企业联系人直接来自组织人员主数据。 */
    public record Employee(Long userId, Long orgId, String orgName, String department, String displayName,
                           String phone, String employeeNo) {}

    /** 个人联系人。 */
    public record Contact(Long contactId, String displayName, String phone, String category, String remark,
                          @JsonFormat(pattern = "yyyy-MM-dd") LocalDate birthday,
                          String dataSource, Integer version,
                          @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8") LocalDateTime createTime,
                          @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8") LocalDateTime updateTime) {}

    /** 近 N 天生日提醒。 */
    public record Birthday(Long contactId, String displayName,
                           @JsonFormat(pattern = "yyyy-MM-dd") LocalDate birthday, int days) {}
}
