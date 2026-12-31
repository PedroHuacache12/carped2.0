/** Los 5 estados de una herramienta, con su tono para la insignia. Única fuente: insignias, filtros y diálogos salen de aquí. */
export const STATUSES = [
  { value: 'DISPONIBLE', label: 'Disponible', tone: 'ok' },
  { value: 'EN_REPARACION', label: 'En reparación', tone: 'warn' },
  { value: 'DANADA', label: 'Dañada', tone: 'warn' },
  { value: 'PERDIDA', label: 'Perdida', tone: 'bad' },
  { value: 'BAJA', label: 'De baja', tone: 'off' },
] as const
export const statusLabel = (s: string | null | undefined) => STATUSES.find(x => x.value === s)?.label ?? s ?? ''
