export interface Page<T> { items: T[]; page: number; size: number; total: number; totalPages: number }

export interface Me { email: string; username: string; fullName: string; documentType: string | null; documentNumber: string | null; phone: string | null; address: string | null; roles: string[]; permissions: string[]; mustChangePassword: boolean }

export interface Category { id: number; parentId: number | null; name: string }

export interface LocationNode {
  id: number; parentId: number | null; typeCode: string; typeName: string; code: string | null; name: string
  path: string; depth: number; assetCount: number; children: LocationNode[]
}
export interface LocationType { id: number; code: string; name: string; active?: boolean; usedBy?: number }

export interface Asset {
  id: number; publicId: string; code: string; name: string; description: string | null
  categoryId: number; categoryName: string; brand: string | null; model: string | null; serialNumber: string | null
  acquiredOn: string | null; supplier: string | null; acquisitionCost: number | null
  physicalCondition: string; lifecycleStatus: string; operationalStatus: string
  locationId: number | null; locationName: string | null; locationPath: string | null
  custodianId: number | null; custodianName: string | null; custodyKind: string | null
  notes: string | null; photoAttachmentId: number | null
}

export interface Employee {
  id: number; code: string; fullName: string; firstName: string | null; paternalSurname: string | null; maternalSurname: string | null
  sex: 'M' | 'F' | null; documentType: string | null; documentNumber: string | null; jobTitle: string | null; area: string | null
  phone: string | null; email: string | null; address: string | null
  status: 'ACTIVE' | 'INACTIVE'; hiredOn: string | null; leftOn: string | null; notes: string | null
}

export interface Attachment { id: number; fileName: string; mimeType: string; sizeBytes: number; uploadedAt: string }

export interface TimelineEntry {
  source: 'MOVEMENT' | 'AUDIT'; id: number; at: string; type: string; by: string | null; employee: string | null
  fromLocation: string | null; toLocation: string | null; reason: string | null; notes: string | null; diff: string | null
}

export interface AppUser {
  id: number; email: string; username: string; extraPermissions: string[]; deniedPermissions: string[]; active: boolean; employeeId: number | null; roles: string[]
  fullName: string; firstName: string | null; paternalSurname: string | null; maternalSurname: string | null
  sex: 'M' | 'F' | null; documentType: string | null; documentNumber: string | null; phone: string | null; address: string | null
}
export interface Role { id: number; code: string; name: string; system: boolean; userCount: number; permissions: string[] }
export interface Permission { code: string; description: string }
export interface LabelTemplate { id: number; name: string; columns: number; rows: number }

export interface OpLine { movementId: number; assetId: number; assetCode: string; assetName: string; movementType: string; employee: string | null
  fromLocation: string | null; toLocation: string | null; conditionAfter: string | null; reversesMovementId: number | null }
export interface Operation { id: number; number: string; type: string; status: string; createdAt: string; createdBy: string; notes: string | null
  employee: string | null; lines: OpLine[]; replayed: boolean }
export interface OperationSummary { id: number; number: string; type: string; status: string; createdAt: string; createdBy: string; employee: string | null; assetCount: number }
export interface Custody { id: number; assetId: number; assetCode: string; assetName: string; employeeId: number; employeeName: string; kind: string
  status: string; deliveredAt: string; acceptedAt: string | null; expectedReturnAt: string | null; overdue: boolean; documentNumber: string }

export type WorkStatus = 'PLANNED' | 'IN_PROGRESS' | 'SUSPENDED' | 'FINISHED' | 'CANCELLED'
export interface Project { id: number; code: string; name: string; client: string | null; address: string | null; managerId: number | null
  managerName: string | null; startsOn: string | null; endsOn: string | null; status: WorkStatus; notes: string | null; openWorkOrders: number }
export interface ToolRequest { id: number; workOrderId: number; assetId: number | null; assetCode: string | null; assetName: string | null
  categoryId: number | null; categoryName: string | null; quantity: number; status: string }
export interface WorkOrder { id: number; code: string; projectId: number; projectName: string; name: string; description: string | null
  scheduledFor: string | null; startedAt: string | null; finishedAt: string | null; leadId: number | null; leadName: string | null
  status: WorkStatus; notes: string | null; team: { id: number; code: string; fullName: string }[]; requests: ToolRequest[]; openCustodies: number }

export interface Incident { id: number; assetId: number; assetCode: string; assetName: string; type: 'DANO' | 'PERDIDA'; status: 'ABIERTO' | 'CERRADO'
  description: string; reportedBy: string; reportedAt: string; employeeName: string | null; decision: string | null; resolution: string | null; resolvedAt: string | null }
export interface Maintenance { id: number; assetId: number; assetCode: string; assetName: string; incidentId: number | null; kind: string; status: string
  description: string; vendor: string | null; startedAt: string; finishedAt: string | null; cost: number | null; resultCondition: string | null }
export interface Dashboard { byStatus: Record<string, number>; totalAssets: number; overdueCustodies: number; pendingDeliveries: number; transfersInTransit: number
  openIncidents: number; openMaintenance: number; workOrdersInProgress: number; pendingRequests: number
  topHolders: { employeeId: number; employee: string; tools: number }[]; byCategory: { name: string; count: number }[]; movementsLast7Days: { day: string; count: number }[] }
export interface ReportInfo { name: string; title: string; params: string[] }
export interface ReportTable { name: string; title: string; columns: string[]; rows: (string | number | null)[][] }
