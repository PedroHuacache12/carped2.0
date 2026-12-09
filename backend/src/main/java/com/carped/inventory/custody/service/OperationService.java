package com.carped.inventory.custody.service;

import com.carped.inventory.custody.dto.Requests.*;
import com.carped.inventory.custody.dto.Responses.Operation;

/** Operaciones de custodia y traslado. Cada una es atómica (todo o nada) e idempotente por clave. */
public interface OperationService {
    Operation deliver(Delivery req, String key);
    Operation confirm(Long documentId, Confirm req);
    Operation returnAssets(Return req, String key);
    Operation transferCustody(CustodyTransfer req, String key);
    Operation transferLocation(LocationTransfer req, String key);
    /** Recibe en destino un traslado que quedó en tránsito. */
    Operation receive(Long documentId);
    Operation reverse(Long documentId, Reverse req, String key);
}
