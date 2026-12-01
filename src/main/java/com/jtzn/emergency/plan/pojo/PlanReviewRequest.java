package com.jtzn.emergency.plan.pojo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 专家评价请求。
 */
@Data
@NoArgsConstructor
public class PlanReviewRequest {

    private Long eventId;
    private Long disposalId;
    private String expertName;
    private String expertField;
    private BigDecimal score;
    private String opinion;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate reviewDate;
}
