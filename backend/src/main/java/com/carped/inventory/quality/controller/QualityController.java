package com.carped.inventory.quality.controller;

import com.carped.inventory.common.web.PageResponse;
import com.carped.inventory.quality.dto.Requests.*;
import com.carped.inventory.quality.dto.Responses.*;
import com.carped.inventory.quality.service.IncidentService;
import com.carped.inventory.quality.service.MaintenanceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1") @RequiredArgsConstructor
public class QualityController {
    private final IncidentService incidents;
    private final MaintenanceService maintenance;

    @GetMapping("/incidents")
    public PageResponse<IncidentResponse> incidents(@RequestParam(required = false) String status, @RequestParam(required = false) String type, @RequestParam(required = false) Long assetId,
                                                    @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return incidents.list(status, type, assetId, page, Math.min(size, 100));
    }
    @GetMapping("/incidents/{id}") public IncidentResponse incident(@PathVariable Long id) { return incidents.get(id); }
    @PostMapping("/incidents") @ResponseStatus(HttpStatus.CREATED) public IncidentResponse report(@Valid @RequestBody IncidentReport r) { return incidents.report(r); }
    @PostMapping("/incidents/{id}/evaluate") public IncidentResponse evaluate(@PathVariable Long id, @Valid @RequestBody Evaluate r) { return incidents.evaluate(id, r); }
    @PostMapping("/assets/{id}/retire") @ResponseStatus(HttpStatus.NO_CONTENT) public void retire(@PathVariable Long id, @Valid @RequestBody Retire r) { incidents.retire(id, r); }

    @GetMapping("/inspections")
    public PageResponse<InspectionResponse> inspections(@RequestParam(required = false) Long assetId, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return incidents.inspections(assetId, page, Math.min(size, 100));
    }
    @PostMapping("/inspections") @ResponseStatus(HttpStatus.CREATED) public InspectionResponse inspect(@Valid @RequestBody InspectionRequest r) { return incidents.inspect(r); }

    @GetMapping("/maintenance")
    public PageResponse<MaintenanceResponse> maintenance(@RequestParam(required = false) String status, @RequestParam(required = false) Long assetId,
                                                         @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return maintenance.list(status, assetId, page, Math.min(size, 100));
    }
    @PostMapping("/maintenance") @ResponseStatus(HttpStatus.CREATED) public MaintenanceResponse start(@Valid @RequestBody MaintenanceStart r) { return maintenance.start(r); }
    @PostMapping("/maintenance/{id}/finish") public MaintenanceResponse finish(@PathVariable Long id, @Valid @RequestBody MaintenanceFinish r) { return maintenance.finish(id, r); }
    @PostMapping("/maintenance/{id}/cancel") public MaintenanceResponse cancel(@PathVariable Long id) { return maintenance.cancel(id); }
}
