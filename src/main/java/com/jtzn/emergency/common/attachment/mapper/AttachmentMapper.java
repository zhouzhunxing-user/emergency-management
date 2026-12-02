package com.jtzn.emergency.common.attachment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.common.attachment.entity.Attachment;
import org.apache.ibatis.annotations.Mapper;

/**
 * 统一附件 Mapper。
 */
@Mapper
public interface AttachmentMapper extends BaseMapper<Attachment> {
}
