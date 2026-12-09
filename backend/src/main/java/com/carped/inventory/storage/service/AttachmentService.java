package com.carped.inventory.storage.service;

import com.carped.inventory.storage.dto.AttachmentResponse;
import com.carped.inventory.storage.model.Attachment;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

public interface AttachmentService {
    AttachmentResponse uploadToAsset(Long assetId, MultipartFile file);
    List<AttachmentResponse> listForAsset(Long assetId);
    Attachment metadata(Long id);
    void delete(Long id);
    byte[] content(Attachment attachment);
}
