package com.jtzn.emergency.system.service;

import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.pojo.request.SysOrgRequest;

import java.util.List;

/**
 * 机构管理服务。
 */
public interface SysOrgService {

    List<SysOrg> tree();

    void add(SysOrgRequest request);

    void update(SysOrgRequest request);

    void delete(Long orgId);
}
