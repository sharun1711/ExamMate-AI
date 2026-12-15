import * as THREE from 'three'
import {
  OBSTACLE_TYPES,
  checkCollectiblePickup,
  checkObstacleCollision,
  generateObstacleWave,
  laneToX,
  stepRunnerPhysics,
} from './runnerEngine'

const SEGMENT_LENGTH = 20
const SEGMENT_COUNT = 8
const TRACK_WIDTH = 9.4

export function createRunnerScene(container, callbacks) {
  let renderer
  try {
    renderer = new THREE.WebGLRenderer({ antialias: true, powerPreference: 'high-performance' })
  } catch {
    callbacks?.onUnsupported?.('WebGL 3D rendering is unavailable in this browser.')
    return null
  }

  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 1.5))
  renderer.setSize(container.clientWidth || 800, container.clientHeight || 460)
  renderer.outputColorSpace = THREE.SRGBColorSpace
  container.appendChild(renderer.domElement)

  const scene = new THREE.Scene()
  const skyColor = new THREE.Color(0x0f1a29)
  scene.background = skyColor
  scene.fog = new THREE.FogExp2(0x0f1a29, 0.0115)

  const camera = new THREE.PerspectiveCamera(
    58,
    (container.clientWidth || 800) / (container.clientHeight || 460),
    0.1,
    180
  )
  camera.position.set(0, 4.4, 7.6)
  camera.lookAt(0, 1.5, -10)

  // Lights (no expensive shadow maps for Intel integrated GPU smoothness)
  const hemiLight = new THREE.HemisphereLight(0xaad8ff, 0x263829, 1.15)
  scene.add(hemiLight)

  const dirLight = new THREE.DirectionalLight(0xfff1d6, 1.4)
  dirLight.position.set(10, 18, 12)
  scene.add(dirLight)

  const rimLight = new THREE.DirectionalLight(0x55d6ff, 0.45)
  rimLight.position.set(-8, 8, -14)
  scene.add(rimLight)

  // Shared Geometries & Materials (zero per-frame allocation)
  const geometries = []
  const materials = []
  const trackGeo = (g) => {
    geometries.push(g)
    return g
  }
  const trackMat = (m) => {
    materials.push(m)
    return m
  }

  const matStoneRoad = trackMat(new THREE.MeshStandardMaterial({ color: 0x24313c, roughness: 0.9 }))
  const matCurb = trackMat(new THREE.MeshStandardMaterial({ color: 0x3b4d59, roughness: 0.75 }))
  const matLaneGlow = trackMat(
    new THREE.MeshBasicMaterial({ color: 0x7ef58a, transparent: true, opacity: 0.45 })
  )
  const matGrass = trackMat(new THREE.MeshStandardMaterial({ color: 0x172b21, roughness: 0.95 }))
  const matPillar = trackMat(new THREE.MeshStandardMaterial({ color: 0x4b5c69, roughness: 0.7 }))
  const matGold = trackMat(
    new THREE.MeshStandardMaterial({
      color: 0xffd24c,
      emissive: 0x6b4700,
      metalness: 0.65,
      roughness: 0.28,
    })
  )
  const matScroll = trackMat(
    new THREE.MeshStandardMaterial({
      color: 0x5eeeff,
      emissive: 0x146c80,
      roughness: 0.25,
      metalness: 0.2,
    })
  )
  const matBarrier = trackMat(new THREE.MeshStandardMaterial({ color: 0x8f293c, roughness: 0.55 }))
  const matBarrierStripe = trackMat(
    new THREE.MeshStandardMaterial({ color: 0xff6b7a, emissive: 0x54111c })
  )
  const matArch = trackMat(new THREE.MeshStandardMaterial({ color: 0x996528, roughness: 0.6 }))
  const matArchWarning = trackMat(
    new THREE.MeshStandardMaterial({ color: 0xffd147, emissive: 0x5c4200 })
  )
  const matObelisk = trackMat(new THREE.MeshStandardMaterial({ color: 0x354354, roughness: 0.5 }))
  const matTreeTrunk = trackMat(new THREE.MeshStandardMaterial({ color: 0x593d2b, roughness: 0.9 }))
  const matTreeLeaf = trackMat(new THREE.MeshStandardMaterial({ color: 0x266343, roughness: 0.85 }))

  // Ground plane under everything
  const groundMesh = new THREE.Mesh(trackGeo(new THREE.PlaneGeometry(180, 240)), matGrass)
  groundMesh.rotation.x = -Math.PI / 2
  groundMesh.position.set(0, -0.12, -70)
  scene.add(groundMesh)

  // Pooled Track Segments
  const segRoadGeo = trackGeo(new THREE.BoxGeometry(TRACK_WIDTH, 0.22, SEGMENT_LENGTH))
  const segCurbGeo = trackGeo(new THREE.BoxGeometry(0.55, 0.45, SEGMENT_LENGTH))
  const laneLineGeo = trackGeo(new THREE.PlaneGeometry(0.11, SEGMENT_LENGTH - 1.2))
  const pillarGeo = trackGeo(new THREE.BoxGeometry(0.95, 5.2, 0.95))
  const lanternGeo = trackGeo(new THREE.OctahedronGeometry(0.32, 0))
  const trunkGeo = trackGeo(new THREE.CylinderGeometry(0.22, 0.34, 2.2, 7))
  const crownGeo = trackGeo(new THREE.ConeGeometry(1.35, 3.3, 7))

  const trackSegments = []
  for (let i = 0; i < SEGMENT_COUNT; i++) {
    const seg = new THREE.Group()

    const road = new THREE.Mesh(segRoadGeo, matStoneRoad)
    road.position.y = -0.11
    seg.add(road)

    const leftCurb = new THREE.Mesh(segCurbGeo, matCurb)
    leftCurb.position.set(-TRACK_WIDTH / 2 - 0.27, 0.12, 0)
    seg.add(leftCurb)

    const rightCurb = new THREE.Mesh(segCurbGeo, matCurb)
    rightCurb.position.set(TRACK_WIDTH / 2 + 0.27, 0.12, 0)
    seg.add(rightCurb)

    for (const laneX of [-1.3, 1.3]) {
      const line = new THREE.Mesh(laneLineGeo, matLaneGlow)
      line.rotation.x = -Math.PI / 2
      line.position.set(laneX, 0.015, 0)
      seg.add(line)
    }

    // Ancient academy pillars & lanterns
    for (const side of [-1, 1]) {
      const pillar = new THREE.Mesh(pillarGeo, matPillar)
      pillar.position.set(side * (TRACK_WIDTH / 2 + 1.25), 2.5, -SEGMENT_LENGTH * 0.45)
      seg.add(pillar)

      const lantern = new THREE.Mesh(lanternGeo, matGold)
      lantern.position.set(side * (TRACK_WIDTH / 2 + 1.25), 5.55, -SEGMENT_LENGTH * 0.45)
      seg.add(lantern)

      // Stylized cypress tree
      const treeX = side * (TRACK_WIDTH / 2 + 3.8 + (i % 2) * 1.4)
      const trunk = new THREE.Mesh(trunkGeo, matTreeTrunk)
      trunk.position.set(treeX, 1.0, 2.5)
      seg.add(trunk)

      const crown = new THREE.Mesh(crownGeo, matTreeLeaf)
      crown.position.set(treeX, 3.2, 2.5)
      seg.add(crown)
    }

    seg.position.z = -i * SEGMENT_LENGTH
    scene.add(seg)
    trackSegments.push(seg)
  }

  // Original Scholar Explorer Character
  const character = buildScholarCharacter(trackGeo, trackMat)
  scene.add(character.root)

  // Pooled Obstacles
  const obstaclePool = []
  const makeLowBarrier = () => {
    const g = new THREE.Group()
    const base = new THREE.Mesh(trackGeo(new THREE.BoxGeometry(2.05, 0.95, 0.72)), matBarrier)
    base.position.y = 0.475
    const stripe = new THREE.Mesh(trackGeo(new THREE.BoxGeometry(2.1, 0.22, 0.78)), matBarrierStripe)
    stripe.position.y = 0.72
    g.add(base, stripe)
    return g
  }
  const makeHighArch = () => {
    const g = new THREE.Group()
    const leftPost = new THREE.Mesh(trackGeo(new THREE.BoxGeometry(0.28, 2.9, 0.4)), matPillar)
    leftPost.position.set(-0.98, 1.45, 0)
    const rightPost = new THREE.Mesh(trackGeo(new THREE.BoxGeometry(0.28, 2.9, 0.4)), matPillar)
    rightPost.position.set(0.98, 1.45, 0)
    const beam = new THREE.Mesh(trackGeo(new THREE.BoxGeometry(2.2, 1.55, 0.78)), matArch)
    beam.position.y = 1.95
    const trim = new THREE.Mesh(trackGeo(new THREE.BoxGeometry(2.24, 0.2, 0.82)), matArchWarning)
    trim.position.y = 1.25
    g.add(leftPost, rightPost, beam, trim)
    return g
  }
  const makeTallPillar = () => {
    const g = new THREE.Group()
    const body = new THREE.Mesh(trackGeo(new THREE.BoxGeometry(1.45, 2.9, 1.0)), matObelisk)
    body.position.y = 1.45
    const gem = new THREE.Mesh(trackGeo(new THREE.OctahedronGeometry(0.36, 0)), matBarrierStripe)
    gem.position.y = 3.25
    g.add(body, gem)
    return g
  }

  for (let i = 0; i < 6; i++) {
    for (const [type, builder] of [
      [OBSTACLE_TYPES.LOW_BARRIER, makeLowBarrier],
      [OBSTACLE_TYPES.HIGH_ARCH, makeHighArch],
      [OBSTACLE_TYPES.TALL_PILLAR, makeTallPillar],
    ]) {
      const mesh = builder()
      mesh.visible = false
      scene.add(mesh)
      obstaclePool.push({ active: false, type, lane: 0, z: 0, mesh })
    }
  }

  // Pooled Coins & Educational Wisdom Scrolls
  const coinGeo = trackGeo(new THREE.CylinderGeometry(0.38, 0.38, 0.12, 12))
  const scrollGeo = trackGeo(new THREE.CylinderGeometry(0.2, 0.2, 0.92, 10))
  const collectiblePool = []

  for (let i = 0; i < 32; i++) {
    const mesh = new THREE.Mesh(coinGeo, matGold)
    mesh.rotation.x = Math.PI / 2
    mesh.visible = false
    scene.add(mesh)
    collectiblePool.push({ active: false, kind: 'coin', lane: 0, y: 0.9, z: 0, mesh })
  }
  for (let i = 0; i < 6; i++) {
    const mesh = new THREE.Mesh(scrollGeo, matScroll)
    mesh.rotation.z = Math.PI / 4
    mesh.visible = false
    scene.add(mesh)
    collectiblePool.push({ active: false, kind: 'scroll', lane: 0, y: 1.2, z: 0, mesh })
  }

  let runnerState = null
  let nextWaveZ = -34
  let animFrameId = null
  let lastTime = 0
  let disposed = false
  let tumbleAngle = 0

  function deactivateAllPooled() {
    for (const o of obstaclePool) {
      o.active = false
      o.mesh.visible = false
    }
    for (const c of collectiblePool) {
      c.active = false
      c.mesh.visible = false
    }
    nextWaveZ = -34
    tumbleAngle = 0
    character.root.rotation.set(0, 0, 0)
    character.root.position.set(0, 0, 0)
  }

  function spawnWaveAt(zPos) {
    const wave = generateObstacleWave(zPos)
    for (const spec of wave.obstacles) {
      const slot = obstaclePool.find((o) => !o.active && o.type === spec.type)
      if (slot) {
        slot.active = true
        slot.lane = spec.lane
        slot.z = spec.z
        slot.mesh.position.set(laneToX(spec.lane), 0, spec.z)
        slot.mesh.visible = true
      }
    }

    // Spawn coin trail on safe lane
    for (let i = 0; i < 3; i++) {
      const coin = collectiblePool.find((c) => !c.active && c.kind === 'coin')
      if (coin) {
        coin.active = true
        coin.lane = wave.safeLane
        coin.y = 0.85
        coin.z = zPos + 4 - i * 3.2
        coin.mesh.position.set(laneToX(coin.lane), coin.y, coin.z)
        coin.mesh.visible = true
      }
    }

    if (wave.hasScroll) {
      const scroll = collectiblePool.find((c) => !c.active && c.kind === 'scroll')
      if (scroll) {
        scroll.active = true
        scroll.lane = wave.safeLane
        scroll.y = 1.35
        scroll.z = zPos - 5.5
        scroll.mesh.position.set(laneToX(scroll.lane), scroll.y, scroll.z)
        scroll.mesh.visible = true
      }
    }
  }

  function setState(nextState) {
    runnerState = nextState
    if (nextState.status === 'ready' || (nextState.status === 'playing' && nextState.distance === 0)) {
      deactivateAllPooled()
      for (let z = -34; z >= -130; z -= 24) {
        spawnWaveAt(z)
        nextWaveZ = z - 24
      }
    }
    renderSingleFrame(0)
  }

  function renderSingleFrame(dt) {
    if (!runnerState || disposed) return

    const step = runnerState.status === 'playing' ? dt : 0
    if (step > 0) {
      stepRunnerPhysics(runnerState, step)
      const dz = runnerState.speed * step

      // Scroll track segments forward and recycle
      for (const seg of trackSegments) {
        seg.position.z += dz
        if (seg.position.z > SEGMENT_LENGTH) {
          seg.position.z -= SEGMENT_COUNT * SEGMENT_LENGTH
        }
      }

      // Move & recycle obstacles
      for (const o of obstaclePool) {
        if (!o.active) continue
        o.z += dz
        o.mesh.position.z = o.z

        if (checkObstacleCollision(runnerState, o)) {
          runnerState.status = 'gameover'
          callbacks?.onGameOver?.({ ...runnerState })
          break
        }

        if (o.z > 10) {
          o.active = false
          o.mesh.visible = false
        }
      }

      // Move & check collectibles
      for (const c of collectiblePool) {
        if (!c.active) continue
        c.z += dz
        c.mesh.position.z = c.z
        c.mesh.rotation.y += step * 3.4
        c.mesh.position.y = c.y + Math.sin(runnerState.runPhase + c.z) * 0.12

        if (checkCollectiblePickup(runnerState, c)) {
          c.active = false
          c.mesh.visible = false
          if (c.kind === 'scroll') {
            runnerState.scrolls += 1
            runnerState.coins += 3
            runnerState.bonusScore += 50 * runnerState.multiplier
            runnerState.multiplier = 2
            runnerState.multiplierTimer = 8
            callbacks?.onScrollPickup?.()
          } else {
            runnerState.coins += 1
            runnerState.bonusScore += 10 * runnerState.multiplier
          }
          continue
        }

        if (c.z > 10) {
          c.active = false
          c.mesh.visible = false
        }
      }

      nextWaveZ += dz
      const spacing = Math.max(17, 25 - (runnerState.speed - 16) * 0.35)
      if (nextWaveZ > -115) {
        spawnWaveAt(-135)
        nextWaveZ = -135 + spacing
      }
    }

    // Animate Scholar character
    animateCharacter(character, runnerState, dt)
    if (runnerState.status === 'gameover') {
      tumbleAngle = Math.min(Math.PI / 2, tumbleAngle + dt * 5.5)
      character.bodyPivot.rotation.x = tumbleAngle
    }

    // Smooth third-person camera tracking
    const targetCamX = runnerState.x * 0.58
    const targetCamY = 4.35 + runnerState.y * 0.42
    camera.position.x += (targetCamX - camera.position.x) * Math.min(1, (dt || 0.016) * 8)
    camera.position.y += (targetCamY - camera.position.y) * Math.min(1, (dt || 0.016) * 7)
    camera.lookAt(runnerState.x * 0.35, 1.35 + runnerState.y * 0.3, -11)

    renderer.render(scene, camera)
    callbacks?.onTick?.(runnerState)
  }

  function loop(now) {
    if (disposed) return
    if (!lastTime) lastTime = now
    const dt = Math.min((now - lastTime) / 1000, 0.05)
    lastTime = now

    if (runnerState && (runnerState.status === 'playing' || runnerState.status === 'gameover')) {
      renderSingleFrame(dt)
    }

    if (runnerState && runnerState.status === 'playing') {
      animFrameId = requestAnimationFrame(loop)
    } else if (runnerState && runnerState.status === 'gameover' && tumbleAngle < Math.PI / 2) {
      animFrameId = requestAnimationFrame(loop)
    } else {
      animFrameId = null
    }
  }

  function startLoop() {
    if (disposed) return
    lastTime = 0
    if (!animFrameId) {
      animFrameId = requestAnimationFrame(loop)
    }
  }

  function stopLoop() {
    if (animFrameId) {
      cancelAnimationFrame(animFrameId)
      animFrameId = null
    }
  }

  function handleResize() {
    if (disposed || !container) return
    const width = container.clientWidth || 800
    const height = container.clientHeight || 460
    camera.aspect = width / height
    camera.updateProjectionMatrix()
    renderer.setSize(width, height)
    renderSingleFrame(0)
  }

  const resizeObserver = typeof ResizeObserver !== 'undefined'
    ? new ResizeObserver(handleResize)
    : null
  resizeObserver?.observe(container)
  window.addEventListener('resize', handleResize)

  function handleVisibilityChange() {
    if (document.hidden && runnerState?.status === 'playing') {
      callbacks?.onAutoPause?.()
    }
  }
  document.addEventListener('visibilitychange', handleVisibilityChange)

  return {
    setState,
    startLoop,
    stopLoop,
    renderSingleFrame,
    dispose() {
      disposed = true
      stopLoop()
      resizeObserver?.disconnect()
      window.removeEventListener('resize', handleResize)
      document.removeEventListener('visibilitychange', handleVisibilityChange)
      for (const g of geometries) g.dispose()
      for (const m of materials) m.dispose()
      renderer.dispose()
      if (renderer.domElement?.parentNode === container) {
        container.removeChild(renderer.domElement)
      }
    },
  }
}

