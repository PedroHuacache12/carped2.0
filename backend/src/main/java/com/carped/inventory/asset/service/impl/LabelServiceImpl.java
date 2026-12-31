package com.carped.inventory.asset.service.impl;

import com.carped.inventory.asset.dto.LabelRequest;
import com.carped.inventory.asset.dto.LocationLabelRequest;
import com.carped.inventory.location.dto.LocationDetail;
import com.carped.inventory.location.service.LocationService;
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
    private final LocationService locations;

    /** Lo que lleva una etiqueta: el código corto, el texto principal, una línea al pie y el QR. */
    private record Item(String code, String title, String footer, BitMatrix qr) {}

    @Transactional(readOnly = true)
    public List<LabelTemplateResponse> templates() {
        return templates.findByActiveTrueOrderById().stream().map(t -> new LabelTemplateResponse(t.getId(), t.getName(), t.getColumns(), t.getRows())).toList();
    }

    @Transactional(readOnly = true)
    public byte[] pdf(LabelRequest req) {
        LabelTemplate t = template(req.templateId());
        Map<Long, Asset> byId = new HashMap<>();
        assets.findAllById(req.assetIds()).forEach(a -> byId.put(a.getId(), a));
        List<Asset> ordered = new ArrayList<>();
        for (Long id : req.assetIds()) {
            Asset a = byId.get(id);
            if (a == null) throw new NotFoundException("Herramienta no encontrada: " + id);
            for (int i = 0; i < (req.copies() == null ? 1 : req.copies()); i++) ordered.add(a);
        }
        List<Item> items = ordered.stream().map(a -> new Item(a.getCode(), a.getName(), "CARPED SAC", qr.matrix(a.getPublicId()))).toList();
        return render(t, items, req.mark());
    }

    /** Etiquetas de estantes y ubicaciones: QR que abre lo que contiene, código grande y la ruta para ubicarla a simple vista. */
    @Transactional(readOnly = true)
    public byte[] locationPdf(LocationLabelRequest req) {
        LabelTemplate t = template(req.templateId());
        List<LocationDetail> list = locations.details(req.locationIds());
        if (list.size() != new HashSet<>(req.locationIds()).size()) throw new NotFoundException("Alguna ubicación no existe");
        List<Item> items = new ArrayList<>();
        for (LocationDetail l : list) {
            String[] parts = l.path().split(" › ");          // al pie, el lugar que la contiene (Altillo 1): la ruta entera no cabe
            String parent = parts.length > 1 ? "En " + parts[parts.length - 2] : (l.typeName() == null ? "" : l.typeName());
            for (int i = 0; i < (req.copies() == null ? 1 : req.copies()); i++) items.add(new Item(l.code(), l.name(), parent, qr.matrix(qr.locationUrl(l.publicId()))));
        }
        return render(t, items, req.mark());
    }

    private LabelTemplate template(Long id) {
        return templates.findById(id).filter(LabelTemplate::isActive).orElseThrow(() -> new NotFoundException("Plantilla no encontrada: " + id));
    }

    private byte[] render(LabelTemplate t, List<Item> ordered, String markOrNull) {
        if (ordered.isEmpty()) throw new BusinessException("NO_LABELS", "No hay etiquetas para generar");
        String mark = markOrNull == null ? "QR" : markOrNull;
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
                drawLabel(cb, bold, regular, ordered.get(i), mark, x, yTop - mm(t.getLabelHeightMm()), mm(t.getLabelWidthMm()), mm(t.getLabelHeightMm()));
            }
            doc.close();
            return out.toByteArray();
        } catch (Exception e) { throw new IllegalStateException("No se pudo generar el PDF de etiquetas", e); }
    }

    private void drawLabel(PdfContentByte cb, BaseFont bold, BaseFont regular, Item a, String mark, float x, float y, float w, float h) {
        if ("CODE128".equals(mark)) { drawBarcodeLabel(cb, bold, regular, a, x, y, w, h); return; }
        float pad = Math.min(w, h) * 0.06f;
        float size = Math.min(h - 2 * pad, w * 0.5f);
        // QR: URL pública. Data Matrix: solo el código (HER-000123 o ALT1-E03), así el símbolo es el más pequeño posible.
        BitMatrix m = "DATAMATRIX".equals(mark) ? dataMatrix(a.code()) : a.qr();
        int n = m.getWidth(), quiet = 2;
        float module = size / (n + 2 * quiet);
        float qx = x + pad, qy = y + (h - size) / 2;
        cb.setColorFill(java.awt.Color.BLACK);
        for (int r = 0; r < n; r++)
            for (int c = 0; c < m.getHeight(); c++)
                if (m.get(c, r)) cb.rectangle(qx + (c + quiet) * module, qy + size - (r + quiet + 1) * module, module, module);
        cb.fill();

        float tx = qx + size + pad, tw = x + w - pad - tx;
        float codeSize = Math.max(7, Math.min(14, h * 0.2f));
        codeSize = Math.min(codeSize, codeSize * tw / bold.getWidthPoint(a.code(), codeSize)); // que el código siempre quepa
        float nameSize = Math.max(5.5f, codeSize * 0.62f);
        float ty = y + h - pad - codeSize;
        cb.beginText();
        cb.setFontAndSize(bold, codeSize); cb.setTextMatrix(tx, ty); cb.showText(a.code());
        cb.setFontAndSize(regular, nameSize);
        for (String line : wrap(regular, a.title(), nameSize, tw, h < 20 * MM ? 2 : 3)) { ty -= nameSize * 1.2f; cb.setTextMatrix(tx, ty); cb.showText(line); }
        if (h >= 20 * MM && !a.footer().isEmpty()) {
            float fs = nameSize * 0.85f;
            cb.setFontAndSize(bold, fs); cb.setTextMatrix(tx, y + pad); cb.showText(wrap(bold, a.footer(), fs, tw, 1).get(0));
        }
        cb.endText();
    }

    /** Code 128 (franja de barras con el código): para herramientas angostas donde no cabe un QR. */
    private void drawBarcodeLabel(PdfContentByte cb, BaseFont bold, BaseFont regular, Item a, float x, float y, float w, float h) {
        float pad = Math.min(w, h) * 0.06f;
        BitMatrix m = code128(a.code());
        int n = m.getWidth(), quiet = 10;                       // 10 módulos de silencio a cada lado, como exige el estándar
        float module = (w - 2 * pad) / (n + 2 * quiet);
        float barsH = h * 0.42f;
        float bx = x + pad + quiet * module, by = y + h - pad - barsH;
        cb.setColorFill(java.awt.Color.BLACK);
        for (int c = 0; c < n; c++) if (m.get(c, 0)) cb.rectangle(bx + c * module, by, module, barsH);
        cb.fill();

        float codeSize = Math.max(6, Math.min(12, h * 0.2f));
        float nameSize = Math.max(5, codeSize * 0.62f);
        float cx = x + w / 2, ty = by - codeSize * 1.05f;
        cb.beginText();
        cb.setFontAndSize(bold, codeSize);
        cb.showTextAligned(com.lowagie.text.Element.ALIGN_CENTER, a.code(), cx, ty, 0);
        cb.setFontAndSize(regular, nameSize);
        int lines = h >= 22 * MM ? 2 : 1;
        for (String line : wrap(regular, a.title(), nameSize, w - 2 * pad, lines)) {
            ty -= nameSize * 1.2f;
            if (ty < y + pad * 0.5f) break;
            cb.showTextAligned(com.lowagie.text.Element.ALIGN_CENTER, line, cx, ty, 0);
        }
        cb.endText();
    }

    static BitMatrix code128(String content) {
        return new com.google.zxing.oned.Code128Writer().encode(content, com.google.zxing.BarcodeFormat.CODE_128, 0, 1);
    }

    static BitMatrix dataMatrix(String content) {
        return new com.google.zxing.datamatrix.DataMatrixWriter().encode(content, com.google.zxing.BarcodeFormat.DATA_MATRIX, 0, 0);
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
