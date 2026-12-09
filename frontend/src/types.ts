export interface Page<T> { items: T[]; page: number; size: number; total: number; totalPages: number }

export interface Me { email: string; roles: string[]; permissions: string[] }

export interface Category { id: number; parentId: number | null; name: string }

export interface LocationNode {
  id: number; parentId: number | null; typeCode: string; typeName: string; code: string | null; name: string
  path: string; depth: number; assetCount: number; children: LocationNode[]
}
export interface LocationType { id: number; code: string; name: string }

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
  id: number; code: string; fullName: string; documentNumber: string | null; jobTitle: string | null; area: string | null
  phone: string | null; status: 'ACTIVE' | 'INACTIVE'; hiredOn: string | null; leftOn: string | null; notes: string | null
}

export interface Attachment { id: number; fileName: string; mimeType: string; sizeBytes: number; uploadedAt: string }

export interface TimelineEntry {
  source: 'MOVEMENT' | 'AUDIT'; id: number; at: string; type: string; by: string | null; employee: string | null
  fromLocation: string | null; toLocation: string | null; reason: string | null; notes: string | null; diff: string | null
}

export interface AppUser { id: number; email: string; active: boolean; employeeId: number | null; roles: string[] }
export interface Role { code: string; name: string; permissions: string[] }
export interface LabelTemplate { id: number; name: string; columns: number; rows: number }
