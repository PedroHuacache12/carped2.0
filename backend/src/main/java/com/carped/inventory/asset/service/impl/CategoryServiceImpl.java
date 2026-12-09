package com.carped.inventory.asset.service.impl;

import com.carped.inventory.asset.dto.*;
import com.carped.inventory.asset.model.AssetCategory;
import com.carped.inventory.asset.repository.AssetCategoryRepository;
import com.carped.inventory.asset.service.CategoryService;
import com.carped.inventory.common.audit.AuditService;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.common.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service @RequiredArgsConstructor @Transactional
public class CategoryServiceImpl implements CategoryService {
    private final AssetCategoryRepository repo;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public List<CategoryResponse> list() { return repo.findByActiveTrueOrderByName().stream().map(this::dto).toList(); }

    public CategoryResponse create(CategoryRequest req) {
        requireActiveParent(req.parentId());
        AssetCategory c = new AssetCategory();
        c.setName(req.name().trim()); c.setParentId(req.parentId());
        repo.saveAndFlush(c);
        audit.created("asset_category", c.getId(), snapshot(c));
        return dto(c);
    }

    public CategoryResponse update(Long id, CategoryRequest req) {
        AssetCategory c = find(id);
        requireActiveParent(req.parentId());
        for (Long up = req.parentId(); up != null; up = repo.findById(up).map(AssetCategory::getParentId).orElse(null))
            if (up.equals(id)) throw new BusinessException("CATEGORY_CYCLE", "Una categoría no puede ser hija de sí misma ni de sus descendientes");
        Map<String, Object> before = snapshot(c);
        c.setName(req.name().trim()); c.setParentId(req.parentId());
        repo.flush();
        audit.updated("asset_category", id, before, snapshot(c));
        return dto(c);
    }

    public void deactivate(Long id) {
        AssetCategory c = find(id);
        if (repo.countByParentIdAndActiveTrue(id) > 0) throw new BusinessException("CATEGORY_HAS_CHILDREN", "Desactive primero las subcategorías");
        if (repo.countAssets(id) > 0) throw new BusinessException("CATEGORY_HAS_ASSETS", "Hay herramientas en esta categoría: reasígnelas primero");
        c.setActive(false);
        repo.flush();
        audit.other("asset_category", id, "DEACTIVATE", Map.of("name", c.getName()));
    }

    private AssetCategory find(Long id) {
        AssetCategory c = repo.findById(id).orElseThrow(() -> new NotFoundException("Categoría no encontrada: " + id));
        if (!c.isActive()) throw new BusinessException("CATEGORY_INACTIVE", "La categoría está desactivada");
        return c;
    }
    private void requireActiveParent(Long parentId) { if (parentId != null) find(parentId); }
    private Map<String, Object> snapshot(AssetCategory c) { Map<String, Object> m = new LinkedHashMap<>(); m.put("name", c.getName()); m.put("parentId", c.getParentId()); return m; }
    private CategoryResponse dto(AssetCategory c) { return new CategoryResponse(c.getId(), c.getParentId(), c.getName()); }
}
