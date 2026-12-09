package com.carped.inventory.hr.service.impl;

import com.carped.inventory.common.audit.AuditService;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.common.security.CurrentUser;
import com.carped.inventory.common.validation.DocumentType;
import com.carped.inventory.common.web.PageResponse;
import com.carped.inventory.hr.dto.*;
import com.carped.inventory.hr.model.Employee;
import com.carped.inventory.hr.model.EmployeeStatus;
import com.carped.inventory.hr.repository.EmployeeRepository;
import com.carped.inventory.hr.service.EmployeeService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

@Service @RequiredArgsConstructor @Transactional
public class EmployeeServiceImpl implements EmployeeService {
    private static final String DOC_PERMISSION = "employee:document:read";
    private final EmployeeRepository repo;
    private final AuditService audit;
    private final CurrentUser current;

    @Transactional(readOnly = true)
    public PageResponse<EmployeeResponse> search(String q, EmployeeStatus status, int page, int size) {
        String text = q == null || q.isBlank() ? null : q.trim();
        return PageResponse.of(repo.search(status, text, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100))), this::dto);
    }

    @Transactional(readOnly = true)
    public EmployeeResponse get(Long id) { return dto(find(id)); }

    public EmployeeResponse create(EmployeeRequest req) {
        Employee e = new Employee();
        copy(e, req, true);
        repo.saveAndFlush(e);
        audit.created("employee", e.getId(), snapshot(e));
        return dto(e);
    }

    public EmployeeResponse update(Long id, EmployeeRequest req) {
        Employee e = find(id);
        Map<String, Object> before = snapshot(e);
        copy(e, req, current.has(DOC_PERMISSION));
        repo.flush();
        audit.updated("employee", id, before, snapshot(e));
        return dto(e);
    }

    /** Un trabajador inactivo no recibe herramientas; no puede desactivarse con custodias abiertas (regla 5). */
    public EmployeeResponse changeStatus(Long id, EmployeeStatusRequest req) {
        Employee e = find(id);
        Map<String, Object> before = snapshot(e);
        if (req.status() == EmployeeStatus.INACTIVE) {
            if (repo.countOpenCustodies(id) > 0)
                throw new BusinessException("EMPLOYEE_HAS_OPEN_CUSTODY", "El trabajador tiene herramientas bajo custodia: devuélvalas o transfiéralas primero");
            e.setLeftOn(req.leftOn() != null ? req.leftOn() : LocalDate.now());
        } else {
            e.setLeftOn(null);
        }
        e.setStatus(req.status());
        repo.flush();
        audit.updated("employee", id, before, snapshot(e));
        return dto(e);
    }

    private Employee find(Long id) { return repo.findById(id).orElseThrow(() -> new NotFoundException("Trabajador no encontrado: " + id)); }

    private void copy(Employee e, EmployeeRequest r, boolean mayEditDocument) {
        String first = blank(r.firstName());
        if (first != null) {
            e.setFirstName(first); e.setPaternalSurname(blank(r.paternalSurname())); e.setMaternalSurname(blank(r.maternalSurname()));
            e.setFullName(String.join(" ", java.util.stream.Stream.of(first, e.getPaternalSurname(), e.getMaternalSurname()).filter(java.util.Objects::nonNull).toList()));
        } else {
            e.setFullName(r.fullName().trim());   // alternativa: solo nombre completo
            e.setFirstName(null); e.setPaternalSurname(null); e.setMaternalSurname(null);
        }
        e.setSex(blank(r.sex())); e.setEmail(blank(r.email())); e.setAddress(blank(r.address()));
        if (mayEditDocument && r.documentNumber() != null) {
            String n = DocumentType.normalize(r.documentNumber());
            e.setDocumentNumber(n); e.setDocumentType(n == null ? null : DocumentType.of(r.documentType()).name());
        }
        e.setJobTitle(r.jobTitle()); e.setArea(r.area()); e.setPhone(r.phone()); e.setHiredOn(r.hiredOn()); e.setNotes(r.notes());
    }

    private static String blank(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    private Map<String, Object> snapshot(Employee e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fullName", e.getFullName()); m.put("sex", e.getSex());
        m.put("documentNumber", e.getDocumentNumber() == null ? null : mask(e.getDocumentNumber()));   // la auditoría tampoco guarda el DNI completo
        m.put("jobTitle", e.getJobTitle()); m.put("area", e.getArea()); m.put("phone", e.getPhone());
        m.put("status", e.getStatus().name()); m.put("hiredOn", e.getHiredOn()); m.put("leftOn", e.getLeftOn()); m.put("notes", e.getNotes());
        return m;
    }

    private EmployeeResponse dto(Employee e) {
        String doc = e.getDocumentNumber() == null ? null : current.has(DOC_PERMISSION) ? e.getDocumentNumber() : mask(e.getDocumentNumber());
        return new EmployeeResponse(e.getId(), e.getCode(), e.getFullName(), e.getFirstName(), e.getPaternalSurname(), e.getMaternalSurname(), e.getSex(),
                e.getDocumentType(), doc, e.getJobTitle(), e.getArea(), e.getPhone(), e.getEmail(), e.getAddress(), e.getStatus(), e.getHiredOn(), e.getLeftOn(), e.getNotes());
    }

    static String mask(String doc) { return doc.length() <= 4 ? "****" : "****" + doc.substring(doc.length() - 4); }
}
