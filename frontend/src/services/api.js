const rawBaseUrl = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080'
export const API_BASE_URL = rawBaseUrl.replace(/\/+$/, '')

export const getStoredToken = () =>
  localStorage.getItem('token') ||
  localStorage.getItem('jwtToken') ||
  localStorage.getItem('authToken') ||
  localStorage.getItem('accessToken')

export const clearAuthStorage = () => {
  localStorage.removeItem('token')
  localStorage.removeItem('jwtToken')
  localStorage.removeItem('authToken')
  localStorage.removeItem('accessToken')
  localStorage.removeItem('userId')
  localStorage.removeItem('userName')
  localStorage.removeItem('userEmail')
}

export class ApiError extends Error {
  constructor(message, status, data = null) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.data = data
  }
}

let unauthorizedHandler = null

export const setUnauthorizedHandler = (handler) => {
  unauthorizedHandler = handler
}

async function parseResponseBody(response) {
  const contentType = response.headers.get('content-type') || ''
  const text = await response.text()
  if (!text) {
    return null
  }
  if (contentType.includes('application/json')) {
    try {
      return JSON.parse(text)
    } catch {
      return text
    }
  }
  try {
    return JSON.parse(text)
  } catch {
    return text
  }
}

async function request(path, options = {}) {
  const { auth = true, headers = {}, timeoutMs = 25000, ...rest } = options
  const token = getStoredToken()

  const finalHeaders = {
    ...headers,
  }

  if (auth && token) {
    finalHeaders.Authorization = `Bearer ${token}`
  }

  const controller = new AbortController()
  const timeoutId = setTimeout(() => controller.abort(), timeoutMs)

  let response
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      ...rest,
      headers: finalHeaders,
      signal: controller.signal,
    })
  } catch (err) {
    if (err?.name === 'AbortError') {
      throw new ApiError('Request timed out. Please check your connection and try again.', 408)
    }
    throw err
  } finally {
    clearTimeout(timeoutId)
  }

  const data = await parseResponseBody(response)

  if (!response.ok) {
    const errorMessage =
      (data && typeof data === 'object' && (data.message || data.answer || data.error)) ||
      (typeof data === 'string' && data) ||
      `Request failed with status ${response.status}`

    if (response.status === 401 && auth && typeof unauthorizedHandler === 'function') {
      unauthorizedHandler(errorMessage)
    }

    throw new ApiError(errorMessage, response.status, data)
  }

  return data
}

export const api = {
  checkHealth: () => request('/api/health', { auth: false }),

  getAuthProviders: () => request('/api/auth/providers', { auth: false }),

  getGoogleAuthUrl: () => `${API_BASE_URL}/oauth2/authorization/google`,

  exchangeOAuthCode: (code) =>
    request('/api/auth/oauth2/exchange', {
      method: 'POST',
      auth: false,
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ code }),
    }),

  login: (credentials) =>
    request('/api/auth/login', {
      method: 'POST',
      auth: false,
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(credentials),
    }),

  register: (payload) =>
    request('/api/auth/register', {
      method: 'POST',
      auth: false,
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    }),

  getProfile: () => request('/api/auth/me'),

  logout: () =>
    request('/api/auth/logout', {
      method: 'POST',
    }),

  getProviders: () => request('/api/answers/providers'),

  getAiModels: () => request('/api/ai/models'),

  checkAiHealth: (provider = null) =>
    request(provider ? `/api/ai/health?provider=${encodeURIComponent(provider)}` : '/api/ai/health', {
      timeoutMs: 60000,
    }),

  generateAnswer: (payload) =>
    request('/api/answers/generate', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
      timeoutMs: 95000,
    }),

  getAnswerHistory: () => request('/api/answers/history'),

  getAnswerById: (id) => request(`/api/answers/${id}`),

  updateAnswer: (id, payload) =>
    request(`/api/answers/${id}`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    }),

  deleteAnswer: (id) =>
    request(`/api/answers/${id}`, {
      method: 'DELETE',
    }),

  getQuestionPapers: () => request('/api/question-paper'),

  getPaperQuestions: (paperId) => request(`/api/question-paper/${paperId}/questions`),

  deleteQuestionPaper: (paperId) =>
    request(`/api/question-paper/${paperId}`, {
      method: 'DELETE',
    }),

  uploadQuestionPaper: (file, onProgress) =>
    new Promise((resolve, reject) => {
      const token = getStoredToken()
      const xhr = new XMLHttpRequest()
      xhr.open('POST', `${API_BASE_URL}/api/question-paper/upload`)
      xhr.timeout = 60000
      if (token) {
        xhr.setRequestHeader('Authorization', `Bearer ${token}`)
      }

      xhr.upload.onprogress = (event) => {
        if (event.lengthComputable && typeof onProgress === 'function') {
          const percent = Math.round((event.loaded / event.total) * 100)
          onProgress(percent)
        }
      }

      xhr.onload = () => {
        let data
        try {
          data = xhr.responseText ? JSON.parse(xhr.responseText) : null
        } catch {
          data = xhr.responseText
        }

        if (xhr.status >= 200 && xhr.status < 300) {
          resolve(data)
          return
        }

        const errorMessage =
          (data && typeof data === 'object' && (data.message || data.error)) ||
          (typeof data === 'string' && data) ||
          `Upload failed with status ${xhr.status}`

        if (xhr.status === 401 && typeof unauthorizedHandler === 'function') {
          unauthorizedHandler(errorMessage)
        }

        reject(new ApiError(errorMessage, xhr.status, data))
      }

      xhr.onerror = () => {
        reject(new ApiError('Network error while uploading file. Please check your connection.', 0))
      }

      xhr.ontimeout = () => {
        reject(new ApiError('PDF upload timed out. Please try again.', 408))
      }

      const formData = new FormData()
      formData.append('file', file)
      xhr.send(formData)
    }),
}
