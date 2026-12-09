package com.carped.inventory.report.controller;

import com.carped.inventory.report.service.ReportService;
import com.carped.inventory.report.service.ReportService.*;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController @RequestMapping("/api/v1") @RequiredArgsConstructor
public class ReportController {
    private final ReportService service;

    @GetMapping("/dashboard") public Map<String, Object> dashboard() { return service.dashboard(); }

    @GetMapping("/reports") public List<ReportInfo> catalog() { return service.catalog(); }

    @GetMapping("/reports/{name}")
    public ResponseEntity<?> run(@PathVariable String name, @RequestParam(defaultValue = "json") String format,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                 @RequestParam(required = false) Integer days) {
        Table t = service.run(name, from, to, days);
        if (!format.equals("csv")) return ResponseEntity.ok(t);
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + ".csv\"").body(service.toCsv(t).getBytes(StandardCharsets.UTF_8));
    }
}
