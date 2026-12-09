package com.carped.inventory.project.service.impl;

import com.carped.inventory.common.audit.AuditService;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.common.web.PageResponse;
import com.carped.inventory.hr.repository.EmployeeRepository;
import com.carped.inventory.project.dto.Requests.ProjectRequest;
import com.carped.inventory.project.dto.Responses.ProjectResponse;
import com.carped.inventory.project.model.Project;
import com.carped.inventory.project.model.WorkStatus;
import com.carped.inventory.project.repository.ProjectRepository;
import com.carped.inventory.project.repository.WorkOrderRepository;
import com.carped.inventory.project.repository.WorkQueryRepository;
import com.carped.inventory.project.service.ProjectService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.LinkedHashMap;
import java.util.Map;

@Service @RequiredArgsConstructor @Transactional
class ProjectServiceImpl implements ProjectService {
    private final ProjectRepository repo;
    private final WorkOrderRepository workOrders;
    private final WorkQueryRepository queries;
    private final EmployeeRepository employees;
    private final AuditService audit;

    @Override @Transactional(readOnly = true) @PreAuthorize("hasAuthority('project:read')")
    public PageResponse<ProjectResponse> search(String q, WorkStatus status, int page, int size) {
        String text = q == null || q.isBlank() ? null : q.trim();
        return PageResponse.of(repo.search(status, text, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100))), this::dto);
    }

    @Override @Transactional(readOnly = true) @PreAuthorize("hasAuthority('project:read')")
    public ProjectResponse get(Long id) { return dto(find(id)); }

    @Override @PreAuthorize("hasAuthority('project:write')")
    public ProjectResponse create(ProjectRequest req) {
        Project p = new Project();
        copy(p, req);
        repo.saveAndFlush(p);
        audit.created("project", p.getId(), snapshot(p));
        return dto(p);
    }

    @Override @PreAuthorize("hasAuthority('project:write')")
    public ProjectResponse update(Long id, ProjectRequest req) {
        Project p = find(id);
        if (p.getStatus().terminal()) throw new BusinessException("PROJECT_CLOSED", "Una obra finalizada o cancelada no se edita");
        Map<String, Object> before = snapshot(p);
        copy(p, req);
        repo.flush();
        audit.updated("project", id, before, snapshot(p));
        return dto(p);
    }

    @Override @PreAuthorize("hasAuthority('project:write')")
    public ProjectResponse changeStatus(Long id, WorkStatus status) {
        Project p = find(id);
        if (!p.getStatus().next().contains(status))
            throw new BusinessException("INVALID_TRANSITION", "No se puede pasar de " + p.getStatus() + " a " + status);
        if (status.terminal() && workOrders.countOpen(id) > 0)
            throw new BusinessException("PROJECT_HAS_OPEN_WORK", "La obra tiene trabajos sin cerrar: finalícelos o cancélelos primero");
        Map<String, Object> before = snapshot(p);
        p.setStatus(status);
        repo.flush();
        audit.updated("project", id, before, snapshot(p));
        return dto(p);
    }

    private Project find(Long id) { return repo.findById(id).orElseThrow(() -> new NotFoundException("Obra no encontrada: " + id)); }

    private void copy(Project p, ProjectRequest r) {
        if (r.managerId() != null && !employees.existsById(r.managerId())) throw new NotFoundException("Responsable no encontrado: " + r.managerId());
        if (r.startsOn() != null && r.endsOn() != null && r.endsOn().isBefore(r.startsOn()))
            throw new BusinessException("INVALID_DATES", "La fecha de fin es anterior a la de inicio");
        p.setName(r.name().trim()); p.setClient(r.client()); p.setAddress(r.address()); p.setManagerId(r.managerId());
        p.setStartsOn(r.startsOn()); p.setEndsOn(r.endsOn()); p.setNotes(r.notes());
    }

    private Map<String, Object> snapshot(Project p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", p.getName()); m.put("client", p.getClient()); m.put("address", p.getAddress()); m.put("managerId", p.getManagerId());
        m.put("startsOn", p.getStartsOn()); m.put("endsOn", p.getEndsOn()); m.put("status", p.getStatus().name()); m.put("notes", p.getNotes());
        return m;
    }

    private ProjectResponse dto(Project p) {
        return new ProjectResponse(p.getId(), p.getCode(), p.getName(), p.getClient(), p.getAddress(), p.getManagerId(), queries.employeeName(p.getManagerId()),
                p.getStartsOn(), p.getEndsOn(), p.getStatus(), p.getNotes(), workOrders.countOpen(p.getId()));
    }
}
