
import { useCallback, useEffect, useRef, useState } from 'react'
import './ExamMateAdventure.css'

const LEVELS = [
  { name: 'Green Meadows', length: 1800, color: '#a8e6a0', sky: '#8bd8f5' },
  { name: 'Candy Canyon', length: 2200, color: '#ffcf91', sky: '#ffb5c2' },
  { name: 'Moonlight Valley', length: 2600, color: '#b9b8ff', sky: '#343b76' },
]

const GAME_WIDTH = 900
const GAME_HEIGHT = 440
const PLAYER_WIDTH = 32
const PLAYER_HEIGHT = 40
const GRAVITY = 0.55
const JUMP_FORCE = -11.5
const SPEED = 4

function makeLevel(levelIndex) {
  const level = LEVELS[levelIndex]
  const platforms = [
    { x: 0, y: 380, w: 420, h: 60 },
    { x: 490, y: 380, w: 310, h: 60 },
    { x: 870, y: 380, w: 400, h: 60 },
    { x: 1340, y: 380, w: 460, h: 60 },
    { x: 290, y: 305, w: 100, h: 18 },
    { x: 550, y: 300, w: 110, h: 18 },
    { x: 720, y: 250, w: 100, h: 18 },
    { x: 960, y: 305, w: 110, h: 18 },
    { x: 1160, y: 260, w: 110, h: 18 },
    { x: 1430, y: 300, w: 110, h: 18 },
  ]

  const coins = []
  for (let x = 140; x < level.length - 100; x += 120) {
    const platform = platforms.find(
      (item) => x >= item.x && x <= item.x + item.w,
    )
    coins.push({
      x,
      y: platform ? platform.y - 42 : 320 - ((x / 120) % 2) * 35,
      collected: false,
    })
  }

  const hazards = [
    { x: 430, y: 354, w: 38, h: 26 },
    { x: 820, y: 354, w: 38, h: 26 },
    { x: 1290, y: 354, w: 38, h: 26 },
  ]

  return {
    ...level,
    platforms,
    coins,
    hazards,
    length: Math.max(level.length, 1800),
  }
}

function createInitialGame(levelIndex = 0) {
  return {
    player: { x: 50, y: 320, vx: 0, vy: 0, grounded: false },
    camera: 0,
    levelIndex,
    score: 0,
    lives: 3,
    status: 'playing',
    world: makeLevel(levelIndex),
  }
}

function overlaps(a, b) {
  return (
    a.x < b.x + b.w &&
    a.x + a.w > b.x &&
    a.y < b.y + b.h &&
    a.y + a.h > b.y
  )
}

