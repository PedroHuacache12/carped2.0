export interface AskOptions {
  title: string
  text?: string
  confirmText?: string   // por defecto "Aceptar"
  cancelText?: string    // por defecto "Cancelar"
  danger?: boolean       // acción destructiva: botón rojo y el foco queda en Cancelar
}

/** Pide confirmación con SweetAlert2: `if (!(await ask({ title: '¿Seguro?' }))) return`. La librería se descarga solo al usarla por primera vez. */
export async function ask(o: AskOptions): Promise<boolean> {
  const { default: Swal } = await import('sweetalert2')
  const r = await Swal.fire({
    icon: o.danger ? 'warning' : 'question', title: o.title, text: o.text,
    showCancelButton: true, reverseButtons: true, focusCancel: !!o.danger,
    confirmButtonText: o.confirmText ?? 'Aceptar', cancelButtonText: o.cancelText ?? 'Cancelar',
    confirmButtonColor: o.danger ? '#d33a3a' : '#9a1b3a', cancelButtonColor: '#6a7587',
    customClass: { popup: 'hc-swal' },
  })
  return r.isConfirmed
}
