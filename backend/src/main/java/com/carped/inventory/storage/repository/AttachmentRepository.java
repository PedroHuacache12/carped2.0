package com.carped.inventory.storage.repository;

import com.carped.inventory.storage.model.Attachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface AttachmentRepository extends JpaRepository<Attachment, Long> {
    List<Attachment> findByOwnerTypeAndOwnerIdOrderByIdDesc(String ownerType, Long ownerId);

    @Query(value = "select id from attachment where owner_type = :type and owner_id = :ownerId and mime_type like 'image/%' order by id desc limit 1", nativeQuery = true)
    Optional<Long> findLatestImage(@Param("type") String type, @Param("ownerId") Long ownerId);

    interface OwnerImage { Long getOwnerId(); Long getId(); }

    /** Última imagen de cada propietario en una sola consulta (para los listados). */
    @Query(value = "select distinct on (owner_id) owner_id as ownerId, id as id from attachment where owner_type = :type and owner_id in (:ids) and mime_type like 'image/%' order by owner_id, id desc", nativeQuery = true)
    List<OwnerImage> findLatestImages(@Param("type") String type, @Param("ids") java.util.Collection<Long> ids);
}
