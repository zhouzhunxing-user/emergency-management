package com.jtzn.emergency.system.service;

import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.pojo.request.SysOrgRequest;

import java.util.List;

/**
 * 机构管理服务。
 */
public interface SysOrgService {

    List<SysOrg> tree();

    /**
     * 机构只读脱敏选项：启用机构的基础字段，按排序号与机构ID升序。
     *
     * @return 机构ID、名称与上级机构ID
     */
    List<java.util.Map<String, Object>> options();

    void add(SysOrgRequest request);

    void update(SysOrgRequest request);

    void delete(Long orgId);
}
