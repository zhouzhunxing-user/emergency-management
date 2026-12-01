package com.jtzn.emergency.resource.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 知识文献版本
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_knowledge_version")
public class KnowledgeVersion extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long versionId;
    private Long docId;
    private Long orgId;
    private String version;
    private String changeNote;
    private String operator;
    private String versionStatus;
}
