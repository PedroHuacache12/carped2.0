import * as THREE from 'three'
import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js'
import { TransformControls } from 'three/examples/jsm/controls/TransformControls.js'
import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js'
import { onBeforeUnmount, ref, shallowRef, type Ref } from 'vue'
import { FLOOR_HEIGHT, RACK, type WarehouseModel, type WhRack, type WhTarget } from './mapper'

/**
 * Motor del visor 3D: escena, cámara, vuelo hacia un nivel, resaltado, raycasting y modo "Editar plano".
 * La vista (Warehouse3DViewer.vue) solo llama a estas funciones y escucha sus eventos.
 */
export interface Pick { rackId: number; levelId: number; item?: number }   // item: n.º de caja dentro del nivel
export interface Hooks {
  onPick?: (p: Pick) => void                                       // clic en un nivel
  onRackMoved?: (rackId: number, x: number, z: number, rotY: number) => void   // soltar un rack en "Editar plano"
  onGround?: (x: number, z: number) => void                       // clic en el suelo en modo "colocar estante"
}
export type ViewMode = 'aerial' | 'free'

const COLORS = { upright: 0x2c5fa8, beam: 0xe2761b, floor: 0x9aa1a9, zone: 0x5b6472, level: 0x7fb3ff, filled: 0x3fae6a, hover: 0x60a5fa, focus: 0xff9f1c }
const MODEL_URL = '/models/rack.glb'   // opcional: si existe, se usa como estructura del rack

