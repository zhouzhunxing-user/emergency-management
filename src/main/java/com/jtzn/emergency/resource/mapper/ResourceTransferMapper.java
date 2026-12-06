package com.jtzn.emergency.resource.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.resource.entity.ResourceTransfer;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ResourceTransferMapper extends BaseMapper<ResourceTransfer> {

    @Select("SELECT transfer_no FROM emg_resource_transfer WHERE transfer_no LIKE CONCAT(#{prefix}, '%') "
            + "ORDER BY LENGTH(transfer_no) DESC, transfer_no DESC LIMIT 1")
    String selectMaxTransferNo(@Param("prefix") String prefix);
}
