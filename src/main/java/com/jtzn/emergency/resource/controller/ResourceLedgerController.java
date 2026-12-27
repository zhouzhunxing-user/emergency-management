package com.jtzn.emergency.resource.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.resource.entity.EmergencyExpert;
import com.jtzn.emergency.resource.entity.EmergencyOrg;
import com.jtzn.emergency.resource.entity.EmergencyOrgLink;
import com.jtzn.emergency.resource.entity.RescueStaff;
import com.jtzn.emergency.resource.entity.RescueTask;
import com.jtzn.emergency.resource.entity.RescueTeam;
import com.jtzn.emergency.resource.entity.StaffCert;
import com.jtzn.emergency.resource.entity.TransportCompany;
import com.jtzn.emergency.resource.entity.TransportDriver;
import com.jtzn.emergency.resource.entity.TransportVehicle;
import com.jtzn.emergency.resource.service.ResourceLedgerService;
import jakarta.annotation.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 应急资源台账：机构、队伍人员、专家、运力。
 */
@RestController
@RequestMapping("/emgResourceLedger")
public class ResourceLedgerController {

    @Resource
    private ResourceLedgerService ledgerService;

    public record AuditRequest(String type, Long id, boolean approved, String remark) {
    }

    // ------------------------------------------------------------------ 机构

