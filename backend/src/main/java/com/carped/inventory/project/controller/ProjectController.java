package com.carped.inventory.project.controller;

import com.carped.inventory.common.web.PageResponse;
import com.carped.inventory.project.dto.Requests.*;
import com.carped.inventory.project.dto.Responses.*;
import com.carped.inventory.project.model.WorkStatus;
import com.carped.inventory.project.service.ProjectService;
import com.carped.inventory.project.service.WorkOrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1") @RequiredArgsConstructor
public class ProjectController {
    private final ProjectService projects;
    private final WorkOrderService workOrders;

    @GetMapping("/projects")
    public PageResponse<ProjectResponse> projects(@RequestParam(required = false) String q, @RequestParam(required = false) WorkStatus status,
                                                  @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return projects.search(q, status, page, size);
    }
    @GetMapping("/projects/{id}") public ProjectResponse project(@PathVariable Long id) { return projects.get(id); }
    @PostMapping("/projects") @ResponseStatus(HttpStatus.CREATED)
    public ProjectResponse createProject(@Valid @RequestBody ProjectRequest r) { return projects.create(r); }
    @PutMapping("/projects/{id}") public ProjectResponse updateProject(@PathVariable Long id, @Valid @RequestBody ProjectRequest r) { return projects.update(id, r); }
    @PutMapping("/projects/{id}/status") public ProjectResponse projectStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest r) { return projects.changeStatus(id, r.status()); }

    @GetMapping("/work-orders")
    public PageResponse<WorkOrderResponse> list(@RequestParam(required = false) Long projectId, @RequestParam(required = false) String q,
                                                @RequestParam(required = false) WorkStatus status,
                                                @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return workOrders.search(projectId, q, status, page, size);
    }
    @GetMapping("/work-orders/{id}") public WorkOrderResponse workOrder(@PathVariable Long id) { return workOrders.get(id); }
    @PostMapping("/work-orders") @ResponseStatus(HttpStatus.CREATED)
    public WorkOrderResponse create(@Valid @RequestBody WorkOrderRequest r) { return workOrders.create(r); }
    @PutMapping("/work-orders/{id}") public WorkOrderResponse update(@PathVariable Long id, @Valid @RequestBody WorkOrderRequest r) { return workOrders.update(id, r); }
    @PutMapping("/work-orders/{id}/status") public WorkOrderResponse status(@PathVariable Long id, @Valid @RequestBody StatusRequest r) { return workOrders.changeStatus(id, r.status()); }
    @PutMapping("/work-orders/{id}/team") public WorkOrderResponse team(@PathVariable Long id, @Valid @RequestBody TeamRequest r) { return workOrders.setTeam(id, r); }
    @PostMapping("/work-orders/{id}/requests") @ResponseStatus(HttpStatus.CREATED)
    public ToolRequestResponse request(@PathVariable Long id, @Valid @RequestBody ToolRequestCreate r) { return workOrders.addRequest(id, r); }
    @PostMapping("/work-order-requests/{id}/{action}")
    public ToolRequestResponse decide(@PathVariable Long id, @PathVariable String action) { return workOrders.decide(id, action); }
}
