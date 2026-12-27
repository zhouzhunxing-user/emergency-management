package com.jtzn.emergency.visualization.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.event.pojo.request.EventStatQuery;
import com.jtzn.emergency.event.pojo.response.EventStatGroupVO;
import com.jtzn.emergency.event.pojo.response.EventStatRegionVO;
import com.jtzn.emergency.event.pojo.response.EventStatRowVO;
import com.jtzn.emergency.event.pojo.response.EventStatSummaryVO;
import com.jtzn.emergency.event.pojo.response.EventStatTrendVO;
import com.jtzn.emergency.event.service.EventStatService;
import com.jtzn.emergency.visualization.pojo.response.VisualStatOptionsVO;
import com.jtzn.emergency.visualization.service.VisualRegionService;
import com.jtzn.emergency.visualization.service.VisualStatExportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 可视化统计接口：数据范围由 BizScope 决定，页面菜单由路由与权限控制。
 */
@RestController
@RequestMapping("/emgVisualStat")
@RequiredArgsConstructor
public class VisualStatController {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final EventStatService statService;
    private final VisualRegionService regionService;
    private final VisualStatExportService exportService;

    @GetMapping("/options")
    @PreAuthorize("hasAnyAuthority('emg:visual:dashboard:list', 'emg:visual:query:list', "
            + "'emg:visual:analysis:list', 'emg:visual:map:list', 'emg:visual:report:list', "
            + "'visual:report:list')")
    public ApiResult<VisualStatOptionsVO> options() {
        VisualStatOptionsVO vo = new VisualStatOptionsVO();
        vo.setCategories(statService.categories());
        vo.setLevels(List.of("Ⅰ级", "Ⅱ级", "Ⅲ级", "Ⅳ级"));
        vo.setRegions(List.copyOf(regionService.knownRegionNames()));
        vo.setRoads(regionService.list().stream()
                .map(com.jtzn.emergency.visualization.entity.VisualRegion::getRoad)
                .filter(org.springframework.util.StringUtils::hasText)
                .distinct().sorted().toList());
        return ApiResult.ok(vo);
    }

    @PostMapping("/summary")
    @PreAuthorize("hasAnyAuthority('emg:visual:dashboard:list', 'emg:visual:query:list', "
            + "'emg:visual:analysis:list', 'emg:visual:map:list', 'emg:visual:report:list', "
            + "'visual:report:list')")
    public ApiResult<EventStatSummaryVO> summary(@RequestBody(required = false) EventStatQuery query) {
        return ApiResult.ok(statService.summary(query));
    }

    @PostMapping("/trend")
    @PreAuthorize("hasAnyAuthority('emg:visual:dashboard:list', 'emg:visual:query:list', "
            + "'emg:visual:analysis:list', 'emg:visual:map:list', 'emg:visual:report:list', "
            + "'visual:report:list')")
    public ApiResult<List<EventStatTrendVO>> trend(@RequestBody(required = false) EventStatQuery query) {
        return ApiResult.ok(statService.trend(query));
    }

    @PostMapping("/group")
    @PreAuthorize("hasAnyAuthority('emg:visual:dashboard:list', 'emg:visual:query:list', "
            + "'emg:visual:analysis:list', 'emg:visual:map:list', 'emg:visual:report:list', "
            + "'visual:report:list')")
    public ApiResult<List<EventStatGroupVO>> group(@RequestBody(required = false) EventStatQuery query) {
        return ApiResult.ok(statService.groupBy(query));
    }

    @PostMapping("/region-risk")
    @PreAuthorize("hasAnyAuthority('emg:visual:dashboard:list', 'emg:visual:query:list', "
            + "'emg:visual:analysis:list', 'emg:visual:map:list', 'emg:visual:report:list', "
            + "'visual:report:list')")
    public ApiResult<List<EventStatRegionVO>> regionRisk(@RequestBody(required = false) EventStatQuery query) {
        return ApiResult.ok(statService.regionRisk(query));
    }

    @PostMapping("/events/page")
    @PreAuthorize("hasAnyAuthority('emg:visual:dashboard:list', 'emg:visual:query:list', "
            + "'emg:visual:analysis:list', 'emg:visual:map:list', 'emg:visual:report:list', "
            + "'visual:report:list')")
    public ApiResult<PageResult<EventStatRowVO>> events(@RequestBody(required = false) EventStatQuery query,
                                                        @RequestParam(defaultValue = "1") int pageNum,
                                                        @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResult.ok(statService.pageEvents(query, pageNum, pageSize));
    }

    @PostMapping("/export")
    @PreAuthorize("hasAuthority('visual:export')")
    public ResponseEntity<byte[]> export(@RequestBody(required = false) EventStatQuery query) {
        byte[] content = exportService.export(query == null ? new EventStatQuery() : query);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"visual-stat.xlsx\"")
                .contentType(MediaType.parseMediaType(XLSX))
                .body(content);
    }
}
