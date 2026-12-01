package com.jtzn.emergency.system.pojo.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 切换机构响应。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SwitchOrgVO {

    /** 新 JWT */
    private String token;
}