export function useWarehouse3D(container: Ref<HTMLElement | null>, hooks: Hooks = {}) {
  const hovered = ref<Pick | null>(null)
  const focused = shallowRef<WhTarget | null>(null)
  const badge = ref<{ x: number; y: number; visible: boolean }>({ x: 0, y: 0, visible: false })
  const editing = ref(false)
  const view = ref<ViewMode>('free')
  const floor = ref<number | 'all'>('all')                  // piso que se ve (o todos apilados)

  let renderer: THREE.WebGLRenderer, scene: THREE.Scene, camera: THREE.PerspectiveCamera, controls: OrbitControls
  let transform: TransformControls | null = null
  let frame = 0, dirty = true, resizeObs: ResizeObserver | null = null
  let model: WarehouseModel | null = null
  let rackModel: THREE.Object3D | null | undefined          // undefined = aún no se intentó cargar
  const rackGroups = new Map<number, THREE.Group>()
  const floorOf = new Map<number, number | null>()          // rackId → piso
  const floorY = (id: number | null) => Math.max(0, model?.floors.findIndex(f => f.id === id) ?? 0) * FLOOR_HEIGHT
  const levelMeshes: THREE.Mesh[] = [], itemMeshes: THREE.Mesh[] = []
  const zoneGroup = new THREE.Group()
  const raycaster = new THREE.Raycaster(), pointer = new THREE.Vector2()
  // Modo colocar: una silueta del estante sigue al puntero; el clic en el suelo devuelve x, z
  let placing: { floorId: number | null } | null = null
  const ghost = new THREE.Mesh(new THREE.BoxGeometry(RACK.width, 1.6, RACK.depth), new THREE.MeshStandardMaterial({ color: 0xff9f1c, transparent: true, opacity: 0.35, depthWrite: false }))
  ghost.visible = false
  const groundPlane = new THREE.Plane(new THREE.Vector3(0, 1, 0), 0)
  const snap = (v: number) => Math.round(v * 4) / 4
  let flight: { from: THREE.Vector3; to: THREE.Vector3; fromT: THREE.Vector3; toT: THREE.Vector3; t0: number; ms: number } | null = null

  // Materiales compartidos: atenuar = cambiar de material, sin clonar uno por rack
  const mat = {
    upright: new THREE.MeshStandardMaterial({ color: COLORS.upright, metalness: 0.4, roughness: 0.5 }),
    beam: new THREE.MeshStandardMaterial({ color: COLORS.beam, metalness: 0.3, roughness: 0.55 }),
    shelf: new THREE.MeshStandardMaterial({ color: 0xb7bdc6, metalness: 0.2, roughness: 0.8 }),
    dim: new THREE.MeshStandardMaterial({ color: 0x9aa3ad, transparent: true, opacity: 0.12, depthWrite: false }),
  }
  // El volumen del nivel apenas se insinúa: lo que se ve son las cajas de herramientas
  const levelMat = (count: number) => new THREE.MeshStandardMaterial({
    color: count ? COLORS.filled : COLORS.level, transparent: true, opacity: count ? 0.06 : 0.04, depthWrite: false, emissive: 0x000000,
  })
  // Una caja por herramienta, en colores de maletín de obra (amarillo, naranja, azul, verde, rojo)
  const MAX_ITEMS = 12
  const itemGeo = new THREE.BoxGeometry(0.27, 0.19, 0.29), handleGeo = new THREE.BoxGeometry(0.12, 0.025, 0.03)
  const itemMats = [0xf2b705, 0xe8590c, 0x1c7ed6, 0x2f9e44, 0xc92a2a].map(c => new THREE.MeshStandardMaterial({ color: c, roughness: 0.55, metalness: 0.05 }))
  const handleMat = new THREE.MeshStandardMaterial({ color: 0x212529, roughness: 0.6 })
  const markMat = new THREE.MeshStandardMaterial({ color: 0xffb020, emissive: 0xff9f1c, emissiveIntensity: 1 })
  let marked: THREE.Mesh | null = null

  // ---------- escena ----------
  function init() {
    const el = container.value!
    renderer = new THREE.WebGLRenderer({ antialias: true, powerPreference: 'high-performance' })
    renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2))
    renderer.setSize(el.clientWidth, el.clientHeight)
    renderer.shadowMap.enabled = true
    renderer.shadowMap.type = THREE.PCFSoftShadowMap
    renderer.toneMapping = THREE.ACESFilmicToneMapping
    renderer.outputColorSpace = THREE.SRGBColorSpace
    el.appendChild(renderer.domElement)

    scene = new THREE.Scene()
    scene.background = new THREE.Color(0xdfe4ea)
    scene.fog = new THREE.Fog(0xdfe4ea, 40, 120)

    camera = new THREE.PerspectiveCamera(50, el.clientWidth / el.clientHeight, 0.1, 400)
    camera.position.set(14, 12, 16)
    controls = new OrbitControls(camera, renderer.domElement)
    controls.enableDamping = true
    controls.maxPolarAngle = Math.PI / 2 - 0.05          // no meterse bajo el suelo
    controls.minDistance = 1.5; controls.maxDistance = 120
    controls.addEventListener('change', () => { dirty = true })

    // Luz de nave industrial: cielo frío desde las claraboyas + luz cenital que proyecta sombras
    scene.add(new THREE.HemisphereLight(0xf4f7ff, 0x5d5a52, 1.1))
    const sun = new THREE.DirectionalLight(0xffffff, 1.6)
    sun.position.set(18, 30, 12); sun.castShadow = true
    sun.shadow.mapSize.set(2048, 2048)
    Object.assign(sun.shadow.camera, { left: -40, right: 40, top: 40, bottom: -40, far: 100 })
    scene.add(sun)

    const floor = new THREE.Mesh(new THREE.PlaneGeometry(400, 400), new THREE.MeshStandardMaterial({ color: COLORS.floor, roughness: 0.95 }))
    floor.rotation.x = -Math.PI / 2; floor.receiveShadow = true
    scene.add(floor)
    const grid = new THREE.GridHelper(400, 400, 0x8a919a, 0x8a919a)
    ;(grid.material as THREE.Material).opacity = 0.25; (grid.material as THREE.Material).transparent = true
    grid.position.y = 0.002
    scene.add(grid, zoneGroup, ghost)

    const el2 = renderer.domElement
    el2.addEventListener('pointermove', onMove)
    el2.addEventListener('pointerdown', onDown)
    el2.addEventListener('pointerup', onUp)
    el2.addEventListener('pointerleave', () => { setHover(null) })
    resizeObs = new ResizeObserver(resize); resizeObs.observe(el)
    loop()
  }

  function resize() {
    const el = container.value
    if (!el || !renderer) return
    renderer.setSize(el.clientWidth, el.clientHeight)
    camera.aspect = el.clientWidth / Math.max(el.clientHeight, 1); camera.updateProjectionMatrix()
    dirty = true
  }

  // Se dibuja solo cuando algo cambia: en un celular la batería lo agradece
  function loop() {
    frame = requestAnimationFrame(loop)
    if (flight) stepFlight()
    if (controls.update()) dirty = true
    if (focused.value?.levelId != null) { pulse(); dirty = true }
    if (!dirty) return
    dirty = false
    renderer.render(scene, camera)
    updateBadge()
  }

  // ---------- construir el almacén ----------
  async function build(m: WarehouseModel) {
    model = m
    if (rackModel === undefined) rackModel = await loadRackModel()
    for (const g of rackGroups.values()) scene.remove(g)
    rackGroups.clear(); levelMeshes.length = 0; itemMeshes.length = 0; floorOf.clear()
    zoneGroup.clear()
    if (floor.value !== 'all' && !m.floors.some(f => f.id === floor.value)) floor.value = 'all'
    for (const r of m.racks) { floorOf.set(r.id, r.floorId); scene.add(buildRack(r)) }
    buildZones(m)
    buildFloors(m)
    applyFloor()
    if (focused.value) applyFocus(m.targets.get(focused.value.locationId) ?? null, false)
    dirty = true
  }

  async function loadRackModel(): Promise<THREE.Object3D | null> {
    try {
      const gltf = await new GLTFLoader().loadAsync(MODEL_URL)
      gltf.scene.traverse(o => { if ((o as THREE.Mesh).isMesh) { o.castShadow = true; o.receiveShadow = true } })
      return gltf.scene
    } catch { return null }                                  // sin modelo: estructura generada
  }

  function buildRack(r: WhRack): THREE.Group {
    const g = new THREE.Group()
    g.position.set(r.x, floorY(r.floorId), r.z); g.rotation.y = THREE.MathUtils.degToRad(r.rotY)
    g.userData = { rackId: r.id }
    const W = RACK.width, D = RACK.depth, H = RACK.base + r.levels.length * RACK.levelHeight
    const frame = new THREE.Group(); frame.name = 'frame'
    if (rackModel) {
      const m = rackModel.clone(true)
      const box = new THREE.Box3().setFromObject(m), size = box.getSize(new THREE.Vector3())
      m.scale.set(W / size.x, H / size.y, D / size.z)
      m.position.y = -box.min.y * (H / size.y)
      frame.add(m)
    } else {
      const post = new THREE.BoxGeometry(0.06, H + 0.15, 0.06)
      for (const sx of [-1, 1]) for (const sz of [-1, 1]) {
        const p = new THREE.Mesh(post, mat.upright); p.position.set(sx * (W / 2 - 0.03), (H + 0.15) / 2, sz * (D / 2 - 0.03)); frame.add(p)
      }
      const beam = new THREE.BoxGeometry(W, 0.06, 0.05), shelf = new THREE.BoxGeometry(W - 0.08, 0.02, D - 0.06)
      for (let i = 0; i <= r.levels.length; i++) {
        const y = RACK.base + i * RACK.levelHeight
        for (const sz of [-1, 1]) { const b = new THREE.Mesh(beam, mat.beam); b.position.set(0, y, sz * (D / 2 - 0.03)); frame.add(b) }
        if (i < r.levels.length) { const s = new THREE.Mesh(shelf, mat.shelf); s.position.set(0, y + 0.03, 0); frame.add(s) }
      }
    }
    for (const l of r.levels) addItems(frame, l.id, l.count, RACK.base + l.index * RACK.levelHeight + 0.05, W)
    frame.traverse(o => { if ((o as THREE.Mesh).isMesh) { o.castShadow = true; o.receiveShadow = true; o.userData.mat = (o as THREE.Mesh).material } })
    g.add(frame)

    // Volúmenes de cada nivel: lo que se toca, se resalta y se cuenta
    const vol = new THREE.BoxGeometry(W - 0.14, RACK.levelHeight - 0.08, D - 0.1)
    for (const l of r.levels) {
      const mesh = new THREE.Mesh(vol, levelMat(l.count))
      mesh.position.set(0, RACK.base + l.index * RACK.levelHeight + RACK.levelHeight / 2 + 0.02, 0)
      mesh.userData = { rackId: r.id, levelId: l.id, base: mesh.material }
      g.add(mesh); levelMeshes.push(mesh)
    }
    const tag = textSprite(r.code ?? r.name, 0.32)
    tag.position.set(0, H + 0.45, 0); tag.name = 'tag'
    g.add(tag)
    rackGroups.set(r.id, g)
    return g
  }

  /** Cajas sobre la repisa: hasta 6 por fila y 2 filas; si hay más, un "+N". */
  function addItems(parent: THREE.Object3D, levelId: number, count: number, y: number, W: number) {
    const n = Math.min(count, MAX_ITEMS), perRow = 6, step = (W - 0.2) / perRow
    for (let i = 0; i < n; i++) {
      const row = Math.floor(i / perRow), col = i % perRow
      const box = new THREE.Mesh(itemGeo, itemMats[(levelId + i) % itemMats.length])
      box.position.set(-W / 2 + 0.1 + step * (col + 0.5), y + 0.095, row ? -0.16 : 0.16)
      box.rotation.y = ((levelId * 7 + i * 13) % 9 - 4) * 0.02           // un poco desordenadas, como en un almacén real
      const handle = new THREE.Mesh(handleGeo, handleMat); handle.position.y = 0.105; box.add(handle)
      box.userData = { levelId, item: i }
      parent.add(box); itemMeshes.push(box)
    }
    if (count > MAX_ITEMS) {
      const more = textSprite(`+${count - MAX_ITEMS}`, 0.16)
      more.position.set(W / 2 - 0.2, y + 0.3, 0.3); parent.add(more)
    }
  }

  /** Hace brillar la caja n.º index del nivel (la herramienta buscada); null la apaga. */
  function markItem(levelId: number | null, index = 0) {
    if (marked) { marked.material = marked.userData.mat; marked.scale.setScalar(1); marked = null }
    if (levelId != null) {
      for (const g of rackGroups.values()) g.traverse(o => { if (o.userData.levelId === levelId && o.userData.item === Math.min(index, MAX_ITEMS - 1)) marked = o as THREE.Mesh })
      if (marked) (marked as THREE.Mesh).material = markMat
    }
    dirty = true
  }

  /** Suelo pintado bajo cada zona que tiene racks, con su nombre: se lee desde la vista aérea. */
  function buildZones(m: WarehouseModel) {
    const zones = m.zones.filter(z => z.rackIds.length && z.id !== z.floorId && z.typeCode !== 'LOCAL')   // el local abarca todos los pisos: sin recuadro.sort((a, b) => a.depth - b.depth)   // el piso ya tiene su losa
    zones.forEach((z, i) => {
      const box = new THREE.Box3()
      for (const id of z.rackIds) { const g = rackGroups.get(id); if (g) box.expandByObject(g) }
      if (box.isEmpty()) return
      const pad = 0.9 + (zones.length - i) * 0.35           // las zonas de afuera, más grandes
      const w = box.max.x - box.min.x + pad * 2, d = box.max.z - box.min.z + pad * 2
      const y0 = floorY(z.floorId)
      const plate = new THREE.Mesh(new THREE.PlaneGeometry(w, d), new THREE.MeshStandardMaterial({ color: COLORS.zone, transparent: true, opacity: 0.08 + z.depth * 0.04, depthWrite: false }))
      plate.rotation.x = -Math.PI / 2
      plate.position.set((box.min.x + box.max.x) / 2, y0 + 0.004 + i * 0.002, (box.min.z + box.max.z) / 2)
      plate.receiveShadow = true
      const edge = new THREE.LineSegments(new THREE.EdgesGeometry(new THREE.PlaneGeometry(w, d)), new THREE.LineBasicMaterial({ color: 0xffb020 }))
      edge.rotation.x = -Math.PI / 2; edge.position.copy(plate.position).setY(plate.position.y + 0.001)
      const label = textPlane(z.name, Math.min(w * 0.6, 4))
      label.position.set(plate.position.x, y0 + 0.01 + i * 0.002, box.max.z + pad * 0.55)
      for (const o of [plate, edge, label]) o.userData.floorId = z.floorId
      zoneGroup.add(plate, edge, label)
    })
  }

  /** Losa de concreto bajo cada piso, con su nombre al costado: al verlos todos se entiende qué está encima de qué. */
  function buildFloors(m: WarehouseModel) {
    for (const f of m.floors) {
      const box = new THREE.Box3()
      for (const r of m.racks) if (r.floorId === f.id) box.expandByObject(rackGroups.get(r.id)!)
      if (box.isEmpty()) continue
      const w = box.max.x - box.min.x + 6, d = box.max.z - box.min.z + 6, y = floorY(f.id)
      const slab = new THREE.Mesh(new THREE.BoxGeometry(w, 0.12, d), new THREE.MeshStandardMaterial({ color: 0xc9ced6, roughness: 0.9, transparent: true, opacity: 0.55, depthWrite: false }))
      slab.position.set((box.min.x + box.max.x) / 2, y - 0.07, (box.min.z + box.max.z) / 2)
      slab.receiveShadow = true
      const tag = textSprite(f.name, 0.7)
      tag.position.set(box.min.x - 2.2, y + 0.6, box.max.z + 2)
      for (const o of [slab, tag]) { o.userData.floorId = f.id; o.userData.slab = true }
      zoneGroup.add(slab, tag)
    }
  }

  /** Muestra un piso (o todos) y deja de tocar lo que no se ve. */
  function applyFloor() {
    const show = (id: number | null) => floor.value === 'all' || id === floor.value
    for (const [id, g] of rackGroups) g.visible = show(floorOf.get(id) ?? null)
    for (const o of zoneGroup.children) o.visible = show(o.userData.floorId ?? null) && (floor.value === 'all' || !o.userData.slab || o.type !== 'Sprite')
    dirty = true
  }
  function setFloor(f: number | 'all', frame = true) {
    floor.value = f
    applyFloor()
    if (frame) frameBox(allBox(), view.value === 'aerial')
  }

  // ---------- etiquetas como texturas (sin HTML por cada rack: rinde mejor) ----------
  function canvasText(text: string) {
    const c = document.createElement('canvas'), ctx = c.getContext('2d')!
    const font = 'bold 64px Inter, system-ui, sans-serif'
    ctx.font = font
    c.width = Math.ceil(ctx.measureText(text).width) + 48; c.height = 96
    ctx.font = font
    ctx.fillStyle = 'rgba(23,32,51,.88)'; ctx.beginPath(); ctx.roundRect(0, 0, c.width, c.height, 22); ctx.fill()
    ctx.fillStyle = '#fff'; ctx.textBaseline = 'middle'; ctx.fillText(text, 24, c.height / 2 + 3)
    const tex = new THREE.CanvasTexture(c); tex.colorSpace = THREE.SRGBColorSpace; tex.anisotropy = 4
    return { tex, aspect: c.width / c.height }
  }
  function textSprite(text: string, h: number) {
    const { tex, aspect } = canvasText(text)
    const s = new THREE.Sprite(new THREE.SpriteMaterial({ map: tex, depthTest: false, transparent: true }))
    s.scale.set(h * aspect, h, 1); s.renderOrder = 10
    return s
  }
  function textPlane(text: string, w: number) {
    const { tex, aspect } = canvasText(text)
    const p = new THREE.Mesh(new THREE.PlaneGeometry(w, w / aspect), new THREE.MeshBasicMaterial({ map: tex, transparent: true, depthWrite: false }))
    p.rotation.x = -Math.PI / 2
    return p
  }

  // ---------- puntero: hover, clic y arrastre ----------
  let downAt: { x: number; y: number } | null = null
  let hoverQueued = false
  function toPointer(e: PointerEvent) {
    const r = renderer.domElement.getBoundingClientRect()
    pointer.set(((e.clientX - r.left) / r.width) * 2 - 1, -((e.clientY - r.top) / r.height) * 2 + 1)
  }
  function hit(): Pick | null {
    raycaster.setFromCamera(pointer, camera)
    const box = raycaster.intersectObjects(itemMeshes.filter(m => m.parent!.parent!.visible), false)[0]
    const h = raycaster.intersectObjects(levelMeshes.filter(m => m.parent!.visible), false)[0]
    if (!h) return null
    const sameLevel = box && box.object.userData.levelId === h.object.userData.levelId
    return { rackId: h.object.userData.rackId, levelId: h.object.userData.levelId, item: sameLevel ? box.object.userData.item : undefined }
  }
  function groundPoint(): THREE.Vector3 | null {
    raycaster.setFromCamera(pointer, camera)
    groundPlane.constant = -floorY(placing?.floorId ?? null)
    return raycaster.ray.intersectPlane(groundPlane, new THREE.Vector3())
  }
  function onMove(e: PointerEvent) {
    if (e.pointerType !== 'mouse') return                  // en táctil no hay "pasar por encima"
    toPointer(e)
    if (placing) {
      const p = groundPoint()
      ghost.visible = !!p
      if (p) ghost.position.set(snap(p.x), floorY(placing.floorId) + 0.8, snap(p.z))
      dirty = true
      return
    }
    if (hoverQueued) return
    hoverQueued = true
    requestAnimationFrame(() => { hoverQueued = false; setHover(hit()) })   // un raycast por cuadro como máximo
  }
  function onDown(e: PointerEvent) { downAt = { x: e.clientX, y: e.clientY } }
  function onUp(e: PointerEvent) {
    if (!downAt || Math.hypot(e.clientX - downAt.x, e.clientY - downAt.y) > 6) { downAt = null; return }   // fue un arrastre de cámara
    downAt = null
    if (transform?.dragging) return
    toPointer(e)
    if (placing) { const g = groundPoint(); if (g) hooks.onGround?.(snap(g.x), snap(g.z)); return }
    const p = hit()
    if (editing.value) { if (p) attachTransform(p.rackId); return }
    if (p) hooks.onPick?.(p)
  }
  function setHover(p: Pick | null) {
    if (hovered.value?.levelId === p?.levelId && hovered.value?.item === p?.item) return
    hovered.value = p
    paintLevels(); renderer.domElement.style.cursor = p ? 'pointer' : ''
  }

  // ---------- enfoque y resaltado ----------
  function focus(locationId: number | null, fly = true) {
    applyFocus(locationId == null ? null : model?.targets.get(locationId) ?? null, fly)
  }
  function applyFocus(t: WhTarget | null, fly: boolean) {
    if (t && floor.value !== 'all' && t.floorId != null && t.floorId !== floor.value) setFloor(t.floorId, false)   // salta al piso de lo buscado
    focused.value = t
    const keep = new Set(t?.rackIds ?? [])
    for (const [id, g] of rackGroups) {
      const dimmed = !!t && !keep.has(id)
      g.getObjectByName('frame')!.traverse(o => { if ((o as THREE.Mesh).isMesh) (o as THREE.Mesh).material = dimmed ? mat.dim : o.userData.mat })
      g.getObjectByName('tag')!.visible = !dimmed
    }
    paintLevels()
    if (t && fly) flyToRacks(t.rackIds, t.levelId)
    dirty = true
  }
  const focusMat = new THREE.MeshStandardMaterial({ color: COLORS.focus, emissive: COLORS.focus, emissiveIntensity: 0.8, transparent: true, opacity: 0.22, depthWrite: false })
  const hoverMat = new THREE.MeshStandardMaterial({ color: COLORS.hover, emissive: COLORS.hover, emissiveIntensity: 0.3, transparent: true, opacity: 0.35, depthWrite: false })
  const pickMat = new THREE.MeshStandardMaterial({ color: COLORS.focus, transparent: true, opacity: 0.16, depthWrite: false })
  function paintLevels() {
    const t = focused.value, keep = new Set(t?.rackIds ?? [])
    for (const m of levelMeshes) {
      const { levelId, rackId, base } = m.userData
      m.material = levelId === t?.levelId ? focusMat
        : levelId === hovered.value?.levelId ? hoverMat
        : t && t.levelId == null && keep.has(rackId) ? pickMat            // rack o zona entera: todos sus niveles suaves
        : base
      m.visible = !t || keep.has(rackId) || m.material === hoverMat
    }
    dirty = true
  }
  function pulse() {
    const k = Math.sin(performance.now() / 260)
    focusMat.emissiveIntensity = 0.55 + k * 0.35
    if (marked) { markMat.emissiveIntensity = 0.7 + k * 0.5; (marked as THREE.Mesh).scale.setScalar(1.06 + k * 0.06) }
  }

  /** Badge HTML sobre el nivel enfocado: la vista lo coloca con estas coordenadas de pantalla. */
  function updateBadge() {
    const t = focused.value
    const target = t?.levelId != null ? levelMeshes.find(m => m.userData.levelId === t.levelId) : t ? rackGroups.get(t.rackIds[0]) : null
    if (!target || !container.value) { if (badge.value.visible) badge.value = { x: 0, y: 0, visible: false }; return }
    const p = new THREE.Vector3()
    target.getWorldPosition(p); p.y += t?.levelId != null ? RACK.levelHeight / 2 : 0.5
    p.project(camera)
    const el = container.value
    badge.value = { x: (p.x + 1) / 2 * el.clientWidth, y: (1 - p.y) / 2 * el.clientHeight, visible: p.z < 1 }
  }

  // ---------- cámara ----------
  const ease = (t: number) => (t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2)
  function flyTo(pos: THREE.Vector3, target: THREE.Vector3, ms = 900) {
    flight = { from: camera.position.clone(), to: pos, fromT: controls.target.clone(), toT: target, t0: performance.now(), ms }
  }
  function stepFlight() {
    const f = flight!, k = Math.min(1, (performance.now() - f.t0) / f.ms), e = ease(k)
    camera.position.lerpVectors(f.from, f.to, e)
    controls.target.lerpVectors(f.fromT, f.toT, e)
    dirty = true
    if (k === 1) flight = null
  }
  /** Queda de frente al nivel (o encuadra los racks de una zona), del lado del pasillo. */
  function flyToRacks(ids: number[], levelId: number | null) {
    const groups = ids.map(id => rackGroups.get(id)).filter(Boolean) as THREE.Group[]
    if (!groups.length) return
    if (levelId != null && groups.length === 1) {
      const g = groups[0], m = levelMeshes.find(x => x.userData.levelId === levelId)!
      const p = m.getWorldPosition(new THREE.Vector3())
      const front = new THREE.Vector3(0, 0, 1).applyQuaternion(g.quaternion)
      view.value = 'free'
      flyTo(p.clone().add(front.multiplyScalar(3.2)).add(new THREE.Vector3(0, 0.9, 0)), p)
      return
    }
    const box = new THREE.Box3(); groups.forEach(g => box.expandByObject(g))
    frameBox(box, view.value === 'aerial')
  }
  function frameBox(box: THREE.Box3, aerial: boolean) {
    const c = box.getCenter(new THREE.Vector3()), size = box.getSize(new THREE.Vector3())
    const r = Math.max(size.x, size.z, 3) * 0.75 + 2
    const dist = r / Math.tan(THREE.MathUtils.degToRad(camera.fov / 2))
    flyTo(aerial ? new THREE.Vector3(c.x, dist * 1.05, c.z + 0.01) : new THREE.Vector3(c.x + dist * 0.55, dist * 0.6, c.z + dist * 0.75), c)
  }
  function allBox() {
    const box = new THREE.Box3(); rackGroups.forEach(g => { if (g.visible) box.expandByObject(g) })
    return box.isEmpty() ? new THREE.Box3(new THREE.Vector3(-5, 0, -5), new THREE.Vector3(5, 2, 5)) : box
  }
  function setView(mode: ViewMode | 'reset') {
    if (mode === 'reset') { focus(null); view.value = 'free'; frameBox(allBox(), false); return }
    view.value = mode
    controls.enableRotate = mode === 'free'               // la aérea es un plano: solo desplazar y acercar
    frameBox(allBox(), mode === 'aerial')
  }

  // ---------- Editar plano ----------
  function setEditing(on: boolean) {
    editing.value = on
    if (!on) { transform?.detach(); return }
    focus(null, false)
    if (!transform) {
      transform = new TransformControls(camera, renderer.domElement)
      transform.setTranslationSnap(0.25); transform.setRotationSnap(THREE.MathUtils.degToRad(15))
      transform.showY = false
      transform.addEventListener('change', () => { dirty = true })
      transform.addEventListener('dragging-changed', e => {
        controls.enabled = !e.value
        if (!e.value && transform!.object) {                 // al soltar: guardar
          const g = transform!.object as THREE.Group
          hooks.onRackMoved?.(g.userData.rackId, round(g.position.x), round(g.position.z), Math.round(THREE.MathUtils.radToDeg(g.rotation.y)))
        }
      })
      scene.add(transform.getHelper())
    }
  }
  function setTransformMode(mode: 'translate' | 'rotate') {
    if (!transform) return
    transform.setMode(mode)
    transform.showX = transform.showZ = mode === 'translate'; transform.showY = mode === 'rotate'
    dirty = true
  }
  function attachTransform(rackId: number) { const g = rackGroups.get(rackId); if (g && transform) { transform.attach(g); dirty = true } }
  const round = (v: number) => Math.round(v * 100) / 100

  /** Colocar estantes tocando el suelo del piso indicado (null = planta única). */
  function startPlacing(floorId: number | null) {
    placing = { floorId }
    if (floorId != null && floor.value !== 'all' && floor.value !== floorId) setFloor(floorId, false)
    renderer.domElement.style.cursor = 'crosshair'
    dirty = true
  }
  function stopPlacing() { placing = null; ghost.visible = false; renderer.domElement.style.cursor = ''; dirty = true }

  function dispose() {
    cancelAnimationFrame(frame); resizeObs?.disconnect()
    transform?.dispose(); controls?.dispose()
    scene?.traverse(o => {
      const m = o as THREE.Mesh
      m.geometry?.dispose()
      for (const x of [m.material].flat()) { (x as THREE.MeshBasicMaterial | undefined)?.map?.dispose(); (x as THREE.Material | undefined)?.dispose() }
    })
    renderer?.dispose(); renderer?.domElement.remove()
  }
  onBeforeUnmount(dispose)

  return { init, build, focus, markItem, startPlacing, stopPlacing, setView, setFloor, setEditing, setTransformMode, hovered, focused, badge, editing, view, floor }
}
