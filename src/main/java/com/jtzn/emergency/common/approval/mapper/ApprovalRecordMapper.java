package com.jtzn.emergency.common.approval.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.common.approval.ApprovalRecord;

/**
 * 统一审批记录 Mapper。
 */
@Mapper
public interface ApprovalRecordMapper extends BaseMapper<ApprovalRecord> {
}