    @GetMapping("/orgs")
    @PreAuthorize("hasAuthority('resource:ledger:view')")
    public ApiResult<List<EmergencyOrg>> orgs(@RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) String orgType,
                                              @RequestParam(required = false) String auditStatus) {
        return ApiResult.ok(ledgerService.listOrgs(keyword, orgType, auditStatus));
    }

    @PostMapping("/orgs")
    @PreAuthorize("hasAuthority('resource:org:create')")
    public ApiResult<Long> addOrg(@RequestBody EmergencyOrg request) {
        return ApiResult.ok(ledgerService.saveOrg(request));
    }

    @PutMapping("/orgs")
    @PreAuthorize("hasAuthority('resource:org:edit')")
    public ApiResult<Long> editOrg(@RequestBody EmergencyOrg request) {
        return ApiResult.ok(ledgerService.saveOrg(request));
    }

    @DeleteMapping("/orgs/{id}")
    @PreAuthorize("hasAuthority('resource:org:delete')")
    public ApiResult<Void> deleteOrg(@PathVariable Long id) {
        ledgerService.deleteOrg(id);
        return ApiResult.ok();
    }

    @GetMapping("/orgs/export")
    @PreAuthorize("hasAuthority('resource:org:export')")
    public ResponseEntity<byte[]> exportOrgs() {
        return csv("emergency-orgs.csv", ledgerService.exportOrgsCsv());
    }

    @GetMapping("/orgs/template")
    @PreAuthorize("hasAuthority('resource:org:import')")
    public ResponseEntity<byte[]> orgTemplate() {
        return csv("emergency-org-template.csv", ledgerService.orgTemplateCsv());
    }

    @PostMapping("/orgs/import")
    @PreAuthorize("hasAuthority('resource:org:import')")
    public ApiResult<Integer> importOrgs(@RequestParam("file") MultipartFile file) {
        return ApiResult.ok(ledgerService.importOrgs(file));
    }

    @GetMapping("/org-links")
    @PreAuthorize("hasAuthority('resource:ledger:view')")
    public ApiResult<List<Map<String, Object>>> orgLinks() {
        return ApiResult.ok(ledgerService.listOrgLinks());
    }

    @PostMapping("/org-links")
    @PreAuthorize("hasAuthority('resource:org:link')")
    public ApiResult<Long> addOrgLink(@RequestBody EmergencyOrgLink request) {
        return ApiResult.ok(ledgerService.saveOrgLink(request));
    }

    @PutMapping("/org-links")
    @PreAuthorize("hasAuthority('resource:org:link')")
    public ApiResult<Long> editOrgLink(@RequestBody EmergencyOrgLink request) {
        return ApiResult.ok(ledgerService.saveOrgLink(request));
    }

    @DeleteMapping("/org-links/{id}")
    @PreAuthorize("hasAuthority('resource:org:link')")
    public ApiResult<Void> deleteOrgLink(@PathVariable Long id) {
        ledgerService.deleteOrgLink(id);
        return ApiResult.ok();
    }

    // ------------------------------------------------------------------ 队伍与人员

    @GetMapping("/teams")
    @PreAuthorize("hasAuthority('resource:ledger:view')")
    public ApiResult<List<RescueTeam>> teams(@RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String teamType,
                                             @RequestParam(required = false) String auditStatus) {
        return ApiResult.ok(ledgerService.listTeams(keyword, teamType, auditStatus));
    }

    @PostMapping("/teams")
    @PreAuthorize("hasAuthority('resource:team:create')")
    public ApiResult<Long> addTeam(@RequestBody RescueTeam request) {
        return ApiResult.ok(ledgerService.saveTeam(request));
    }

    @PutMapping("/teams")
    @PreAuthorize("hasAuthority('resource:team:edit')")
    public ApiResult<Long> editTeam(@RequestBody RescueTeam request) {
        return ApiResult.ok(ledgerService.saveTeam(request));
    }

    @DeleteMapping("/teams/{id}")
    @PreAuthorize("hasAuthority('resource:team:edit')")
    public ApiResult<Void> deleteTeam(@PathVariable Long id) {
        ledgerService.deleteTeam(id);
        return ApiResult.ok();
    }

    @GetMapping("/staff")
    @PreAuthorize("hasAuthority('resource:ledger:view')")
    public ApiResult<List<Map<String, Object>>> staff(@RequestParam(required = false) Long teamId,
                                                      @RequestParam(required = false) String keyword,
                                                      @RequestParam(required = false) String certState,
                                                      @RequestParam(required = false) String auditStatus) {
        return ApiResult.ok(ledgerService.listStaff(teamId, keyword, certState, auditStatus));
    }

    @PostMapping("/staff")
    @PreAuthorize("hasAuthority('resource:staff:create')")
    public ApiResult<Long> addStaff(@RequestBody RescueStaff request) {
        return ApiResult.ok(ledgerService.saveStaff(request));
    }

    @PutMapping("/staff")
    @PreAuthorize("hasAuthority('resource:staff:edit')")
    public ApiResult<Long> editStaff(@RequestBody RescueStaff request) {
        return ApiResult.ok(ledgerService.saveStaff(request));
    }

    @DeleteMapping("/staff/{id}")
    @PreAuthorize("hasAuthority('resource:staff:edit')")
    public ApiResult<Void> deleteStaff(@PathVariable Long id) {
        ledgerService.deleteStaff(id);
        return ApiResult.ok();
    }

    @GetMapping("/staff/{id}/certs")
    @PreAuthorize("hasAuthority('resource:ledger:view')")
    public ApiResult<List<StaffCert>> certs(@PathVariable Long id) {
        return ApiResult.ok(ledgerService.listCerts(id));
    }

    @GetMapping("/staff/export")
    @PreAuthorize("hasAuthority('resource:staff:export')")
    public ResponseEntity<byte[]> exportStaff() {
        return csv("rescue-staff.csv", ledgerService.exportStaffCsv());
    }

    @GetMapping("/staff/template")
    @PreAuthorize("hasAuthority('resource:staff:create')")
    public ResponseEntity<byte[]> staffTemplate() {
        return csv("rescue-staff-template.csv", ledgerService.staffTemplateCsv());
    }

    @PostMapping("/staff/import")
    @PreAuthorize("hasAuthority('resource:staff:create')")
    public ApiResult<Integer> importStaff(@RequestParam("file") MultipartFile file) {
        return ApiResult.ok(ledgerService.importStaff(file));
    }

    @PostMapping("/certs")
    @PreAuthorize("hasAuthority('resource:staff:cert')")
    public ApiResult<Long> addCert(@RequestBody StaffCert request) {
        return ApiResult.ok(ledgerService.saveCert(request));
    }

    @PutMapping("/certs")
    @PreAuthorize("hasAuthority('resource:staff:cert')")
    public ApiResult<Long> editCert(@RequestBody StaffCert request) {
        return ApiResult.ok(ledgerService.saveCert(request));
    }

    @DeleteMapping("/certs/{id}")
    @PreAuthorize("hasAuthority('resource:staff:cert')")
    public ApiResult<Void> deleteCert(@PathVariable Long id) {
        ledgerService.deleteCert(id);
        return ApiResult.ok();
    }

    @GetMapping("/tasks")
    @PreAuthorize("hasAuthority('resource:ledger:view')")
    public ApiResult<List<Map<String, Object>>> tasks(@RequestParam(required = false) String status) {
        return ApiResult.ok(ledgerService.listTasks(status));
    }

    @GetMapping("/tasks/match")
    @PreAuthorize("hasAuthority('resource:staff:task')")
    public ApiResult<List<Map<String, Object>>> matchStaff(@RequestParam String eventType) {
        return ApiResult.ok(ledgerService.matchStaff(eventType));
    }

    @PostMapping("/tasks")
    @PreAuthorize("hasAuthority('resource:staff:task')")
    public ApiResult<Long> addTask(@RequestBody RescueTask request) {
        return ApiResult.ok(ledgerService.createTask(request));
    }

    @PostMapping("/tasks/{id}/accept")
    @PreAuthorize("hasAuthority('resource:staff:task')")
    public ApiResult<Void> acceptTask(@PathVariable Long id) {
        ledgerService.updateTaskStatus(id, "ACCEPTED");
        return ApiResult.ok();
    }

    @PostMapping("/tasks/{id}/complete")
    @PreAuthorize("hasAuthority('resource:staff:task')")
    public ApiResult<Void> completeTask(@PathVariable Long id) {
        ledgerService.updateTaskStatus(id, "COMPLETED");
        return ApiResult.ok();
    }

    @PostMapping("/tasks/{id}/cancel")
    @PreAuthorize("hasAuthority('resource:staff:task')")
    public ApiResult<Void> cancelTask(@PathVariable Long id) {
        ledgerService.updateTaskStatus(id, "CANCELLED");
        return ApiResult.ok();
    }

    // ------------------------------------------------------------------ 专家

    @GetMapping("/experts")
    @PreAuthorize("hasAnyAuthority('resource:ledger:view', 'plan:event:review')")
    public ApiResult<PageResult<EmergencyExpert>> experts(@RequestParam(required = false) String keyword,
                                                          @RequestParam(required = false) String field,
                                                          @RequestParam(required = false) String auditStatus,
                                                          @RequestParam(required = false) Integer page,
                                                          @RequestParam(required = false) Integer pageSize) {
        return ApiResult.ok(ledgerService.pageExperts(keyword, field, auditStatus, page, pageSize));
    }

    @PostMapping("/experts")
    @PreAuthorize("hasAuthority('resource:expert:create')")
    public ApiResult<Long> addExpert(@RequestBody EmergencyExpert request) {
        return ApiResult.ok(ledgerService.saveExpert(request));
    }

    @PutMapping("/experts")
    @PreAuthorize("hasAuthority('resource:expert:edit')")
    public ApiResult<Long> editExpert(@RequestBody EmergencyExpert request) {
        return ApiResult.ok(ledgerService.saveExpert(request));
    }

    @DeleteMapping("/experts/{id}")
    @PreAuthorize("hasAuthority('resource:expert:delete')")
    public ApiResult<Void> deleteExpert(@PathVariable Long id) {
        ledgerService.deleteExpert(id);
        return ApiResult.ok();
    }

    @GetMapping("/experts/export")
    @PreAuthorize("hasAuthority('resource:expert:export')")
    public ResponseEntity<byte[]> exportExperts(@RequestParam(defaultValue = "CSV") String format) {
        String fmt = format == null ? "CSV" : format.strip().toUpperCase(java.util.Locale.ROOT);
        byte[] bytes = ledgerService.exportExpertsByFormat(fmt);
        if ("EXCEL".equals(fmt) || "XLSX".equals(fmt)) {
            return ResponseEntity.ok()
                    .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"expert-directory.xlsx\"")
                    .contentType(org.springframework.http.MediaType.parseMediaType(
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(bytes);
        }
        if ("WORD".equals(fmt) || "DOCX".equals(fmt)) {
            return ResponseEntity.ok()
                    .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"expert-directory.docx\"")
                    .contentType(org.springframework.http.MediaType.parseMediaType(
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                    .body(bytes);
        }
        if ("PDF".equals(fmt)) {
            return ResponseEntity.ok()
                    .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"expert-directory.pdf\"")
                    .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                    .body(bytes);
        }
        return csv("expert-directory.csv", new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------------ 运力

    @GetMapping("/companies")
    @PreAuthorize("hasAuthority('resource:ledger:view')")
    public ApiResult<List<TransportCompany>> companies(@RequestParam(required = false) String keyword,
                                                       @RequestParam(required = false) String auditStatus) {
        return ApiResult.ok(ledgerService.listCompanies(keyword, auditStatus));
    }

    @PostMapping("/companies")
    @PreAuthorize("hasAuthority('resource:transport:create')")
    public ApiResult<Long> addCompany(@RequestBody TransportCompany request) {
        return ApiResult.ok(ledgerService.saveCompany(request));
    }

    @PutMapping("/companies")
    @PreAuthorize("hasAuthority('resource:transport:edit')")
    public ApiResult<Long> editCompany(@RequestBody TransportCompany request) {
        return ApiResult.ok(ledgerService.saveCompany(request));
    }

    @DeleteMapping("/companies/{id}")
    @PreAuthorize("hasAuthority('resource:transport:edit')")
    public ApiResult<Void> deleteCompany(@PathVariable Long id) {
        ledgerService.deleteCompany(id);
        return ApiResult.ok();
    }

    @GetMapping("/vehicles")
    @PreAuthorize("hasAuthority('resource:ledger:view')")
    public ApiResult<List<TransportVehicle>> vehicles(@RequestParam(required = false) String keyword,
                                                      @RequestParam(required = false) String auditStatus) {
        return ApiResult.ok(ledgerService.listVehicles(keyword, auditStatus));
    }

    @GetMapping("/vehicles/export")
    @PreAuthorize("hasAuthority('resource:transport:export')")
    public ResponseEntity<byte[]> exportVehicles() {
        return csv("transport-vehicles.csv", ledgerService.exportVehiclesCsv());
    }

    @GetMapping("/vehicles/template")
    @PreAuthorize("hasAuthority('resource:transport:create')")
    public ResponseEntity<byte[]> vehicleTemplate() {
        return csv("transport-vehicle-template.csv", ledgerService.vehicleTemplateCsv());
    }

    @PostMapping("/vehicles/import")
    @PreAuthorize("hasAuthority('resource:transport:create')")
    public ApiResult<Integer> importVehicles(@RequestParam("file") MultipartFile file) {
        return ApiResult.ok(ledgerService.importVehicles(file));
    }

    @PostMapping("/vehicles")
    @PreAuthorize("hasAuthority('resource:transport:create')")
    public ApiResult<Long> addVehicle(@RequestBody TransportVehicle request) {
        return ApiResult.ok(ledgerService.saveVehicle(request));
    }

    @PutMapping("/vehicles")
    @PreAuthorize("hasAuthority('resource:transport:edit')")
    public ApiResult<Long> editVehicle(@RequestBody TransportVehicle request) {
        return ApiResult.ok(ledgerService.saveVehicle(request));
    }

    @DeleteMapping("/vehicles/{id}")
    @PreAuthorize("hasAuthority('resource:transport:edit')")
    public ApiResult<Void> deleteVehicle(@PathVariable Long id) {
        ledgerService.deleteVehicle(id);
        return ApiResult.ok();
    }

    @GetMapping("/drivers")
    @PreAuthorize("hasAuthority('resource:ledger:view')")
    public ApiResult<List<TransportDriver>> drivers(@RequestParam(required = false) String keyword,
                                                    @RequestParam(required = false) String auditStatus) {
        return ApiResult.ok(ledgerService.listDrivers(keyword, auditStatus));
    }

    @PostMapping("/drivers")
    @PreAuthorize("hasAuthority('resource:transport:create')")
    public ApiResult<Long> addDriver(@RequestBody TransportDriver request) {
        return ApiResult.ok(ledgerService.saveDriver(request));
    }

    @PutMapping("/drivers")
    @PreAuthorize("hasAuthority('resource:transport:edit')")
    public ApiResult<Long> editDriver(@RequestBody TransportDriver request) {
        return ApiResult.ok(ledgerService.saveDriver(request));
    }

    @DeleteMapping("/drivers/{id}")
    @PreAuthorize("hasAuthority('resource:transport:edit')")
    public ApiResult<Void> deleteDriver(@PathVariable Long id) {
        ledgerService.deleteDriver(id);
        return ApiResult.ok();
    }

    @GetMapping("/drivers/export")
    @PreAuthorize("hasAuthority('resource:transport:export')")
    public ResponseEntity<byte[]> exportDrivers() {
        return csv("transport-drivers.csv", ledgerService.exportDriversCsv());
    }

    // ------------------------------------------------------------------ 审核

    @PostMapping("/audit")
    @PreAuthorize("#request.type() == 'org' ? hasAuthority('resource:org:audit')"
            + " : #request.type() == 'team' ? hasAuthority('resource:team:audit')"
            + " : #request.type() == 'staff' ? hasAuthority('resource:staff:audit')"
            + " : #request.type() == 'expert' ? hasAuthority('resource:expert:audit')"
            + " : hasAuthority('resource:transport:audit')")
    public ApiResult<Void> audit(@RequestBody AuditRequest request) {
        ledgerService.audit(request.type(), request.id(), request.approved(), request.remark());
        return ApiResult.ok();
    }

    private ResponseEntity<byte[]> csv(String fileName, String content) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content.getBytes(StandardCharsets.UTF_8));
    }
}
