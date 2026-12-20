export const DEFAULT_AUTH_PROVIDERS = Object.freeze({
  emailPassword: true,
  google: false,
})

let inFlightProvidersPromise = null

export function normalizeAuthProviders(data) {
  if (!data || typeof data !== 'object' || typeof data.google !== 'boolean') {
    throw new Error('Invalid auth providers response from server.')
  }
  return {
    emailPassword: data.emailPassword !== false,
    google: data.google,
  }
}

export function resetAuthProvidersInFlightForTests() {
  inFlightProvidersPromise = null
}

/**
 * Fetches auth provider availability, deduplicating concurrent calls (e.g. React StrictMode)
 * and retrying transient failures before surfacing an error.
 */
export function loadAuthProvidersWithRetry(
  fetchProviders,
  { retries = 2, retryDelayMs = 800 } = {}
) {
  if (inFlightProvidersPromise) {
    return inFlightProvidersPromise
  }

  const run = async () => {
    let lastError
    for (let attempt = 0; attempt <= retries; attempt += 1) {
      try {
        const raw = await fetchProviders()
        return normalizeAuthProviders(raw)
      } catch (err) {
        lastError = err
        if (attempt < retries && retryDelayMs > 0) {
          await new Promise((resolve) => setTimeout(resolve, retryDelayMs))
        }
      }
    }
    throw lastError
  }

  inFlightProvidersPromise = run().finally(() => {
    inFlightProvidersPromise = null
  })

  return inFlightProvidersPromise
}
