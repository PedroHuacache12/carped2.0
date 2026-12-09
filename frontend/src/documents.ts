/** Tipos de documento de identidad y su formato (espejo de DocumentType.java en el backend). */
export const DOC_TYPES = [
  { v: 'DNI', l: 'DNI', pattern: '[0-9]{8}', max: 8, hint: '8 dígitos', numeric: true },
  { v: 'CE', l: 'Carné de extranjería', pattern: '[A-Za-z0-9]{9,12}', max: 12, hint: '9 a 12 letras o números', numeric: false },
  { v: 'PASAPORTE', l: 'Pasaporte', pattern: '[A-Za-z0-9]{6,20}', max: 20, hint: '6 a 20 letras o números', numeric: false },
  { v: 'PTP', l: 'PTP', pattern: '[A-Za-z0-9]{9,15}', max: 15, hint: '9 a 15 letras o números', numeric: false },
  { v: 'OTRO', l: 'Otro', pattern: '[A-Za-z0-9]{6,20}', max: 20, hint: '6 a 20 letras o números', numeric: false },
] as const

export const docRules = (type: string | null | undefined) => DOC_TYPES.find(t => t.v === (type || 'DNI')) ?? DOC_TYPES[0]
/** Limpia lo que se escribe según el tipo: solo números para DNI; letras y números (en mayúscula) para el resto. */
export const cleanDoc = (type: string | null | undefined, v: string) =>
  docRules(type).numeric ? v.replace(/\D/g, '') : v.replace(/[^A-Za-z0-9]/g, '').toUpperCase()
export const docLabel = (type: string | null | undefined) => (type ? docRules(type).l : '')
