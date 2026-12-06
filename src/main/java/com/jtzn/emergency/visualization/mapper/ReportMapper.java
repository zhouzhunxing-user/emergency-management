package com.jtzn.emergency.visualization.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.visualization.entity.Report;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ReportMapper extends BaseMapper<Report> {

    /**
     * 查询指定前缀下最大的报告编号，包含已逻辑删除记录，避免删草稿后撞唯一键。
     *
     * @param prefix 报告号前缀
     * @return 最大报告号，无记录时为空
     */
    @Select("SELECT report_no FROM emg_report WHERE report_no LIKE CONCAT(#{prefix}, '%') "
            + "ORDER BY LENGTH(report_no) DESC, report_no DESC LIMIT 1 FOR UPDATE")
    String selectMaxReportNo(@Param("prefix") String prefix);
}
