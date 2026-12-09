import { DOC_TYPES } from './documents'
import type { Choose } from './components/Choice.vue'

export const SEX_OPTS: Choose[] = [{ value: 'M', label: 'Masculino' }, { value: 'F', label: 'Femenino' }]
export const DOC_OPTS: Choose[] = DOC_TYPES.map(t => ({ value: t.v, label: t.l }))
export const CONDITIONS = ['EXCELENTE', 'BUENO', 'REGULAR', 'DANADO', 'INCOMPLETO']
export const conditionOpts = (except?: string, first?: Choose): Choose[] => [...(first ? [first] : []), ...CONDITIONS.filter(c => c !== except).map(c => ({ value: c, label: c }))]
export const fromRecord = (r: Record<string, string>, all?: string): Choose[] => [...(all ? [{ value: '', label: all }] : []), ...Object.entries(r).map(([value, label]) => ({ value, label }))]
