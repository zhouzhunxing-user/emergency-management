package com.jtzn.emergency.duty.pojo.response.dutySchedule;

import lombok.Data;

/**
 * 组长候选人。
 */
@Data
public class DutyLeaderCandidateVO {

    /** 用户ID */
    private Long userId;

    /** 用户名 */
    private String username;

    /** 姓名 */
    private String nickName;
}
