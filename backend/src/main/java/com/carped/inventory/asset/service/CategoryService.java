package com.carped.inventory.asset.service;

import com.carped.inventory.asset.dto.*;
import java.util.List;

public interface CategoryService {
    List<CategoryResponse> list();
    CategoryResponse create(CategoryRequest request);
    CategoryResponse update(Long id, CategoryRequest request);
    void deactivate(Long id);
}