function buildScholarCharacter(trackGeo, trackMat) {
  const root = new THREE.Group()
  const bodyPivot = new THREE.Group()
  root.add(bodyPivot)

  const matJacket = trackMat(new THREE.MeshStandardMaterial({ color: 0x249e6b, roughness: 0.55 }))
  const matPants = trackMat(new THREE.MeshStandardMaterial({ color: 0x1d2b3a, roughness: 0.7 }))
  const matSkin = trackMat(new THREE.MeshStandardMaterial({ color: 0xf4c89b, roughness: 0.65 }))
  const matCap = trackMat(new THREE.MeshStandardMaterial({ color: 0x17202b, roughness: 0.5 }))
  const matGold = trackMat(new THREE.MeshStandardMaterial({ color: 0xffd24c, emissive: 0x553800 }))
  const matPack = trackMat(new THREE.MeshStandardMaterial({ color: 0xa65f30, roughness: 0.75 }))

  // Torso
  const torso = new THREE.Mesh(trackGeo(new THREE.BoxGeometry(0.62, 0.72, 0.36)), matJacket)
  torso.position.y = 1.04
  bodyPivot.add(torso)

  // Backpack & scholar scroll
  const pack = new THREE.Mesh(trackGeo(new THREE.BoxGeometry(0.46, 0.54, 0.24)), matPack)
  pack.position.set(0, 1.05, 0.26)
  bodyPivot.add(pack)

  const scroll = new THREE.Mesh(trackGeo(new THREE.CylinderGeometry(0.08, 0.08, 0.62, 8)), matGold)
  scroll.rotation.z = Math.PI / 2
  scroll.position.set(0, 1.32, 0.28)
  bodyPivot.add(scroll)

  // Head + scholar mortarboard cap
  const head = new THREE.Mesh(trackGeo(new THREE.BoxGeometry(0.42, 0.42, 0.42)), matSkin)
  head.position.y = 1.62
  bodyPivot.add(head)

  const capBase = new THREE.Mesh(trackGeo(new THREE.CylinderGeometry(0.24, 0.26, 0.14, 8)), matCap)
  capBase.position.y = 1.84
  bodyPivot.add(capBase)

  const capBoard = new THREE.Mesh(trackGeo(new THREE.BoxGeometry(0.66, 0.06, 0.66)), matCap)
  capBoard.position.y = 1.92
  bodyPivot.add(capBoard)

  const tassel = new THREE.Mesh(trackGeo(new THREE.BoxGeometry(0.06, 0.24, 0.06)), matGold)
  tassel.position.set(0.3, 1.8, 0.28)
  bodyPivot.add(tassel)

  // Articulated Arms
  const armGeo = trackGeo(new THREE.BoxGeometry(0.18, 0.58, 0.18))
  const leftArmPivot = new THREE.Group()
  leftArmPivot.position.set(-0.42, 1.32, 0)
  const leftArm = new THREE.Mesh(armGeo, matJacket)
  leftArm.position.y = -0.24
  leftArmPivot.add(leftArm)
  bodyPivot.add(leftArmPivot)

  const rightArmPivot = new THREE.Group()
  rightArmPivot.position.set(0.42, 1.32, 0)
  const rightArm = new THREE.Mesh(armGeo, matJacket)
  rightArm.position.y = -0.24
  rightArmPivot.add(rightArm)
  bodyPivot.add(rightArmPivot)

  // Articulated Legs
  const legGeo = trackGeo(new THREE.BoxGeometry(0.22, 0.68, 0.24))
  const leftLegPivot = new THREE.Group()
  leftLegPivot.position.set(-0.17, 0.68, 0)
  const leftLeg = new THREE.Mesh(legGeo, matPants)
  leftLeg.position.y = -0.34
  leftLegPivot.add(leftLeg)
  bodyPivot.add(leftLegPivot)

  const rightLegPivot = new THREE.Group()
  rightLegPivot.position.set(0.17, 0.68, 0)
  const rightLeg = new THREE.Mesh(legGeo, matPants)
  rightLeg.position.y = -0.34
  rightLegPivot.add(rightLeg)
  bodyPivot.add(rightLegPivot)

  // Lightweight shadow disc
  const shadowMat = trackMat(
    new THREE.MeshBasicMaterial({ color: 0x05090e, transparent: true, opacity: 0.48 })
  )
  const shadowDisc = new THREE.Mesh(trackGeo(new THREE.CircleGeometry(0.55, 16)), shadowMat)
  shadowDisc.rotation.x = -Math.PI / 2
  shadowDisc.position.y = 0.02
  root.add(shadowDisc)

  return {
    root,
    bodyPivot,
    leftArmPivot,
    rightArmPivot,
    leftLegPivot,
    rightLegPivot,
    shadowDisc,
  }
}

