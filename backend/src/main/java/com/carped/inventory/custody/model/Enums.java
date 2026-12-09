package com.carped.inventory.custody.model;

/** Constantes del dominio de custodia. Los valores coinciden con los CHECK de la base de datos. */
public final class Enums {
    private Enums() {}

    public enum CustodyKind { PERMANENTE, TEMPORAL }
    public enum CustodyStatus { PENDIENTE_CONFIRMACION, ACTIVA, RECHAZADA, CERRADA }
    public enum ClosedReason { DEVUELTA, TRANSFERIDA, PERDIDA, BAJA }
    public enum AcceptedMethod { STOREKEEPER_ON_BEHALF, SIGNED_PAPER, WORKER_APP }
    public enum OperationType { ENTREGA, DEVOLUCION, TRANSFERENCIA_CUSTODIA, TRASLADO, AJUSTE }
    public enum OperationStatus { CONFIRMADO, PENDIENTE_CONFIRMACION, ANULADO }
    public enum TransferMode { DIRECT, IN_TRANSIT }
}
