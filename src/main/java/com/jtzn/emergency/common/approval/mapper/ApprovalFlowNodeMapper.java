package com.jtzn.emergency.common.approval.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.common.approval.ApprovalFlowNode;
import org.apache.ibatis.annotations.Mapper;

/**
 * 审批流程节点 Mapper。
 */
@Mapper
public interface ApprovalFlowNodeMapper extends BaseMapper<ApprovalFlowNode> {
}
