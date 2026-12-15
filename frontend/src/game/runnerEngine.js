export const LANE_WIDTH = 2.6
export const LANE_INDEXES = [-1, 0, 1]
export const PLAYER_BASE_HEIGHT = 1.85
export const PLAYER_SLIDE_HEIGHT = 0.85
export const JUMP_VELOCITY = 13.8
export const GRAVITY = 36
export const SLIDE_DURATION = 0.68
export const BASE_SPEED = 16
export const MAX_SPEED = 36

export const OBSTACLE_TYPES = {
  LOW_BARRIER: 'low_barrier', // Jump over (or switch lane)
  HIGH_ARCH: 'high_arch',     // Slide under (or switch lane)
  TALL_PILLAR: 'tall_pillar', // Switch lane
}

export function laneToX(lane) {
  return lane * LANE_WIDTH
}

export function createRunnerState() {
  return {
    lane: 0,
    targetLane: 0,
    x: 0,
    y: 0,
    vy: 0,
    grounded: true,
    slideTimer: 0,
    speed: BASE_SPEED,
    distance: 0,
    coins: 0,
    scrolls: 0,
    bonusScore: 0,
    score: 0,
    multiplier: 1,
    multiplierTimer: 0,
    runPhase: 0,
    status: 'ready', // 'ready' | 'playing' | 'paused' | 'gameover'
  }
}

export function requestMoveLeft(state) {
  if (state.status !== 'playing') return false
  if (state.targetLane > -1) {
    state.targetLane -= 1
    return true
  }
  return false
}

export function requestMoveRight(state) {
  if (state.status !== 'playing') return false
  if (state.targetLane < 1) {
    state.targetLane += 1
    return true
  }
  return false
}

export function requestJump(state) {
  if (state.status !== 'playing') return false
  if (state.grounded) {
    state.vy = JUMP_VELOCITY
    state.grounded = false
    state.slideTimer = 0
    return true
  }
  return false
}

export function requestSlide(state) {
  if (state.status !== 'playing') return false
  if (!state.grounded && state.vy > -10) {
    // Fast-fall into a slide
    state.vy = -16
  }
  state.slideTimer = SLIDE_DURATION
  return true
}

export function stepRunnerPhysics(state, dt) {
  const clampedDt = Math.min(Math.max(dt, 0), 0.05)

  if (state.status !== 'playing') {
    return state
  }

  // Smooth speed ramp based on distance
  state.speed = Math.min(MAX_SPEED, BASE_SPEED + state.distance * 0.018)
  state.distance += state.speed * clampedDt
  state.runPhase += state.speed * clampedDt * 0.72

  if (state.multiplierTimer > 0) {
    state.multiplierTimer = Math.max(0, state.multiplierTimer - clampedDt)
    if (state.multiplierTimer === 0) {
      state.multiplier = 1
    }
  }

  // Smooth lateral lane interpolation
  const targetX = laneToX(state.targetLane)
  const diff = targetX - state.x
  const laneLerp = Math.min(1, clampedDt * 14)
  state.x += diff * laneLerp
  if (Math.abs(targetX - state.x) < 0.02) {
    state.x = targetX
    state.lane = state.targetLane
  }

  // Vertical jump & gravity
  if (!state.grounded || state.vy !== 0) {
    state.vy -= GRAVITY * clampedDt
    state.y += state.vy * clampedDt
    if (state.y <= 0) {
      state.y = 0
      state.vy = 0
      state.grounded = true
    }
  }

  // Slide countdown
  if (state.slideTimer > 0) {
    state.slideTimer = Math.max(0, state.slideTimer - clampedDt)
  }

  state.score = Math.floor(state.distance * 1.5) + state.bonusScore
  return state
}

export function getPlayerHitbox(state) {
  const isSliding = state.slideTimer > 0 && state.grounded
  const height = isSliding ? PLAYER_SLIDE_HEIGHT : PLAYER_BASE_HEIGHT
  return {
    minX: state.x - 0.34,
    maxX: state.x + 0.34,
    minY: state.y + 0.05,
    maxY: state.y + height - 0.08,
    minZ: -0.35,
    maxZ: 0.35,
  }
}

export function getObstacleHitbox(obstacle) {
  const cx = laneToX(obstacle.lane)
  const cz = obstacle.z
  if (obstacle.type === OBSTACLE_TYPES.LOW_BARRIER) {
    return {
      minX: cx - 0.85,
      maxX: cx + 0.85,
      minY: 0,
      maxY: 1.05,
      minZ: cz - 0.4,
      maxZ: cz + 0.4,
    }
  }
  if (obstacle.type === OBSTACLE_TYPES.HIGH_ARCH) {
    return {
      minX: cx - 0.9,
      maxX: cx + 0.9,
      minY: 1.05, // Player can slide cleanly underneath (height 0.85 < 1.05)
      maxY: 2.9,
      minZ: cz - 0.42,
      maxZ: cz + 0.42,
    }
  }
  // TALL_PILLAR
  return {
    minX: cx - 0.72,
    maxX: cx + 0.72,
    minY: 0,
    maxY: 3.1,
    minZ: cz - 0.55,
    maxZ: cz + 0.55,
  }
}

export function boxesOverlap(a, b) {
  return (
    a.minX < b.maxX &&
    a.maxX > b.minX &&
    a.minY < b.maxY &&
    a.maxY > b.minY &&
    a.minZ < b.maxZ &&
    a.maxZ > b.minZ
  )
}

export function checkObstacleCollision(state, obstacle) {
  const playerBox = getPlayerHitbox(state)
  const obstacleBox = getObstacleHitbox(obstacle)
  return boxesOverlap(playerBox, obstacleBox)
}

export function checkCollectiblePickup(state, item) {
  const cx = laneToX(item.lane)
  const itemBox = {
    minX: cx - 0.65,
    maxX: cx + 0.65,
    minY: item.y - 0.55,
    maxY: item.y + 0.65,
    minZ: item.z - 0.65,
    maxZ: item.z + 0.65,
  }
  return boxesOverlap(getPlayerHitbox(state), itemBox)
}

/**
 * Generates a fair obstacle wave at a given z depth: never blocks all 3 lanes with tall pillars.
 */
export function generateObstacleWave(zPos, rng = Math.random) {
  const lanes = [-1, 0, 1]
  // Shuffle lanes
  for (let i = lanes.length - 1; i > 0; i--) {
    const j = Math.floor(rng() * (i + 1))
    ;[lanes[i], lanes[j]] = [lanes[j], lanes[i]]
  }

  const obstacleCount = rng() < 0.36 ? 2 : 1
  const types = [
    OBSTACLE_TYPES.LOW_BARRIER,
    OBSTACLE_TYPES.HIGH_ARCH,
    OBSTACLE_TYPES.TALL_PILLAR,
  ]

  const obstacles = []
  for (let i = 0; i < obstacleCount; i++) {
    const type = types[Math.floor(rng() * types.length)]
    obstacles.push({
      lane: lanes[i],
      z: zPos,
      type,
    })
  }

  // Always place reward trail on the guaranteed open lane (lanes[obstacleCount])
  const safeLane = lanes[Math.min(obstacleCount, lanes.length - 1)]
  const hasScroll = rng() < 0.25
  return { obstacles, safeLane, hasScroll }
}
