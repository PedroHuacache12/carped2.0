package com.carped.inventory.project.service.impl;

import com.carped.inventory.asset.repository.AssetRepository;
import com.carped.inventory.asset.repository.AssetCategoryRepository;
import com.carped.inventory.common.audit.AuditService;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.common.security.CurrentUser;
import com.carped.inventory.common.web.PageResponse;
import com.carped.inventory.hr.model.Employee;
import com.carped.inventory.hr.model.EmployeeStatus;
import com.carped.inventory.hr.repository.EmployeeRepository;
import com.carped.inventory.project.dto.Requests.*;
import com.carped.inventory.project.dto.Responses.*;
import com.carped.inventory.project.model.*;
import com.carped.inventory.project.repository.*;
import com.carped.inventory.project.service.WorkOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;
import java.util.*;

@Service @RequiredArgsConstructor @Transactional
class WorkOrderServiceImpl implements WorkOrderService {
    private final WorkOrderRepository repo;
    private final ProjectRepository projects;
    private final WorkOrderAssetRepository requests;
    private final WorkQueryRepository queries;
    private final EmployeeRepository employees;
    private final AssetRepository assets;
    private final AssetCategoryRepository categories;
    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final CurrentUser user;

    @Override @Transactional(readOnly = true) @PreAuthorize("hasAuthority('workorder:read')")
    public PageResponse<WorkOrderResponse> search(Long projectId, String q, WorkStatus status, int page, int size) {
        String text = q == null || q.isBlank() ? null : q.trim();
        return PageResponse.of(repo.search(projectId, status, text, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100))), w -> dto(w, false));
    }

    @Override @Transactional(readOnly = true) @PreAuthorize("hasAuthority('workorder:read')")
    public WorkOrderResponse get(Long id) { return dto(find(id), true); }

    @Override @PreAuthorize("hasAuthority('workorder:write')")
    public WorkOrderResponse create(WorkOrderRequest req) {
        Project p = projects.findById(req.projectId()).orElseThrow(() -> new NotFoundException("Obra no encontrada: " + req.projectId()));
        if (p.getStatus().terminal()) throw new BusinessException("PROJECT_CLOSED", "La obra está finalizada o cancelada");
        WorkOrder w = new WorkOrder();
        w.setProjectId(p.getId());
        copy(w, req);
        repo.saveAndFlush(w);
        audit.created("work_order", w.getId(), snapshot(w));
        return dto(w, true);
    }

    @Override @PreAuthorize("hasAuthority('workorder:write')")
    public WorkOrderResponse update(Long id, WorkOrderRequest req) {
        WorkOrder w = find(id);
        if (w.getStatus().terminal()) throw new BusinessException("WORK_CLOSED", "Un trabajo finalizado o cancelado no se edita");
        if (!w.getProjectId().equals(req.projectId())) throw new BusinessException("PROJECT_FIXED", "Un trabajo no cambia de obra");
        Map<String, Object> before = snapshot(w);
        copy(w, req);
        repo.flush();
        audit.updated("work_order", id, before, snapshot(w));
        return dto(w, true);
    }

    @Override @PreAuthorize("hasAuthority('workorder:write')")
    public WorkOrderResponse changeStatus(Long id, WorkStatus status) {
        WorkOrder w = find(id);
        if (!w.getStatus().next().contains(status))
            throw new BusinessException("INVALID_TRANSITION", "No se puede pasar de " + w.getStatus() + " a " + status);
        if (status == WorkStatus.IN_PROGRESS) {
            if (projects.findById(w.getProjectId()).orElseThrow().getStatus() != WorkStatus.IN_PROGRESS)
                throw new BusinessException("PROJECT_NOT_ACTIVE", "Inicie la obra antes de iniciar sus trabajos");
            if (w.getStartedAt() == null) w.setStartedAt(OffsetDateTime.now());
        }
        if (status.terminal()) {
            if (repo.countOpenCustodies(id) > 0)
                throw new BusinessException("WORK_HAS_OPEN_CUSTODY", "Aún hay herramientas de este trabajo sin devolver");
            requests.cancelPending(id);
            w.setFinishedAt(OffsetDateTime.now());
        }
        Map<String, Object> before = snapshot(w);
        w.setStatus(status);
        repo.flush();
        audit.updated("work_order", id, before, snapshot(w));
        return dto(w, true);
    }

    @Override @PreAuthorize("hasAuthority('workorder:write')")
    public WorkOrderResponse setTeam(Long id, TeamRequest req) {
        WorkOrder w = find(id);
        if (w.getStatus().terminal()) throw new BusinessException("WORK_CLOSED", "El trabajo está cerrado");
        Set<Long> ids = new LinkedHashSet<>(req.employeeIds());
        for (Long e : ids) {
            Employee emp = employees.findById(e).orElseThrow(() -> new NotFoundException("Trabajador no encontrado: " + e));
            if (emp.getStatus() != EmployeeStatus.ACTIVE) throw new BusinessException("EMPLOYEE_INACTIVE", emp.getFullName() + " está inactivo");
        }
        jdbc.update("delete from work_order_employee where work_order_id = ?", id);
        for (Long e : ids) jdbc.update("insert into work_order_employee(work_order_id, employee_id) values (?, ?)", id, e);
        audit.other("work_order", id, "OTHER", Map.of("team", ids));
        return dto(w, true);
    }

    @Override @PreAuthorize("hasAuthority('workorder:request')")
    public ToolRequestResponse addRequest(Long workOrderId, ToolRequestCreate req) {
        WorkOrder w = find(workOrderId);
        if (w.getStatus() != WorkStatus.PLANNED && w.getStatus() != WorkStatus.IN_PROGRESS)
            throw new BusinessException("WORK_NOT_OPEN", "Solo se piden herramientas para trabajos planificados o en curso");
        if ((req.assetId() == null) == (req.categoryId() == null))
            throw new BusinessException("INVALID_REQUEST", "Indique una herramienta concreta o una categoría (no ambas)");
        WorkOrderAsset r = new WorkOrderAsset();
        r.setWorkOrderId(workOrderId); r.setRequestedBy(user.id());
        if (req.assetId() != null) {
            if (!assets.existsById(req.assetId())) throw new NotFoundException("Herramienta no encontrada: " + req.assetId());
            r.setAssetId(req.assetId());   // una herramienta concreta se pide de a una
        } else {
            if (!categories.existsById(req.categoryId())) throw new NotFoundException("Categoría no encontrada: " + req.categoryId());
            r.setCategoryId(req.categoryId());
            r.setQuantity(req.quantity() == null ? 1 : req.quantity());
        }
        requests.saveAndFlush(r);
        audit.other("work_order", workOrderId, "OTHER", Map.of("request", "CREATED", "requestId", r.getId(), "assetId", String.valueOf(r.getAssetId()), "categoryId", String.valueOf(r.getCategoryId())));
        return queries.request(r.getId());
    }

    @Override @PreAuthorize("hasAuthority('workorder:approve')")
    public ToolRequestResponse decide(Long requestId, String action) {
        WorkOrderAsset r = requests.findById(requestId).orElseThrow(() -> new NotFoundException("Solicitud no encontrada: " + requestId));
        switch (action) {
            case "approve" -> {
                requireStatus(r, "SOLICITADO");
                if (r.getAssetId() != null && requests.countAvailable(r.getAssetId()) == 0)
                    throw new BusinessException("ASSET_NOT_AVAILABLE", "La herramienta no está disponible para aprobarla");
                r.setStatus("APROBADO"); r.setApprovedBy(user.id());
            }
            case "reject" -> { requireStatus(r, "SOLICITADO"); r.setStatus("RECHAZADO"); r.setApprovedBy(user.id()); }
            case "cancel" -> {
                if (!r.getStatus().equals("SOLICITADO") && !r.getStatus().equals("APROBADO"))
                    throw new BusinessException("INVALID_TRANSITION", "Solo se cancela una solicitud pendiente o aprobada sin entregar");
                r.setStatus("CANCELADO");
            }
            default -> throw new BusinessException("INVALID_ACTION", "Acción desconocida: " + action);
        }
        requests.flush();
        audit.other("work_order", r.getWorkOrderId(), "OTHER", Map.of("request", action.toUpperCase(), "requestId", requestId));
        return queries.request(requestId);
    }

    private static void requireStatus(WorkOrderAsset r, String expected) {
        if (!r.getStatus().equals(expected)) throw new BusinessException("INVALID_TRANSITION", "La solicitud ya está " + r.getStatus());
    }

    private WorkOrder find(Long id) { return repo.findById(id).orElseThrow(() -> new NotFoundException("Trabajo no encontrado: " + id)); }

    private void copy(WorkOrder w, WorkOrderRequest r) {
        if (r.leadId() != null && !employees.existsById(r.leadId())) throw new NotFoundException("Responsable no encontrado: " + r.leadId());
        w.setName(r.name().trim()); w.setDescription(r.description()); w.setScheduledFor(r.scheduledFor()); w.setLeadId(r.leadId()); w.setNotes(r.notes());
    }

    private Map<String, Object> snapshot(WorkOrder w) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("projectId", w.getProjectId()); m.put("name", w.getName()); m.put("description", w.getDescription()); m.put("scheduledFor", w.getScheduledFor());
        m.put("leadId", w.getLeadId()); m.put("status", w.getStatus().name()); m.put("notes", w.getNotes());
        return m;
    }

    private WorkOrderResponse dto(WorkOrder w, boolean full) {
        return new WorkOrderResponse(w.getId(), w.getCode(), w.getProjectId(), queries.projectName(w.getProjectId()), w.getName(), w.getDescription(),
                w.getScheduledFor(), w.getStartedAt(), w.getFinishedAt(), w.getLeadId(), queries.employeeName(w.getLeadId()), w.getStatus(), w.getNotes(),
                full ? queries.team(w.getId()) : List.of(), full ? queries.requests(w.getId()) : List.of(), repo.countOpenCustodies(w.getId()));
    }
}
