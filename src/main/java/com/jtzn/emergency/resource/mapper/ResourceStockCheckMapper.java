package com.jtzn.emergency.resource.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.resource.entity.ResourceStockCheck;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ResourceStockCheckMapper extends BaseMapper<ResourceStockCheck> {

    @Select("SELECT check_no FROM emg_resource_stock_check WHERE check_no LIKE CONCAT(#{prefix}, '%') "
            + "ORDER BY LENGTH(check_no) DESC, check_no DESC LIMIT 1")
    String selectMaxCheckNo(@Param("prefix") String prefix);
}
