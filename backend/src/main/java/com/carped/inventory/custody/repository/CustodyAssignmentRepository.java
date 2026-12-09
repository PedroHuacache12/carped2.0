package com.carped.inventory.custody.repository;

import com.carped.inventory.custody.model.CustodyAssignment;
import com.carped.inventory.custody.model.Enums.CustodyStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface CustodyAssignmentRepository extends JpaRepository<CustodyAssignment, Long> {
    List<CustodyAssignment> findByAssetIdInAndStatusIn(Collection<Long> assetIds, Collection<CustodyStatus> statuses);
    List<CustodyAssignment> findByDeliveryDocumentId(Long documentId);
    List<CustodyAssignment> findByClosingDocumentId(Long documentId);
}
