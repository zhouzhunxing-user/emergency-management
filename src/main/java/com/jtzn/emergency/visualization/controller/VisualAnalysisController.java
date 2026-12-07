package com.jtzn.emergency.visualization.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.visualization.pojo.request.AnalysisRequest;
import com.jtzn.emergency.visualization.pojo.response.AnalysisResultVO;
import com.jtzn.emergency.visualization.service.VisualAnalysisService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 数据分析接口。
 */
@RestController
@RequestMapping("/emgVisualAnalysis")
@RequiredArgsConstructor
public class VisualAnalysisController {

    private final VisualAnalysisService analysisService;

    @PostMapping("/analyze")
    @PreAuthorize("hasAuthority('emg:visual:analysis:list')")
    public ApiResult<AnalysisResultVO> analyze(@RequestBody AnalysisRequest request) {
        return ApiResult.ok(analysisService.analyze(request));
    }
}
