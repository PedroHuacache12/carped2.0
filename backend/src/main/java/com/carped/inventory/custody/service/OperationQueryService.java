package com.carped.inventory.custody.service;

import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.common.web.PageResponse;
import com.carped.inventory.custody.dto.Responses.*;
import com.carped.inventory.custody.repository.OperationQueryRepository;
import com.carped.inventory.custody.repository.OperationQueryRepository.PageData;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.io.ByteArrayOutputStream;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/** Consultas de comprobantes/custodias y el PDF del comprobante (sin interfaz: solo hay una implementación posible). */
@Service @RequiredArgsConstructor @Transactional(readOnly = true)
public class OperationQueryService {
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.of("America/Lima"));
    private final OperationQueryRepository repo;

    public Operation get(Long id) { return repo.find(id).orElseThrow(() -> new NotFoundException("Comprobante no encontrado")); }

    public PageResponse<OperationSummary> list(String type, String status, Long employeeId, int page, int size) {
        return page(repo.list(type, status, employeeId, page, size), page, size);
    }

    public PageResponse<Custody> custodies(String status, Long employeeId, boolean overdue, int page, int size) {
        return page(repo.custodies(status, employeeId, overdue, page, size), page, size);
    }

    private static <T> PageResponse<T> page(PageData<T> d, int page, int size) {
        return new PageResponse<>(d.items(), page, size, d.total(), (int) Math.ceil(d.total() / (double) size));
    }

    public byte[] receiptPdf(Long id) {
        Operation op = get(id);
        Map<String, Object> x = repo.receiptExtras(id);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 40, 40, 40, 40);
            PdfWriter.getInstance(doc, out);
            doc.open();
            Font h = new Font(Font.HELVETICA, 16, Font.BOLD), b = new Font(Font.HELVETICA, 10), bold = new Font(Font.HELVETICA, 10, Font.BOLD);
            doc.add(new Paragraph("CARPED SAC — Comprobante " + op.number(), h));
            doc.add(new Paragraph(title(op.type()) + " · estado: " + op.status() + (op.status().equals("ANULADO") ? " (ANULADO)" : ""), b));
            doc.add(new Paragraph("Fecha: " + FMT.format(op.createdAt()) + " · Registrado por: " + op.createdBy(), b));
            if (x.get("employee_name") != null)
                doc.add(new Paragraph("Trabajador: " + x.get("employee_name") + " (" + x.get("employee_code") + ")", bold));
            if (x.get("work_order") != null) doc.add(new Paragraph("Trabajo: " + x.get("work_order"), b));
            if (x.get("no_work_reason") != null) doc.add(new Paragraph("Motivo: " + x.get("no_work_reason"), b));
            if (op.notes() != null) doc.add(new Paragraph("Notas: " + op.notes(), b));
            doc.add(new Paragraph(" "));
            PdfPTable t = new PdfPTable(new float[]{2, 4, 2.5f, 2.5f, 2});
            t.setWidthPercentage(100);
            for (String c : new String[]{"Código", "Herramienta", "Desde", "Hacia", "Estado"}) t.addCell(new PdfPCell(new Phrase(c, bold)));
            for (Line l : op.lines()) {
                t.addCell(cell(l.assetCode(), b)); t.addCell(cell(l.assetName(), b));
                t.addCell(cell(l.fromLocation(), b)); t.addCell(cell(l.toLocation(), b)); t.addCell(cell(l.conditionAfter(), b));
            }
            doc.add(t);
            doc.add(new Paragraph(" "));
            doc.add(new Paragraph("Recibido conforme (nombre y firma): ______________________________", b));
            doc.close();
            return out.toByteArray();
        } catch (Exception e) { throw new IllegalStateException("No se pudo generar el comprobante", e); }
    }

    private static PdfPCell cell(String s, Font f) { return new PdfPCell(new Phrase(s == null ? "—" : s, f)); }

    private static String title(String type) {
        return switch (type) {
            case "ENTREGA" -> "Entrega de herramientas"; case "DEVOLUCION" -> "Devolución de herramientas";
            case "TRANSFERENCIA_CUSTODIA" -> "Transferencia de custodia"; case "TRASLADO" -> "Traslado de ubicación";
            default -> "Ajuste / reversión";
        };
    }
}
