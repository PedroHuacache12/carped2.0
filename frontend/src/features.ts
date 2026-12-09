/** Obras, trabajos y solicitudes por trabajo: el backend los tiene, pero el cliente aún no los usa.
 *  Se activan al construir con VITE_ENABLE_WORK=true (ver .env.example). */
export const WORK_MODULE = import.meta.env.VITE_ENABLE_WORK === 'true'
