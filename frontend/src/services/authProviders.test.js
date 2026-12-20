import assert from 'node:assert/strict'
import test from 'node:test'
import {
  DEFAULT_AUTH_PROVIDERS,
  loadAuthProvidersWithRetry,
  normalizeAuthProviders,
  resetAuthProvidersInFlightForTests,
} from './authProviders.js'

test('normalizeAuthProviders validates payload and preserves google flag', () => {
  assert.deepEqual(normalizeAuthProviders({ emailPassword: true, google: true }), {
    emailPassword: true,
    google: true,
  })
  assert.deepEqual(normalizeAuthProviders({ google: false }), {
    emailPassword: true,
    google: false,
  })
  assert.throws(() => normalizeAuthProviders(null))
  assert.throws(() => normalizeAuthProviders('<html>not json</html>'))
  assert.throws(() => normalizeAuthProviders({ emailPassword: true }))
  assert.equal(DEFAULT_AUTH_PROVIDERS.google, false)
})

test('loadAuthProvidersWithRetry retries transient failures and succeeds', async () => {
  resetAuthProvidersInFlightForTests()
  let calls = 0
  const result = await loadAuthProvidersWithRetry(
    async () => {
      calls += 1
      if (calls < 3) {
        throw new Error('Backend waking up')
      }
      return { emailPassword: true, google: true }
    },
    { retries: 2, retryDelayMs: 1 }
  )

  assert.equal(calls, 3)
  assert.deepEqual(result, { emailPassword: true, google: true })
})

test('loadAuthProvidersWithRetry deduplicates concurrent StrictMode calls', async () => {
  resetAuthProvidersInFlightForTests()
  let calls = 0
  const fetcher = async () => {
    calls += 1
    await new Promise((resolve) => setTimeout(resolve, 10))
    return { emailPassword: true, google: true }
  }

  const [first, second] = await Promise.all([
    loadAuthProvidersWithRetry(fetcher, { retries: 0 }),
    loadAuthProvidersWithRetry(fetcher, { retries: 0 }),
  ])

  assert.equal(calls, 1)
  assert.deepEqual(first, { emailPassword: true, google: true })
  assert.deepEqual(second, { emailPassword: true, google: true })
})

test('loadAuthProvidersWithRetry throws after exhausting retries and allows subsequent retry', async () => {
  resetAuthProvidersInFlightForTests()
  let shouldFail = true
  const fetcher = async () => {
    if (shouldFail) {
      throw new Error('Network error')
    }
    return { emailPassword: true, google: true }
  }

  await assert.rejects(
    () => loadAuthProvidersWithRetry(fetcher, { retries: 1, retryDelayMs: 1 }),
    /Network error/
  )

  shouldFail = false
  const recovered = await loadAuthProvidersWithRetry(fetcher, { retries: 0 })
  assert.deepEqual(recovered, { emailPassword: true, google: true })
})
