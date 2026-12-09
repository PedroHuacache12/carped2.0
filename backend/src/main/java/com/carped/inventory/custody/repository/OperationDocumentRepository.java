package com.carped.inventory.custody.repository;

import com.carped.inventory.custody.model.OperationDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;

public interface OperationDocumentRepository extends JpaRepository<OperationDocument, Long> {
    Optional<OperationDocument> findByCreatedByAndIdempotencyKey(Long createdBy, String idempotencyKey);

    @Query(value = "select nextval('operation_document_seq')", nativeQuery = true)
    long nextNumber();

    @Query(value = "select count(*) from work_order where id = :id", nativeQuery = true)
    long countWorkOrder(Long id);
}
