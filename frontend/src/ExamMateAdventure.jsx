import { useCallback, useEffect, useRef, useState } from 'react'
import {
  createRunnerState,
  requestJump,
  requestMoveLeft,
  requestMoveRight,
  requestSlide,
} from './game/runnerEngine'
import { createRunnerScene } from './game/runnerScene'
import './ExamMateAdventure.css'

const HIGH_SCORE_KEY = 'examMateAdventure3DHighScore'

function loadHighScore() {
  try {
    return Number(localStorage.getItem(HIGH_SCORE_KEY)) || 0
  } catch {
    return 0
  }
}

export default function ExamMateAdventure() {
  const mountRef = useRef(null)
  const sceneRef = useRef(null)
  const stateRef = useRef(createRunnerState())
  const touchStartRef = useRef(null)

  const [hud, setHud] = useState({
    score: 0,
    distance: 0,
    coins: 0,
    scrolls: 0,
    multiplier: 1,
    speed: 16,
    status: 'ready',
  })
  const [highScore, setHighScore] = useState(loadHighScore)
  const [showControlGuide, setShowControlGuide] = useState(true)
  const [scrollNotice, setScrollNotice] = useState('')
  const [webglError, setWebglError] = useState('')

  const syncHudFromState = useCallback((state) => {
    setHud({
      score: state.score,
      distance: Math.floor(state.distance),
      coins: state.coins,
      scrolls: state.scrolls,
      multiplier: state.multiplier,
      speed: Math.round(state.speed),
      status: state.status,
    })

    if (state.score > loadHighScore()) {
      setHighScore(state.score)
      try {
        localStorage.setItem(HIGH_SCORE_KEY, String(state.score))
      } catch {
        // Storage unavailable
      }
    }
  }, [])

  const startOrRestartGame = useCallback(() => {
    const fresh = createRunnerState()
    fresh.status = 'playing'
    stateRef.current = fresh
    setScrollNotice('')
    syncHudFromState(fresh)
    sceneRef.current?.setState(fresh)
    sceneRef.current?.startLoop()
  }, [syncHudFromState])

  const togglePause = useCallback(() => {
    const current = stateRef.current
    if (current.status === 'playing') {
      current.status = 'paused'
      sceneRef.current?.stopLoop()
      syncHudFromState(current)
    } else if (current.status === 'paused') {
      current.status = 'playing'
      syncHudFromState(current)
      sceneRef.current?.startLoop()
    }
  }, [syncHudFromState])

  useEffect(() => {
    const container = mountRef.current
    if (!container) return

    let lastHudSync = 0
    const controller = createRunnerScene(container, {
      onUnsupported: (msg) => setWebglError(msg),
      onTick: (state) => {
        const now = performance.now()
        if (now - lastHudSync > 75 || state.status !== 'playing') {
          lastHudSync = now
          syncHudFromState(state)
        }
      },
      onScrollPickup: () => {
        setScrollNotice('2× Study Bonus Active! (+50)')
        setTimeout(() => setScrollNotice(''), 2200)
      },
      onGameOver: (state) => {
        syncHudFromState(state)
      },
      onAutoPause: () => {
        if (stateRef.current.status === 'playing') {
          stateRef.current.status = 'paused'
          sceneRef.current?.stopLoop()
          syncHudFromState(stateRef.current)
        }
      },
    })

    if (controller) {
      sceneRef.current = controller
      controller.setState(stateRef.current)
    }

    return () => {
      controller?.dispose()
      sceneRef.current = null
    }
  }, [syncHudFromState])

  useEffect(() => {
    const onKeyDown = (event) => {
      const tag = event.target?.tagName
      if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return

      const key = event.key.toLowerCase()
      const state = stateRef.current

      if (['arrowleft', 'arrowright', 'arrowup', 'arrowdown', ' '].includes(key)) {
        event.preventDefault()
      }

      if (key === 'arrowleft' || key === 'a') {
        requestMoveLeft(state)
      } else if (key === 'arrowright' || key === 'd') {
        requestMoveRight(state)
      } else if (key === ' ' || key === 'arrowup' || key === 'w') {
        if (state.status === 'ready') {
          startOrRestartGame()
        } else {
          requestJump(state)
        }
      } else if (key === 'arrowdown' || key === 's') {
        requestSlide(state)
      } else if (key === 'p' || key === 'escape') {
        togglePause()
      } else if (key === 'r') {
        startOrRestartGame()
      }
    }

    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [startOrRestartGame, togglePause])

  const handleTouchStart = (event) => {
    const touch = event.touches?.[0]
    if (!touch) return
    touchStartRef.current = { x: touch.clientX, y: touch.clientY }
  }

  const handleTouchEnd = (event) => {
    const start = touchStartRef.current
    const touch = event.changedTouches?.[0]
    touchStartRef.current = null
    if (!start || !touch) return

    const dx = touch.clientX - start.x
    const dy = touch.clientY - start.y
    const absX = Math.abs(dx)
    const absY = Math.abs(dy)
    const threshold = 24

    if (absX < threshold && absY < threshold) return

    const state = stateRef.current
    if (state.status === 'ready') {
      startOrRestartGame()
    }

    if (absX > absY) {
      if (dx < 0) requestMoveLeft(state)
      else requestMoveRight(state)
    } else {
      if (dy < 0) requestJump(state)
      else requestSlide(state)
    }
  }

  return (
    <div className="container adventure-page">
      <section className="adventure-heading">
        <div>
          <p className="adventure-eyebrow">EXAMMATE 3D RUNNER</p>
          <h2>Academy Scholar Run <span>✦</span></h2>
          <p>
            Dash through the ancient Academy of Wisdom, dodge barriers, slide under arches, and collect golden coins &amp; wisdom scrolls.
          </p>
        </div>
        <div className="adventure-heading-badge">🎮 3D ENDLESS RUNNER</div>
      </section>

      <section className="adventure-stats">
        <div className="adventure-stat">
          <span>⭐ SCORE {hud.multiplier > 1 ? `(${hud.multiplier}×)` : ''}</span>
          <strong>{hud.score}</strong>
        </div>
        <div className="adventure-stat">
          <span>🏆 HIGH SCORE</span>
          <strong>{highScore}</strong>
        </div>
        <div className="adventure-stat">
          <span>📏 DISTANCE</span>
          <strong>{hud.distance} m</strong>
        </div>
        <div className="adventure-stat">
          <span>🪙 COINS / SCROLLS</span>
          <strong>{hud.coins} / {hud.scrolls}</strong>
        </div>
      </section>

      <section className="adventure-game-card">
        <div className="adventure-game-toolbar">
          <div>
            <span className="adventure-live-dot" /> Academy Causeway · {hud.speed} m/s
          </div>
          <div className="adventure-toolbar-actions">
            {hud.status === 'playing' || hud.status === 'paused' ? (
              <button type="button" onClick={togglePause} className="adventure-small-button">
                {hud.status === 'paused' ? '▶ Resume' : 'Ⅱ Pause'}
              </button>
            ) : null}
            <button type="button" onClick={startOrRestartGame} className="adventure-small-button">
              ↻ {hud.status === 'ready' ? 'Start Run' : 'Restart'}
            </button>
            <button
              type="button"
              onClick={() => setShowControlGuide((prev) => !prev)}
              className="adventure-small-button"
            >
              {showControlGuide ? 'Hide Controls' : 'Show Controls'}
            </button>
          </div>
        </div>

        <div
          className="adventure-viewport adventure-3d-viewport"
          onTouchStart={handleTouchStart}
          onTouchEnd={handleTouchEnd}
        >
          <div ref={mountRef} className="adventure-canvas-host" />

          {scrollNotice && <div className="adventure-floating-bonus">{scrollNotice}</div>}

          {webglError && (
            <div className="adventure-overlay">
              <div className="adventure-overlay-panel">
                <span className="adventure-overlay-emoji">⚠️</span>
                <h3>3D Graphics Unavailable</h3>
                <p>{webglError}</p>
              </div>
            </div>
          )}

          {!webglError && hud.status !== 'playing' && (
            <div className="adventure-overlay">
              <div className="adventure-overlay-panel">
                <span className="adventure-overlay-emoji">
                  {hud.status === 'ready' ? '🏃' : hud.status === 'paused' ? '⏸️' : '🏁'}
                </span>
                <h3>
                  {hud.status === 'ready'
                    ? 'Ready to Run?'
                    : hud.status === 'paused'
                      ? 'Run Paused'
                      : 'Great Run!'}
                </h3>
                <p>
                  {hud.status === 'ready'
                    ? 'Switch between 3 lanes, jump over barriers, slide under stone arches, and collect wisdom scrolls.'
                    : hud.status === 'paused'
                      ? `Current score: ${hud.score} (${hud.distance} m).`
                      : `Final Score: ${hud.score} · Distance: ${hud.distance} m · Coins: ${hud.coins}`}
                </p>
                {hud.status === 'paused' ? (
                  <button type="button" className="adventure-primary-button" onClick={togglePause}>
                    Resume Run
                  </button>
                ) : (
                  <button type="button" className="adventure-primary-button" onClick={startOrRestartGame}>
                    {hud.status === 'ready' ? 'Start 3D Run' : 'Run Again'}
                  </button>
                )}
              </div>
            </div>
          )}
        </div>

        {showControlGuide && (
          <div className="adventure-controls">
            <div className="adventure-key-hints">
              <span><kbd>←</kbd> <kbd>→</kbd> / <kbd>A</kbd> <kbd>D</kbd> Switch Lane</span>
              <span><kbd>Space</kbd> / <kbd>↑</kbd> Jump</span>
              <span><kbd>↓</kbd> / <kbd>S</kbd> Slide</span>
              <span><kbd>P</kbd> Pause</span>
              <span><kbd>R</kbd> Restart</span>
              <span>📱 Swipe on screen</span>
            </div>

            <div className="adventure-touch-controls">
              <button
                type="button"
                aria-label="Move left"
                onClick={() => requestMoveLeft(stateRef.current)}
              >
                ◀
              </button>
              <button
                type="button"
                aria-label="Jump"
                onClick={() => requestJump(stateRef.current)}
              >
                ⬆ JUMP
              </button>
              <button
                type="button"
                aria-label="Slide"
                onClick={() => requestSlide(stateRef.current)}
              >
                ⬇ SLIDE
              </button>
              <button
                type="button"
                aria-label="Move right"
                onClick={() => requestMoveRight(stateRef.current)}
              >
                ▶
              </button>
            </div>
          </div>
        )}
      </section>

      <section className="adventure-howto">
        <h3>✨ Academy Runner Guide</h3>
        <div className="adventure-howto-grid">
          <div><span>🏃</span><strong>3-Lane Dodge</strong><p>Sidestep tall stone obelisks using Left/Right or swipe.</p></div>
          <div><span>🦘</span><strong>Jump Barriers</strong><p>Press Space or swipe up to vault low crimson barricades.</p></div>
          <div><span>⚡</span><strong>Slide Arches</strong><p>Press Down or swipe down to duck under overhead stone beams.</p></div>
          <div><span>📜</span><strong>Wisdom Scrolls</strong><p>Collect glowing cyan scrolls for +50 pts and a 2× multiplier.</p></div>
        </div>
      </section>
    </div>
  )
}
