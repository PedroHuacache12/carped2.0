package com.carped.inventory.storage.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.OffsetDateTime;

@Entity @Getter @Setter
public class Attachment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "owner_type", nullable = false) private String ownerType;
    @Column(name = "owner_id", nullable = false) private Long ownerId;
    @Column(name = "storage_key", nullable = false, unique = true) private String storageKey;
    @Column(name = "file_name", nullable = false) private String fileName;
    @Column(name = "mime_type", nullable = false) private String mimeType;
    @Column(name = "size_bytes", nullable = false) private long sizeBytes;
    private String sha256;
    @Column(name = "uploaded_by") private Long uploadedBy;
    @org.hibernate.annotations.Generated(event = org.hibernate.generator.EventType.INSERT)
    @Column(name = "uploaded_at", insertable = false, updatable = false) private OffsetDateTime uploadedAt;
}
