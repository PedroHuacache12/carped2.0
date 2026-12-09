package com.carped.inventory.project.service;

import com.carped.inventory.common.web.PageResponse;
import com.carped.inventory.project.dto.Requests.*;
import com.carped.inventory.project.dto.Responses.ProjectResponse;
import com.carped.inventory.project.model.WorkStatus;

public interface ProjectService {
    PageResponse<ProjectResponse> search(String q, WorkStatus status, int page, int size);
    ProjectResponse get(Long id);
    ProjectResponse create(ProjectRequest req);
    ProjectResponse update(Long id, ProjectRequest req);
    ProjectResponse changeStatus(Long id, WorkStatus status);
}
