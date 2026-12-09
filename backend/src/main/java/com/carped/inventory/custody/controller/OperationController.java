package com.carped.inventory.custody.controller;

import com.carped.inventory.common.web.PageResponse;
import com.carped.inventory.custody.dto.Requests.*;
import com.carped.inventory.custody.dto.Responses.*;
import com.carped.inventory.custody.service.OperationQueryService;
import com.carped.inventory.custody.service.OperationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Las operaciones de escritura exigen la cabecera Idempotency-Key (un reintento no duplica nada). */
@RestController @RequestMapping("/api/v1") @RequiredArgsConstructor
public class OperationController {
    private static final String KEY = "Idempotency-Key";
    private final OperationService ops;
    private final OperationQueryService queries;

    @PostMapping("/operations/deliveries")
    public Operation deliver(@Valid @RequestBody Delivery r, @RequestHeader(KEY) String key) { return ops.deliver(r, key); }

    @PostMapping("/operations/{id}/confirm")
    public Operation confirm(@PathVariable Long id, @RequestBody(required = false) Confirm r) { return ops.confirm(id, r); }

    @PostMapping("/operations/returns")
    public Operation returns(@Valid @RequestBody Return r, @RequestHeader(KEY) String key) { return ops.returnAssets(r, key); }

    @PostMapping("/operations/custody-transfers")
    public Operation transferCustody(@Valid @RequestBody CustodyTransfer r, @RequestHeader(KEY) String key) { return ops.transferCustody(r, key); }

    @PostMapping("/operations/location-transfers")
    public Operation transferLocation(@Valid @RequestBody LocationTransfer r, @RequestHeader(KEY) String key) { return ops.transferLocation(r, key); }

    @PostMapping("/operations/{id}/receive")
    public Operation receive(@PathVariable Long id) { return ops.receive(id); }

    @PostMapping("/operations/{id}/reverse")
    public Operation reverse(@PathVariable Long id, @Valid @RequestBody Reverse r, @RequestHeader(KEY) String key) { return ops.reverse(id, r, key); }

    @GetMapping("/operations") @PreAuthorize("hasAuthority('movement:read')")
    public PageResponse<OperationSummary> list(@RequestParam(required = false) String type, @RequestParam(required = false) String status,
                                               @RequestParam(required = false) Long employeeId,
                                               @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return queries.list(type, status, employeeId, page, Math.min(size, 100));
    }

    @GetMapping("/operations/{id}") @PreAuthorize("hasAuthority('movement:read')")
    public Operation get(@PathVariable Long id) { return queries.get(id); }

    @GetMapping("/operations/{id}/receipt") @PreAuthorize("hasAuthority('movement:read')")
    public ResponseEntity<byte[]> receipt(@PathVariable Long id) {
        Operation op = queries.get(id);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + op.number() + ".pdf\"").body(queries.receiptPdf(id));
    }

    @GetMapping("/custodies") @PreAuthorize("hasAuthority('movement:read')")
    public PageResponse<Custody> custodies(@RequestParam(required = false) String status, @RequestParam(required = false) Long employeeId,
                                           @RequestParam(defaultValue = "false") boolean overdue,
                                           @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return queries.custodies(status, employeeId, overdue, page, Math.min(size, 100));
    }
}