export default function ExamMateAdventure() {
  const [game, setGame] = useState(() => createInitialGame())
  const [highScore, setHighScore] = useState(() => {
    try {
      return Number(localStorage.getItem('examMateAdventureHighScore')) || 0
    } catch {
      return 0
    }
  })
  const [muted, setMuted] = useState(true)
  const keys = useRef(new Set())
  const frame = useRef(null)
  const previousTime = useRef(0)
  const gameRef = useRef(game)

  useEffect(() => {
    gameRef.current = game
  }, [game])

  const resetGame = useCallback((levelIndex = 0) => {
    const next = createInitialGame(levelIndex)
    gameRef.current = next
    setGame(next)
    keys.current.clear()
  }, [])

  const togglePause = useCallback(() => {
    const current = gameRef.current
    if (current.status === 'playing') {
      const next = { ...current, status: 'paused' }
      gameRef.current = next
      setGame(next)
    } else if (current.status === 'paused') {
      const next = { ...current, status: 'playing' }
      gameRef.current = next
      setGame(next)
    }
  }, [])

  useEffect(() => {
    const keyDown = (event) => {
      const key = event.key.toLowerCase()
      if (['arrowleft', 'arrowright', 'arrowup', ' ', 'a', 'd', 'w'].includes(key)) {
        event.preventDefault()
        keys.current.add(key)
      }
      if (key === 'escape' || key === 'p') {
        togglePause()
      }
      if (key === 'r') {
        resetGame()
      }
    }

    const keyUp = (event) => keys.current.delete(event.key.toLowerCase())
    window.addEventListener('keydown', keyDown)
    window.addEventListener('keyup', keyUp)
    return () => {
      window.removeEventListener('keydown', keyDown)
      window.removeEventListener('keyup', keyUp)
    }
  }, [resetGame, togglePause])

  useEffect(() => {
    let animationId
    let lastUiUpdate = 0

    const tick = (time) => {
      const current = gameRef.current
      const elapsed = previousTime.current ? Math.min((time - previousTime.current) / 16.67, 2) : 1
      previousTime.current = time

      if (current.status === 'playing') {
        const next = {
          ...current,
          player: { ...current.player },
          world: {
            ...current.world,
            coins: current.world.coins.map((coin) => ({ ...coin })),
          },
        }

        const p = next.player
        const pressed = keys.current
        const left = pressed.has('arrowleft') || pressed.has('a')
        const right = pressed.has('arrowright') || pressed.has('d')
        const jump = pressed.has('arrowup') || pressed.has(' ') || pressed.has('w')

        p.vx = left === right ? 0 : left ? -SPEED : SPEED
        p.x += p.vx * elapsed
        p.x = Math.max(0, Math.min(p.x, next.world.length - PLAYER_WIDTH))

        if (jump && p.grounded) {
          p.vy = JUMP_FORCE
          p.grounded = false
        }

        p.vy += GRAVITY * elapsed
        const previousBottom = p.y + PLAYER_HEIGHT
        p.y += p.vy * elapsed
        p.grounded = false

        for (const platform of next.world.platforms) {
          const horizontal = p.x + PLAYER_WIDTH > platform.x && p.x < platform.x + platform.w
          if (
            horizontal &&
            p.vy >= 0 &&
            previousBottom <= platform.y &&
            p.y + PLAYER_HEIGHT >= platform.y
          ) {
            p.y = platform.y - PLAYER_HEIGHT
            p.vy = 0
            p.grounded = true
          }
        }

        const playerBox = { x: p.x + 4, y: p.y + 4, w: PLAYER_WIDTH - 8, h: PLAYER_HEIGHT - 4 }

        for (const coin of next.world.coins) {
          if (!coin.collected && overlaps(playerBox, { x: coin.x, y: coin.y, w: 20, h: 20 })) {
            coin.collected = true
            next.score += 10
          }
        }

        const hitHazard = next.world.hazards.some((hazard) =>
          overlaps(playerBox, hazard),
        )

        if (hitHazard || p.y > GAME_HEIGHT + 150) {
          next.lives -= 1
          if (next.lives <= 0) {
            next.status = 'gameover'
          } else {
            p.x = Math.max(20, Math.floor(p.x / 400) * 400)
            p.y = 300
            p.vy = 0
          }
        }

        next.camera = Math.max(
          0,
          Math.min(p.x - GAME_WIDTH * 0.36, next.world.length - GAME_WIDTH),
        )

        if (p.x >= next.world.length - 80) {
          if (next.levelIndex === LEVELS.length - 1) {
            next.status = 'won'
          } else {
            const newLevel = createInitialGame(next.levelIndex + 1)
            newLevel.score = next.score
            newLevel.lives = next.lives
            gameRef.current = newLevel
            if (time - lastUiUpdate > 40) {
              setGame(newLevel)
              lastUiUpdate = time
            }
            animationId = requestAnimationFrame(tick)
            return
          }
        }

        if (next.score > highScore) {
          setHighScore(next.score)
          try {
            localStorage.setItem('examMateAdventureHighScore', String(next.score))
          } catch {
            // Browser storage may be unavailable.
          }
        }

        gameRef.current = next
        if (time - lastUiUpdate > 40 || next.status !== current.status) {
          setGame(next)
          lastUiUpdate = time
        }
      }

      animationId = requestAnimationFrame(tick)
    }

    animationId = requestAnimationFrame(tick)
    frame.current = animationId

    return () => {
      cancelAnimationFrame(animationId)
      previousTime.current = 0
    }
  }, [highScore])

  const activeLevel = game.world
  const jumpTouch = () => {
    const p = gameRef.current.player
    if (p.grounded && gameRef.current.status === 'playing') {
      p.vy = JUMP_FORCE
      p.grounded = false
    }
    keys.current.add('arrowup')
    setTimeout(() => keys.current.delete('arrowup'), 120)
  }

  const directionTouch = (direction) => keys.current.add(direction)
  const directionRelease = (direction) => keys.current.delete(direction)

  return (
    <div className="container adventure-page">
      <section className="adventure-heading">
        <div>
          <p className="adventure-eyebrow">EXAMMATE ARCADE</p>
          <h2>ExamMate Adventure <span>✦</span></h2>
          <p>Run, leap, collect coins, and discover three colourful worlds.</p>
        </div>
        <div className="adventure-heading-badge">🎮 PLAY & EXPLORE</div>
      </section>

      <section className="adventure-stats">
        <div className="adventure-stat"><span>⭐ SCORE</span><strong>{game.score}</strong></div>
        <div className="adventure-stat"><span>🏆 BEST</span><strong>{highScore}</strong></div>
        <div className="adventure-stat"><span>❤️ LIVES</span><strong>{'❤️'.repeat(Math.max(0, game.lives))}</strong></div>
        <div className="adventure-stat"><span>🌍 WORLD</span><strong>{game.levelIndex + 1} / {LEVELS.length}</strong></div>
      </section>

      <section className="adventure-game-card">
        <div className="adventure-game-toolbar">
          <div><span className="adventure-live-dot" /> {activeLevel.name}</div>
          <div className="adventure-toolbar-actions">
            <button onClick={togglePause} className="adventure-small-button">
              {game.status === 'paused' ? '▶ Resume' : 'Ⅱ Pause'}
            </button>
            <button onClick={() => resetGame()} className="adventure-small-button">↻ Restart</button>
            <button onClick={() => setMuted((value) => !value)} className="adventure-small-button" aria-label="Toggle sound setting">
              {muted ? '🔇 Sound off' : '🔊 Sound on'}
            </button>
          </div>
        </div>

        <div className="adventure-viewport" style={{ '--level-sky': activeLevel.sky }}>
          <div className="adventure-sky">
            <div className="adventure-sun">☀️</div>
            <div className="adventure-cloud cloud-one">☁️</div>
            <div className="adventure-cloud cloud-two">☁️</div>
            <div className="adventure-hills" />
          </div>

          <div
            className="adventure-world"
            style={{ width: activeLevel.length, transform: `translateX(-${game.camera}px)` }}
          >
            {activeLevel.platforms.map((platform, index) => (
              <div
                key={`platform-${index}`}
                className="adventure-platform"
                style={{ left: platform.x, top: platform.y, width: platform.w, height: platform.h }}
              />
            ))}

            {activeLevel.coins.filter((coin) => !coin.collected).map((coin) => (
              <div key={`coin-${coin.x}`} className="adventure-coin" style={{ left: coin.x, top: coin.y }}>
                ✦
              </div>
            ))}

            {activeLevel.hazards.map((hazard, index) => (
              <div key={`hazard-${index}`} className="adventure-hazard" style={{ left: hazard.x, top: hazard.y }}>
                ▲
              </div>
            ))}

            <div className="adventure-finish" style={{ left: activeLevel.length - 70 }}>
              🏁
            </div>

            <div
              className={`adventure-player ${game.player.vy < 0 ? 'jumping' : ''}`}
              style={{ left: game.player.x, top: game.player.y }}
            >
              <span className="adventure-player-face">●ᴗ●</span>
            </div>
          </div>

          {game.status !== 'playing' && (
            <div className="adventure-overlay">
              <div className="adventure-overlay-panel">
                <span className="adventure-overlay-emoji">
                  {game.status === 'paused' ? '⏸️' : game.status === 'won' ? '🏆' : '💫'}
                </span>
                <h3>
                  {game.status === 'paused' ? 'Adventure paused' : game.status === 'won' ? 'You did it!' : 'One more try!'}
                </h3>
                <p>
                  {game.status === 'paused'
                    ? 'Take a breather, adventurer.'
                    : game.status === 'won'
                      ? `All worlds complete! Final score: ${game.score}`
                      : `Your score: ${game.score}. Keep practising!`}
                </p>
                {game.status === 'paused' ? (
                  <button className="adventure-primary-button" onClick={togglePause}>Resume adventure</button>
                ) : (
                  <button className="adventure-primary-button" onClick={() => resetGame()}>Play again</button>
                )}
              </div>
            </div>
          )}
        </div>

        <div className="adventure-controls">
          <div className="adventure-key-hints">
            <span><kbd>←</kbd> <kbd>→</kbd> Move</span>
            <span><kbd>Space</kbd> / <kbd>↑</kbd> Jump</span>
            <span><kbd>P</kbd> Pause</span>
            <span><kbd>R</kbd> Restart</span>
          </div>

          <div className="adventure-touch-controls">
            <button
              aria-label="Move left"
              onPointerDown={() => directionTouch('arrowleft')}
              onPointerUp={() => directionRelease('arrowleft')}
              onPointerLeave={() => directionRelease('arrowleft')}
              onPointerCancel={() => directionRelease('arrowleft')}
            >◀</button>
            <button
              aria-label="Move right"
              onPointerDown={() => directionTouch('arrowright')}
              onPointerUp={() => directionRelease('arrowright')}
              onPointerLeave={() => directionRelease('arrowright')}
              onPointerCancel={() => directionRelease('arrowright')}
            >▶</button>
            <button aria-label="Jump" onPointerDown={jumpTouch}>⬆ JUMP</button>
          </div>
        </div>
      </section>

      <section className="adventure-howto">
        <h3>✨ How to play</h3>
        <div className="adventure-howto-grid">
          <div><span>🕹️</span><strong>Move & jump</strong><p>Use the arrow keys or WASD to explore.</p></div>
          <div><span>💎</span><strong>Collect treasures</strong><p>Each star adds 10 points to your score.</p></div>
          <div><span>⚠️</span><strong>Avoid hazards</strong><p>Watch your steps and keep your lives.</p></div>
          <div><span>🏁</span><strong>Find the finish</strong><p>Reach the flag to unlock the next world.</p></div>
        </div>
      </section>
    </div>
  )
}
