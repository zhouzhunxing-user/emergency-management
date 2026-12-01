package com.jtzn.emergency.duty.pojo.request.directory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/** 联系人表单不接受所有者、所属单位或数据来源。 */
public record DutyContactRequest(@NotBlank @Size(max = 80) String displayName,
                                 @NotBlank @Size(max = 32) String phone,
                                 @Size(max = 40) String category,
                                 @Size(max = 500) String remark,
                                 LocalDate birthday) {
    /** 单个请求最多导入 100 条，全批成功或整批回滚。 */
    public record Batch(@Size(min = 1, max = 100) @jakarta.validation.constraints.NotNull
                        List<@jakarta.validation.constraints.NotNull @Valid DutyContactRequest> contacts) {}
}
