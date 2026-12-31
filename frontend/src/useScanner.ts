import jsQR from 'jsqr'
import { onBeforeUnmount, ref } from 'vue'
import { errorMessage } from './api'

// Chrome/Android lee QR, Code 128 y Data Matrix de forma nativa; el resto usa jsQR (solo QR).
type Detector = { detect(src: CanvasImageSource): Promise<{ rawValue: string }[]> }
let detector: Detector | null = null
const BD = (window as unknown as { BarcodeDetector?: { new (o: { formats: string[] }): Detector; getSupportedFormats(): Promise<string[]> } }).BarcodeDetector
void BD?.getSupportedFormats().then(f => {
  const formats = ['qr_code', 'code_128', 'data_matrix'].filter(x => f.includes(x))
  if (formats.length) detector = new BD({ formats })
}).catch(() => {})

/**
 * Cámara que lee etiquetas: enlace `video` a un <video playsinline muted>, y cada código leído llega a `onText`
 * (el mismo código no se repite antes de 3 s). `paused()` permite dejar de leer sin apagar la cámara.
 * La cámara se apaga sola al salir de la vista.
 */
export function useScanner(onText: (text: string) => void, paused: () => boolean = () => false) {
  const video = ref<HTMLVideoElement | null>(null)
  const error = ref('')                 // problema con la cámara (permiso, HTTPS…)
  const cameraOn = ref(false), starting = ref(false)
  const torchOk = ref(false), torchOn = ref(false)
  let stream: MediaStream | null = null
  let timer: ReturnType<typeof setTimeout> | undefined
  const lastSeen = new Map<string, number>()   // evita leer 20 veces el mismo QR mientras sigue frente a la cámara
  const canvas = document.createElement('canvas')

  async function startCamera() {
    error.value = ''
    if (!navigator.mediaDevices?.getUserMedia) { error.value = 'La cámara requiere una conexión segura (HTTPS). Use el código manual mientras tanto.'; return }
    starting.value = true
    try {
      stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: 'environment' } }, audio: false })
      video.value!.srcObject = stream
      const caps = stream.getVideoTracks()[0]?.getCapabilities?.() as { torch?: boolean } | undefined
      torchOk.value = !!caps?.torch; torchOn.value = false
      await video.value!.play()
      cameraOn.value = true
      tick()
    } catch (e) {
      const name = (e as DOMException).name
      error.value = name === 'NotAllowedError' ? 'La cámara está bloqueada para este sitio. Toque el candado junto a la dirección, elija Permisos → Cámara → Permitir y vuelva a intentar.'
        : name === 'NotFoundError' ? 'No se encontró ninguna cámara en este dispositivo.'
        : name === 'NotReadableError' ? 'La cámara está siendo usada por otra aplicación.'
        : errorMessage(e)
    } finally { starting.value = false }
  }
  function stopCamera() { clearTimeout(timer); stream?.getTracks().forEach(t => t.stop()); stream = null; cameraOn.value = false; torchOn.value = false }
  /** Devuelve false si la cámara no permite la linterna. */
  async function toggleTorch() {
    try { await stream?.getVideoTracks()[0].applyConstraints({ advanced: [{ torch: !torchOn.value }] } as unknown as MediaTrackConstraints); torchOn.value = !torchOn.value; return true } catch { return false }
  }

  function tick() {
    const v = video.value
    if (!cameraOn.value || !v) return
    if (paused()) { timer = setTimeout(tick, 250); return }
    if (detector && v.readyState >= 2) {
      detector.detect(v).then(r => { if (r[0]?.rawValue) seen(r[0].rawValue) }).catch(() => {})
    } else if (v.readyState >= 2 && v.videoWidth) {
      const scale = Math.min(1, 640 / v.videoWidth)
      canvas.width = Math.round(v.videoWidth * scale); canvas.height = Math.round(v.videoHeight * scale)
      const ctx = canvas.getContext('2d', { willReadFrequently: true })!
      ctx.drawImage(v, 0, 0, canvas.width, canvas.height)
      const img = ctx.getImageData(0, 0, canvas.width, canvas.height)
      const r = jsQR(img.data, img.width, img.height, { inversionAttempts: 'dontInvert' })
      if (r?.data) seen(r.data)
    }
    timer = setTimeout(tick, 120)
  }

  function seen(text: string) {
    const now = Date.now()
    if (now - (lastSeen.get(text) ?? 0) < 3000) return
    lastSeen.set(text, now)
    onText(text)
  }

  onBeforeUnmount(stopCamera)
  return { video, error, cameraOn, starting, torchOk, torchOn, startCamera, stopCamera, toggleTorch }
}
