package com.carped.inventory.asset.repository;

import com.carped.inventory.asset.model.AssetCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface AssetCategoryRepository extends JpaRepository<AssetCategory, Long> {
    List<AssetCategory> findByActiveTrueOrderByName();
    long countByParentIdAndActiveTrue(Long parentId);

    @Query(value = "select count(*) from asset where category_id = :id", nativeQuery = true)
    long countAssets(@Param("id") Long id);
}
