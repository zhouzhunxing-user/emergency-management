package com.jtzn.emergency.plan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * 应急预案参考文件：上级预案、指导意见、管理办法。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_plan_basis_doc")
public class PlanBasisDoc extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long docId;
    private Long orgId;
    private String title;
    private String category;
    private String issuer;
    private String docNo;
    private String docVersion;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate issuedAt;
    private String status;
    private String summary;
    private String fileName;
}
