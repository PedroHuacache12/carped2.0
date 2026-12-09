package com.carped.inventory.storage.service.impl;

import com.carped.inventory.asset.repository.AssetRepository;
import com.carped.inventory.common.audit.AuditService;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.common.security.CurrentUser;
import com.carped.inventory.storage.dto.AttachmentResponse;
import com.carped.inventory.storage.model.Attachment;
import com.carped.inventory.storage.repository.AttachmentRepository;
import com.carped.inventory.storage.service.AttachmentService;
import com.carped.inventory.storage.service.FileStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service @RequiredArgsConstructor @Transactional
public class AttachmentServiceImpl implements AttachmentService {
    private final AttachmentRepository repo;
    private final AssetRepository assets;
    private final FileStorage storage;
    private final AuditService audit;
    private final CurrentUser current;

    public AttachmentResponse uploadToAsset(Long assetId, MultipartFile file) {
        if (!assets.existsById(assetId)) throw new NotFoundException("Herramienta no encontrada: " + assetId);
        if (file.isEmpty()) throw new BusinessException("EMPTY_FILE", "El archivo está vacío");
        byte[] bytes;
        try { bytes = file.getBytes(); } catch (IOException e) { throw new UncheckedIOException(e); }
        String mime = sniff(bytes);                       // no se confía en el Content-Type que declara el cliente
        if (mime == null) throw new BusinessException("FILE_TYPE_NOT_ALLOWED", "Solo se aceptan imágenes JPG, PNG, WEBP o PDF");

        String key = "assets/" + assetId + "/" + UUID.randomUUID();
        storage.store(key, bytes);
        Attachment a = new Attachment();
        a.setOwnerType("ASSET"); a.setOwnerId(assetId); a.setStorageKey(key);
        a.setFileName(safeName(file.getOriginalFilename())); a.setMimeType(mime); a.setSizeBytes(bytes.length);
        a.setSha256(sha256(bytes)); a.setUploadedBy(current.id());
        repo.saveAndFlush(a);
        audit.other("asset", assetId, "OTHER", Map.of("attachmentAdded", a.getFileName(), "attachmentId", a.getId()));
        return dto(a);
    }

    @Transactional(readOnly = true)
    public List<AttachmentResponse> listForAsset(Long assetId) {
        if (!assets.existsById(assetId)) throw new NotFoundException("Herramienta no encontrada: " + assetId);
        return repo.findByOwnerTypeAndOwnerIdOrderByIdDesc("ASSET", assetId).stream().map(this::dto).toList();
    }

    @Transactional(readOnly = true)
    public Attachment metadata(Long id) { return repo.findById(id).orElseThrow(() -> new NotFoundException("Adjunto no encontrado: " + id)); }

    /** Quita el adjunto de la herramienta (el archivo queda en disco; la auditoría conserva quién y cuándo). */
    public void delete(Long id) {
        Attachment a = metadata(id);
        repo.delete(a);
        audit.other("asset", a.getOwnerId(), "OTHER", Map.of("attachmentRemoved", a.getFileName(), "attachmentId", a.getId()));
    }

    public byte[] content(Attachment a) { return storage.read(a.getStorageKey()); }

    /** Tipo real a partir de los primeros bytes. */
    static String sniff(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return "image/jpeg";
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return "image/png";
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return "image/webp";
        if (b.length >= 5 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F' && b[4] == '-') return "application/pdf";
        return null;
    }
    private static String safeName(String n) {
        String s = n == null ? "archivo" : n.replaceAll("[\\\\/\\p{Cntrl}]", "_");
        return s.length() > 150 ? s.substring(s.length() - 150) : s;
    }
    private static String sha256(byte[] b) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b)); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private AttachmentResponse dto(Attachment a) { return new AttachmentResponse(a.getId(), a.getFileName(), a.getMimeType(), a.getSizeBytes(), a.getUploadedAt()); }
}