function animateCharacter(character, state) {
  character.root.position.x = state.x
  character.bodyPivot.position.y = state.y

  const shadowScale = Math.max(0.45, 1 - state.y * 0.16)
  character.shadowDisc.scale.set(shadowScale, shadowScale, 1)

  if (state.status === 'gameover') {
    return
  }

  const isSliding = state.slideTimer > 0 && state.grounded
  if (isSliding) {
    character.bodyPivot.position.y = state.y - 0.36
    character.bodyPivot.rotation.x = -0.92
    character.leftLegPivot.rotation.x = 0.85
    character.rightLegPivot.rotation.x = 0.55
    character.leftArmPivot.rotation.x = -0.7
    character.rightArmPivot.rotation.x = -0.7
    return
  }

  if (!state.grounded) {
    character.bodyPivot.rotation.x = 0.14
    character.leftLegPivot.rotation.x = 0.55
    character.rightLegPivot.rotation.x = -0.4
    character.leftArmPivot.rotation.x = -2.2
    character.rightArmPivot.rotation.x = -2.0
    return
  }

  if (state.status === 'playing') {
    const swing = Math.sin(state.runPhase)
    character.bodyPivot.position.y = state.y + Math.abs(Math.cos(state.runPhase)) * 0.1
    character.bodyPivot.rotation.x = 0.12
    character.leftLegPivot.rotation.x = swing * 0.85
    character.rightLegPivot.rotation.x = -swing * 0.85
    character.leftArmPivot.rotation.x = -swing * 0.78
    character.rightArmPivot.rotation.x = swing * 0.78
  } else {
    character.bodyPivot.rotation.x = 0
    character.leftLegPivot.rotation.x = 0
    character.rightLegPivot.rotation.x = 0
    character.leftArmPivot.rotation.x = 0
    character.rightArmPivot.rotation.x = 0
  }
}
