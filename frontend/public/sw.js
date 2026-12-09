// Service worker mínimo: solo acelera la carga de la aplicación (HTML y archivos con hash).
// NO guarda datos ni respuestas de la API: las operaciones siempre requieren conexión (decisión D-3, sin offline).
const CACHE = 'carped-inv-v1'

self.addEventListener('install', e => { e.waitUntil(caches.open(CACHE).then(c => c.addAll(['/', '/manifest.webmanifest', '/icon-192.png']))); self.skipWaiting() })
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== CACHE).map(k => caches.delete(k)))).then(() => self.clients.claim()))
})
self.addEventListener('fetch', e => {
  const req = e.request, url = new URL(req.url)
  if (req.method !== 'GET' || url.origin !== location.origin) return          // la API vive en otro origen o ruta: no se toca
  if (req.mode === 'navigate') {                                              // HTML: red primero, caché si no hay red
    e.respondWith(fetch(req).catch(() => caches.match('/')))
  } else if (url.pathname.startsWith('/assets/')) {                           // archivos con hash: caché primero
    e.respondWith(caches.match(req).then(hit => hit || fetch(req).then(res => { const copy = res.clone(); caches.open(CACHE).then(c => c.put(req, copy)); return res })))
  }
})
