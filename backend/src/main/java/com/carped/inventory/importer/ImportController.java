package com.carped.inventory.importer;

import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController @RequestMapping("/api/v1/imports/assets") @RequiredArgsConstructor
@PreAuthorize("hasAuthority('asset:write')")
public class ImportController {
    private static final MediaType XLSX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private final ImportService service;

    @GetMapping("/template.xlsx")
    public ResponseEntity<byte[]> template() {
        return ResponseEntity.ok().contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("plantilla-herramientas.xlsx").build().toString())
                .body(service.template());
    }

    /** Solo revisa: no guarda nada. */
    @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportResult preview(@RequestParam("file") MultipartFile file) { return service.preview(file); }

    /** Importa todo en una transacción; si alguna fila tiene errores no guarda nada (422 con las filas con error). */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> importAssets(@RequestParam("file") MultipartFile file) {
        ImportResult r = service.apply(file);
        if (r.errors() == 0) return ResponseEntity.ok(r);
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY,
                r.errors() == 1 ? "1 fila tiene errores: no se importó nada" : r.errors() + " filas tienen errores: no se importó nada");
        p.setProperty("code", "IMPORT_HAS_ERRORS");
        p.setProperty("rows", r.rows().stream().filter(x -> x.action().equals("ERROR")).toList());
        return ResponseEntity.unprocessableEntity().body(p);
    }
}
