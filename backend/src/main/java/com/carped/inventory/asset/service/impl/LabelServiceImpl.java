package com.carped.inventory.asset.service.impl;

import com.carped.inventory.asset.dto.LabelRequest;
import com.carped.inventory.asset.dto.LabelTemplateResponse;
import com.carped.inventory.asset.model.Asset;
import com.carped.inventory.asset.model.LabelTemplate;
import com.carped.inventory.asset.repository.AssetRepository;
import com.carped.inventory.asset.repository.LabelTemplateRepository;
import com.carped.inventory.asset.service.LabelService;
import com.carped.inventory.asset.service.QrService;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.common.exception.NotFoundException;
import com.google.zxing.common.BitMatrix;
import com.lowagie.text.Document;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.*;

/** Etiquetas imprimibles: QR vectorial (nítido a cualquier tamaño) + código + nombre. Plantillas en la tabla label_template. */
@Service @RequiredArgsConstructor
public class LabelServiceImpl implements LabelService {
    private static final float MM = 72f / 25.4f;
    private final LabelTemplateRepository templates;
    private final AssetRepository assets;
    private final QrService qr;

    @Transactional(readOnly = true)
    public List<LabelTemplateResponse> templates() {
        return templates.findByActiveTrueOrderById().stream().map(t -> new LabelTemplateResponse(t.getId(), t.getName(), t.getColumns(), t.getRows())).toList();
    }

    @Transactional(readOnly = true)
    public byte[] pdf(LabelRequest req) {
        LabelTemplate t = templates.findById(req.templateId()).filter(LabelTemplate::isActive)
                .orElseThrow(() -> new NotFoundException("Plantilla no encontrada: " + req.templateId()));
        Map<Long, Asset> byId = new HashMap<>();
        assets.findAllById(req.assetIds()).forEach(a -> byId.put(a.getId(), a));
        List<Asset> ordered = new ArrayList<>();
        for (Long id : req.assetIds()) {
            Asset a = byId.get(id);
            if (a == null) throw new NotFoundException("Herramienta no encontrada: " + id);
            for (int i = 0; i < (req.copies() == null ? 1 : req.copies()); i++) ordered.add(a);
        }
        if (ordered.isEmpty()) throw new BusinessException("NO_LABELS", "No hay etiquetas para generar");

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(new Rectangle(mm(t.getPageWidthMm()), mm(t.getPageHeightMm())), 0, 0, 0, 0);
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            doc.open();
            PdfContentByte cb = writer.getDirectContent();
            BaseFont bold = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.CP1252, false);
            BaseFont regular = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, false);
            int perPage = t.getColumns() * t.getRows();
            for (int i = 0; i < ordered.size(); i++) {
                if (i > 0 && i % perPage == 0) doc.newPage();
                int idx = i % perPage, col = idx % t.getColumns(), row = idx / t.getColumns();
                float x = mm(t.getMarginLeftMm()) + col * mm(t.getLabelWidthMm().add(t.getGapXMm()));
                float yTop = mm(t.getPageHeightMm()) - mm(t.getMarginTopMm()) - row * mm(t.getLabelHeightMm().add(t.getGapYMm()));
                drawLabel(cb, bold, regular, ordered.get(i), x, yTop - mm(t.getLabelHeightMm()), mm(t.getLabelWidthMm()), mm(t.getLabelHeightMm()));
            }
            doc.close();
            return out.toByteArray();
        } catch (Exception e) { throw new IllegalStateException("No se pudo generar el PDF de etiquetas", e); }
    }

    private void drawLabel(PdfContentByte cb, BaseFont bold, BaseFont regular, Asset a, float x, float y, float w, float h) {
        float pad = Math.min(w, h) * 0.06f;
        float qrSize = Math.min(h - 2 * pad, w * 0.5f);
        BitMatrix m = qr.matrix(a.getPublicId());
        int n = m.getWidth(), quiet = 2;
        float module = qrSize / (n + 2 * quiet);
        float qx = x + pad, qy = y + (h - qrSize) / 2;
        cb.setColorFill(java.awt.Color.BLACK);
        for (int r = 0; r < n; r++)
            for (int c = 0; c < n; c++)
                if (m.get(c, r)) cb.rectangle(qx + (c + quiet) * module, qy + qrSize - (r + quiet + 1) * module, module, module);
        cb.fill();

        float tx = qx + qrSize + pad, tw = x + w - pad - tx;
        float codeSize = Math.max(7, Math.min(14, h * 0.2f));
        float nameSize = Math.max(5.5f, codeSize * 0.62f);
        float ty = y + h - pad - codeSize;
        cb.beginText();
        cb.setFontAndSize(bold, codeSize); cb.setTextMatrix(tx, ty); cb.showText(a.getCode());
        cb.setFontAndSize(regular, nameSize);
        for (String line : wrap(regular, a.getName(), nameSize, tw, 3)) { ty -= nameSize * 1.2f; cb.setTextMatrix(tx, ty); cb.showText(line); }
        cb.setFontAndSize(bold, nameSize * 0.85f); cb.setTextMatrix(tx, y + pad); cb.showText("CARPED SAC");
        cb.endText();
    }

    private static List<String> wrap(BaseFont f, String text, float size, float maxWidth, int maxLines) {
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split("\\s+")) {
            String next = cur.length() == 0 ? word : cur + " " + word;
            if (f.getWidthPoint(next, size) <= maxWidth) cur = new StringBuilder(next);
            else { if (cur.length() > 0) lines.add(cur.toString()); cur = new StringBuilder(word); }
        }
        if (cur.length() > 0) lines.add(cur.toString());
        if (lines.size() > maxLines) {
            lines = new ArrayList<>(lines.subList(0, maxLines));
            String last = lines.get(maxLines - 1) + "…";
            while (f.getWidthPoint(last, size) > maxWidth && last.length() > 2) last = last.substring(0, last.length() - 2) + "…";
            lines.set(maxLines - 1, last);
        }
        return lines;
    }

    private static float mm(BigDecimal v) { return v.floatValue() * MM; }
}
