package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.duty.entity.DutyPatrolAttachment;
import org.apache.ibatis.annotations.Mapper;

/**
 * 巡查截图/佐证图片附件数据访问
 */
@Mapper
public interface DutyPatrolAttachmentMapper extends BaseMapper<DutyPatrolAttachment> {
}
