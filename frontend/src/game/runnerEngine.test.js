import assert from 'node:assert/strict'
import test from 'node:test'
import {
  OBSTACLE_TYPES,
  checkCollectiblePickup,
  checkObstacleCollision,
  createRunnerState,
  generateObstacleWave,
  laneToX,
  requestJump,
  requestMoveLeft,
  requestMoveRight,
  requestSlide,
  stepRunnerPhysics,
} from './runnerEngine.js'

test('lane switching stays within 3 lanes and interpolates smoothly', () => {
  const state = createRunnerState()
  state.status = 'playing'

  assert.equal(requestMoveLeft(state), true)
  assert.equal(state.targetLane, -1)
  assert.equal(requestMoveLeft(state), false) // already at leftmost lane
  assert.equal(requestMoveRight(state), true)
  assert.equal(requestMoveRight(state), true)
  assert.equal(state.targetLane, 1)
  assert.equal(requestMoveRight(state), false) // already at rightmost lane

  for (let i = 0; i < 30; i++) {
    stepRunnerPhysics(state, 0.016)
  }
  assert.ok(Math.abs(state.x - laneToX(1)) < 0.05)
})

test('jump clears low barrier and slide clears high arch', () => {
  const barrier = { lane: 0, z: 0, type: OBSTACLE_TYPES.LOW_BARRIER }
  const arch = { lane: 0, z: 0, type: OBSTACLE_TYPES.HIGH_ARCH }
  const pillar = { lane: 0, z: 0, type: OBSTACLE_TYPES.TALL_PILLAR }

  // Standing in lane 0 hits barrier, arch, and pillar
  const standing = createRunnerState()
  standing.status = 'playing'
  assert.equal(checkObstacleCollision(standing, barrier), true)
  assert.equal(checkObstacleCollision(standing, arch), true)
  assert.equal(checkObstacleCollision(standing, pillar), true)

  // Jumping clears low barrier
  const jumping = createRunnerState()
  jumping.status = 'playing'
  requestJump(jumping)
  for (let i = 0; i < 12; i++) {
    stepRunnerPhysics(jumping, 0.02)
  }
  assert.ok(jumping.y > 1.1)
  assert.equal(checkObstacleCollision(jumping, barrier), false)

  // Sliding clears high arch
  const sliding = createRunnerState()
  sliding.status = 'playing'
  requestSlide(sliding)
  assert.equal(checkObstacleCollision(sliding, arch), false)
  assert.equal(checkObstacleCollision(sliding, barrier), true)
})

test('obstacle wave generator always leaves at least one safe lane', () => {
  for (let i = 0; i < 50; i++) {
    const wave = generateObstacleWave(-40)
    assert.ok(wave.obstacles.length >= 1 && wave.obstacles.length <= 2)
    assert.ok([-1, 0, 1].includes(wave.safeLane))
    assert.equal(
      wave.obstacles.some((o) => o.lane === wave.safeLane),
      false
    )
  }
})

test('collectible pickup detects coin in active lane', () => {
  const state = createRunnerState()
  state.status = 'playing'
  const coinSameLane = { lane: 0, y: 0.9, z: 0 }
  const coinOtherLane = { lane: 1, y: 0.9, z: 0 }

  assert.equal(checkCollectiblePickup(state, coinSameLane), true)
  assert.equal(checkCollectiblePickup(state, coinOtherLane), false)
})
