export interface Page<T> { items: T[]; page: number; size: number; total: number; totalPages: number }

export interface Me { email: string; username: string; fullName: string; documentType: string | null; documentNumber: string | null; phone: string | null; address: string | null; roles: string[]; permissions: string[]; mustChangePassword: boolean }

export interface Category { id: number; parentId: number | null; name: string }

export interface LocationDetail {
  id: number; publicId: string; code: string; name: string; typeName: string; parentId: number | null; path: string; assetCount: number
}
export interface LocationNode {
  id: number; parentId: number | null; typeCode: string; typeName: string; code: string | null; name: string
  path: string; depth: number; assetCount: number; children: LocationNode[]
  x: number | null; z: number | null; rotY: number | null   // plano 3D (null = sin ubicar)
}
export interface LocationType { id: number; code: string; name: string; active?: boolean; usedBy?: number }

export interface Asset {
  id: number; publicId: string; code: string; name: string; description: string | null
  categoryId: number; categoryName: string; brand: string | null; model: string | null; serialNumber: string | null
  acquiredOn: string | null; supplier: string | null; acquisitionCost: number | null
  status: string
  locationId: number | null; locationName: string | null; locationCode: string | null; locationPath: string | null
  notes: string | null; photoAttachmentId: number | null
}

export interface Attachment { id: number; fileName: string; mimeType: string; sizeBytes: number; uploadedAt: string }

export interface TimelineEntry {
  source: 'MOVEMENT' | 'AUDIT'; id: number; at: string; type: string; by: string | null
  fromLocation: string | null; toLocation: string | null; statusBefore: string | null; statusAfter: string | null; notes: string | null; diff: string | null
}

export interface AppUser {
  id: number; email: string; username: string; extraPermissions: string[]; deniedPermissions: string[]; active: boolean; roles: string[]
  fullName: string; firstName: string | null; paternalSurname: string | null; maternalSurname: string | null
  sex: 'M' | 'F' | null; documentType: string | null; documentNumber: string | null; phone: string | null; address: string | null
}
export interface Role { id: number; code: string; name: string; system: boolean; userCount: number; permissions: string[] }
export interface Permission { code: string; description: string }
export interface LabelTemplate { id: number; name: string; columns: number; rows: number }

export interface ReportInfo { name: string; title: string; params: string[] }
export interface ReportTable { name: string; title: string; columns: string[]; rows: (string | number | null)[][] }
export interface Dashboard { byStatus: Record<string, number>; totalAssets: number; withoutLocation: number
  byCategory: { name: string; count: number }[]
  recent: { at: string; type: string; assetId: number; assetCode: string; assetName: string; toLocation: string | null; statusAfter: string | null }[] }
export type CountResult = 'ENCONTRADA' | 'NO_ESCANEADA' | 'INESPERADA'
export interface StockCount { id: number; locationId: number; locationCode: string | null; locationPath: string; status: 'OPEN' | 'CLOSED'
  startedAt: string; startedBy: string; closedAt: string | null; closedBy: string | null; notes: string | null; found: number; missing: number; unexpected: number }
export interface CountItem { assetId: number; code: string; name: string; status: string; result: CountResult; locationId: number | null; locationPath: string | null; scannedAt: string | null }
export interface CountDetail { count: StockCount; found: CountItem[]; missing: CountItem[]; unexpected: CountItem[] }
export interface CountScan { assetId: number; code: string; name: string; result: CountResult; alreadyScanned: boolean; locationPath: string | null }
