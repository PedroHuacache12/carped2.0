package com.carped.inventory.hr.service;

import com.carped.inventory.common.web.PageResponse;
import com.carped.inventory.hr.dto.*;
import com.carped.inventory.hr.model.EmployeeStatus;

public interface EmployeeService {
    PageResponse<EmployeeResponse> search(String q, EmployeeStatus status, int page, int size);
    EmployeeResponse get(Long id);
    EmployeeResponse create(EmployeeRequest request);
    EmployeeResponse update(Long id, EmployeeRequest request);
    EmployeeResponse changeStatus(Long id, EmployeeStatusRequest request);
}
