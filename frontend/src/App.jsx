import { useState, useEffect, useCallback, useMemo, useRef, lazy, Suspense } from 'react'
import ReactMarkdown from 'react-markdown'
import remarkGfm from 'remark-gfm'
import Dashboard from './Dashboard'
import Sidebar from './Sidebar'
const ExamMateAdventure = lazy(() => import('./ExamMateAdventure'))
import {
  api,
  clearAuthStorage,
  getStoredToken,
  setUnauthorizedHandler,
} from './services/api'
import {
  DEFAULT_AUTH_PROVIDERS,
  loadAuthProvidersWithRetry,
} from './services/authProviders'
import './App.css'

const MAX_PDF_SIZE_BYTES = 10 * 1024 * 1024 // 10 MB

const GLASS_THEMES = [
  { id: 'glass-crimson', name: 'Crimson Red Glass', swatch: 'linear-gradient(135deg, #ff5c72, #8e152c)' },
  { id: 'glass-amber', name: 'Solar Yellow Glass', swatch: 'linear-gradient(135deg, #ffd447, #b87600)' },
  { id: 'glass-sunset', name: 'Sunset Red & Gold', swatch: 'linear-gradient(135deg, #ff5263, #ffd447)' },
  { id: 'glass-emerald', name: 'Emerald Mint Glass', swatch: 'linear-gradient(135deg, #48f5a3, #0e6f4a)' },
  { id: 'glass-aurora', name: 'Aurora Cyan Glass', swatch: 'linear-gradient(135deg, #4de8ff, #6b5cff)' },
  { id: 'glass-rose', name: 'Rose Quartz Glass', swatch: 'linear-gradient(135deg, #ff74ba, #8c2d8a)' },
  { id: 'glass-frost', name: 'Crystal Light Glass', swatch: 'linear-gradient(135deg, #60a5fa, #fde68a)' },
  { id: 'custom', name: 'Custom Glass Studio', swatch: 'linear-gradient(135deg, #ff4d5a, #ffd447)' },
]

const CLASSIC_THEMES = [
  { id: 'midnight', name: 'Midnight Green', swatch: '#9cf56d' },
  { id: 'ocean', name: 'Ocean Blue', swatch: '#60caff' },
  { id: 'royal', name: 'Royal Purple', swatch: '#c4a1ff' },
  { id: 'light', name: 'Clean Light', swatch: '#2878e5' },
]

const FONT_OPTIONS = [
  { id: 'inter', name: 'Inter', sample: 'Clean and modern' },
  { id: 'jakarta', name: 'Plus Jakarta Sans', sample: 'Crisp SaaS geometric' },
  { id: 'poppins', name: 'Poppins', sample: 'Friendly and rounded' },
  { id: 'outfit', name: 'Outfit', sample: 'Bold modern display' },
  { id: 'dmsans', name: 'DM Sans', sample: 'Minimalist and balanced' },
  { id: 'space', name: 'Space Grotesk', sample: 'Sharp tech aesthetic' },
  { id: 'nunito', name: 'Nunito', sample: 'Soft and approachable' },
  { id: 'roboto', name: 'Roboto', sample: 'Simple and readable' },
  { id: 'merriweather', name: 'Merriweather', sample: 'Classic and formal' },
  { id: 'lora', name: 'Lora', sample: 'Editorial book serif' },
  { id: 'jetbrains', name: 'JetBrains Mono', sample: 'Focused code & notes' },
]

const ACCENT_PRESETS = [
  { label: 'Crimson Red', color: '#ff4d5a' },
  { label: 'Solar Yellow', color: '#ffd447' },
  { label: 'Coral Orange', color: '#ff7e47' },
  { label: 'Emerald Mint', color: '#3ef29b' },
  { label: 'Cyan Sky', color: '#4de8ff' },
  { label: 'Royal Violet', color: '#b78bfa' },
  { label: 'Rose Pink', color: '#ff6eb4' },
  { label: 'Cobalt Blue', color: '#3b82f6' },
]

function hexToRgb(hex) {
  const clean = (hex || '').replace('#', '')
  if (!/^[0-9a-fA-F]{6}$/.test(clean)) return { r: 255, g: 77, b: 90 }
  return {
    r: parseInt(clean.slice(0, 2), 16),
    g: parseInt(clean.slice(2, 4), 16),
    b: parseInt(clean.slice(4, 6), 16),
  }
}

function darkenHex(hex, factor = 0.78) {
  const { r, g, b } = hexToRgb(hex)
  const clamp = (v) => Math.max(0, Math.min(255, Math.round(v)))
  const toHex = (v) => clamp(v).toString(16).padStart(2, '0')
  return `#${toHex(r * factor)}${toHex(g * factor)}${toHex(b * factor)}`
}

function getContrastInk(hex) {
  const { r, g, b } = hexToRgb(hex)
  const luminance = (0.299 * r + 0.587 * g + 0.114 * b) / 255
  return luminance > 0.62 ? '#121212' : '#ffffff'
}

function hexToRgba(hex, alpha) {
  const { r, g, b } = hexToRgb(hex)
  return `rgba(${r}, ${g}, ${b}, ${alpha})`
}

function formatBytes(bytes) {
  if (!bytes || bytes <= 0) return '0 B'
  const units = ['B', 'KB', 'MB']
  const idx = Math.min(Math.floor(Math.log(bytes) / Math.log(1024)), units.length - 1)
  return `${(bytes / 1024 ** idx).toFixed(idx === 0 ? 0 : 1)} ${units[idx]}`
}

function formatTimestamp(isoString) {
  if (!isoString) return ''
  const date = new Date(isoString)
  if (Number.isNaN(date.getTime())) return ''
  return date.toLocaleString(undefined, {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  })
}

const oauthExchangeCache = new Map()

function exchangeOAuthCodeOnce(code) {
  if (!oauthExchangeCache.has(code)) {
    const promise = api.exchangeOAuthCode(code).finally(() => {
      setTimeout(() => {
        if (oauthExchangeCache.get(code) === promise) {
          oauthExchangeCache.delete(code)
        }
      }, 0)
    })
    oauthExchangeCache.set(code, promise)
  }
  return oauthExchangeCache.get(code)
}

function clearOAuthParamsFromUrl() {
  const url = new URL(window.location.href)
  url.searchParams.delete('oauth_code')
  url.searchParams.delete('oauth_error')
  window.history.replaceState({}, document.title, `${url.pathname}${url.search}${url.hash}`)
}

function App() {
  // -----------------------------
  // Authentication & Profile
  // -----------------------------
  const [isAuthenticated, setIsAuthenticated] = useState(() => Boolean(getStoredToken()))
  const [userProfile, setUserProfile] = useState(() => ({
    userId: localStorage.getItem('userId') || null,
    name: localStorage.getItem('userName') || '',
    email: localStorage.getItem('userEmail') || '',
    role: 'STUDENT',
    createdAt: null,
  }))
  const [authMode, setAuthMode] = useState('login')
  const [authProviders, setAuthProviders] = useState(DEFAULT_AUTH_PROVIDERS)
  const [authProvidersLoading, setAuthProvidersLoading] = useState(() => !getStoredToken())
  const [authProvidersError, setAuthProvidersError] = useState('')
  const [oauthLoading, setOauthLoading] = useState(false)
  const [loginEmail, setLoginEmail] = useState('')
  const [loginPassword, setLoginPassword] = useState('')
  const [showLoginPassword, setShowLoginPassword] = useState(false)
  const [loginLoading, setLoginLoading] = useState(false)
  const [loginError, setLoginError] = useState('')

  const [registerName, setRegisterName] = useState('')
  const [registerEmail, setRegisterEmail] = useState('')
  const [registerPassword, setRegisterPassword] = useState('')
  const [showRegisterPassword, setShowRegisterPassword] = useState(false)
  const [registerLoading, setRegisterLoading] = useState(false)
  const [registerError, setRegisterError] = useState('')
  const [registerSuccess, setRegisterSuccess] = useState('')

  // -----------------------------
  // Navigation & Appearance
  // -----------------------------
  const [activePage, setActivePage] = useState('dashboard')
  const [theme, setTheme] = useState(() => localStorage.getItem('exammate-theme') || 'midnight')
  const [font, setFont] = useState(() => localStorage.getItem('exammate-font') || 'inter')
  const [customAccentEnabled, setCustomAccentEnabled] = useState(
    () => localStorage.getItem('exammate-custom-accent-enabled') === 'true'
  )
  const [customAccentColor, setCustomAccentColor] = useState(
    () => localStorage.getItem('exammate-custom-accent') || '#ff4d5a'
  )
  const [customGlowColor, setCustomGlowColor] = useState(
    () => localStorage.getItem('exammate-custom-glow') || '#ffd447'
  )
  const [glassBlur, setGlassBlur] = useState(
    () => Number(localStorage.getItem('exammate-glass-blur') || 18)
  )
  const [cardRadius, setCardRadius] = useState(
    () => localStorage.getItem('exammate-card-radius') || 'balanced'
  )
  const [uiDensity, setUiDensity] = useState(
    () => localStorage.getItem('exammate-ui-density') || 'comfortable'
  )
  const [textScale, setTextScale] = useState(
    () => localStorage.getItem('exammate-text-scale') || 'medium'
  )

  useEffect(() => {
    localStorage.setItem('exammate-theme', theme)
  }, [theme])

  useEffect(() => {
    localStorage.setItem('exammate-font', font)
  }, [font])

  useEffect(() => {
    localStorage.setItem('exammate-custom-accent-enabled', String(customAccentEnabled))
    localStorage.setItem('exammate-custom-accent', customAccentColor)
    localStorage.setItem('exammate-custom-glow', customGlowColor)
    localStorage.setItem('exammate-glass-blur', String(glassBlur))
    localStorage.setItem('exammate-card-radius', cardRadius)
    localStorage.setItem('exammate-ui-density', uiDensity)
    localStorage.setItem('exammate-text-scale', textScale)
  }, [
    customAccentEnabled,
    customAccentColor,
    customGlowColor,
    glassBlur,
    cardRadius,
    uiDensity,
    textScale,
  ])

  // -----------------------------
  // Question & Answer Generation
  // -----------------------------
  const [question, setQuestion] = useState('')
  const [selectedQuestionId, setSelectedQuestionId] = useState(null)
  const [marks, setMarks] = useState(13)
  const [expectedLength, setExpectedLength] = useState('3 pages')
  const [language, setLanguage] = useState('Simple English')
  const [aiProvider, setAiProvider] = useState('gemini')
  const [aiModel, setAiModel] = useState('gemini-3.8-flash')
  const [aiHubProviders, setAiHubProviders] = useState([])
  const [aiHubModels, setAiHubModels] = useState([])
  const [providerHealth, setProviderHealth] = useState([])
  const [healthLoading, setHealthLoading] = useState(false)
  const [allowFallback, setAllowFallback] = useState(true)
  const [providerStatus, setProviderStatus] = useState({ gemini: true, groq: true })
  const [includeDiagram, setIncludeDiagram] = useState(true)
  const [includeTable, setIncludeTable] = useState(true)
  const [includeExamples, setIncludeExamples] = useState(true)

  const [answer, setAnswer] = useState('')
  const [activeAnswerId, setActiveAnswerId] = useState(null)
  const [usedProviderLabel, setUsedProviderLabel] = useState('')
  const [usedModelLabel, setUsedModelLabel] = useState('')
  const [fallbackNotice, setFallbackNotice] = useState('')
  const [isEditingAnswer, setIsEditingAnswer] = useState(false)
  const [editedAnswerText, setEditedAnswerText] = useState('')
  const [savingEdit, setSavingEdit] = useState(false)
  const [copiedAnswer, setCopiedAnswer] = useState(false)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [statusBanner, setStatusBanner] = useState('')

  // -----------------------------
  // History
  // -----------------------------
  const [answerHistory, setAnswerHistory] = useState([])
  const [historyLoading, setHistoryLoading] = useState(false)
  const [historyError, setHistoryError] = useState('')
  const [historySearch, setHistorySearch] = useState('')
  const [historyProviderFilter, setHistoryProviderFilter] = useState('all')

  // -----------------------------
  // PDF Upload & Saved Papers
  // -----------------------------
  const fileInputRef = useRef(null)
  const [selectedFile, setSelectedFile] = useState(null)
  const [isDragActive, setIsDragActive] = useState(false)
  const [uploadProgress, setUploadProgress] = useState(0)
  const [uploadLoading, setUploadLoading] = useState(false)
  const [paperError, setPaperError] = useState('')
  const [paperSuccess, setPaperSuccess] = useState('')
  const [questions, setQuestions] = useState([])
  const [savedPapers, setSavedPapers] = useState([])
  const [selectedPaperId, setSelectedPaperId] = useState('')
  const [papersLoading, setPapersLoading] = useState(false)

  // -----------------------------
  // Session / Logout
  // -----------------------------
  const resetWorkspaceState = useCallback(() => {
    setIsAuthenticated(false)
    setUserProfile({ userId: null, name: '', email: '', role: 'STUDENT', createdAt: null })
    setAnswerHistory([])
    setSavedPapers([])
    setAnswer('')
    setActiveAnswerId(null)
    setQuestions([])
    setSelectedQuestionId(null)
    setSelectedPaperId('')
    setSelectedFile(null)
    setError('')
    setPaperError('')
    setStatusBanner('')
    setOauthLoading(false)
  }, [])

  const handleLogout = useCallback(async (sessionExpiredMessage = '') => {
    const token = getStoredToken()
    if (token && !sessionExpiredMessage) {
      try {
        await api.logout()
      } catch {
        // Proceed with local cleanup even if backend logout fails
      }
    }
    clearAuthStorage()
    resetWorkspaceState()
    if (sessionExpiredMessage) {
      setLoginError(sessionExpiredMessage)
    }
  }, [resetWorkspaceState])

  useEffect(() => {
    setUnauthorizedHandler(() => {
      handleLogout('Your session has expired. Please log in again.')
    })
    return () => setUnauthorizedHandler(null)
  }, [handleLogout])

  useEffect(() => {
    if (isAuthenticated) {
      return undefined
    }
    let active = true

    const fetchProviders = async () => {
      setAuthProvidersLoading(true)
      setAuthProvidersError('')
      try {
        const providers = await loadAuthProvidersWithRetry(() => api.getAuthProviders())
        if (!active) return
        setAuthProviders(providers)
      } catch {
        if (!active) return
        setAuthProvidersError('Unable to reach server to check Google Sign-In.')
      } finally {
        if (active) {
          setAuthProvidersLoading(false)
        }
      }
    }

    fetchProviders()

    return () => {
      active = false
    }
  }, [isAuthenticated])

  useEffect(() => {
    let active = true
    const params = new URLSearchParams(window.location.search)
    const oauthCode = params.get('oauth_code')
    const oauthError = params.get('oauth_error')

    if (!oauthCode && !oauthError) {
      return undefined
    }

    if (oauthError) {
      Promise.resolve().then(() => {
        if (!active) return
        clearOAuthParamsFromUrl()
        setLoginError(oauthError)
        setOauthLoading(false)
      })
      return () => {
        active = false
      }
    }

    const completeOAuthLogin = async () => {
      setOauthLoading(true)
      try {
        const data = await exchangeOAuthCodeOnce(oauthCode)
        if (!active) return
        clearOAuthParamsFromUrl()
        if (!data?.token) {
          throw new Error('Google sign-in completed, but no JWT token was returned.')
        }
        localStorage.setItem('token', data.token)
        if (data.userId !== undefined) localStorage.setItem('userId', String(data.userId))
        if (data.name) localStorage.setItem('userName', data.name)
        if (data.email) localStorage.setItem('userEmail', data.email)
        setUserProfile((prev) => ({
          ...prev,
          userId: data.userId ?? prev.userId,
          name: data.name || prev.name,
          email: data.email || prev.email,
        }))
        setLoginError('')
        setIsAuthenticated(true)
      } catch (err) {
        if (!active) return
        clearOAuthParamsFromUrl()
        setLoginError(err.message || 'Unable to complete Google Sign-In.')
      } finally {
        if (active) {
          oauthExchangeCache.delete(oauthCode)
          setOauthLoading(false)
        }
      }
    }

    completeOAuthLogin()
    return () => {
      active = false
    }
  }, [])

  // -----------------------------
  // Data Loaders
  // -----------------------------
  const loadSavedPapers = useCallback(async () => {
    setPapersLoading(true)
    try {
      const data = await api.getQuestionPapers()
      setSavedPapers(Array.isArray(data) ? data : [])
    } catch (err) {
      console.error('Failed to load saved question papers:', err)
      setPaperError(err.message || 'Unable to load saved question papers.')
    } finally {
      setPapersLoading(false)
    }
  }, [])

  const loadAnswerHistory = useCallback(async () => {
    setHistoryLoading(true)
    setHistoryError('')
    try {
      const data = await api.getAnswerHistory()
      setAnswerHistory(Array.isArray(data) ? data : [])
    } catch (err) {
      console.error('Failed to load answer history:', err)
      setHistoryError(err.message || 'Unable to load answer history.')
    } finally {
      setHistoryLoading(false)
    }
  }, [])

  useEffect(() => {
    if (!isAuthenticated) {
      return
    }
    let active = true

    const bootstrapWorkspace = async () => {
      try {
        const [profile, providers, aiHub, papers, history] = await Promise.all([
          api.getProfile().catch(() => null),
          api.getProviders().catch(() => null),
          api.getAiModels().catch(() => null),
          api.getQuestionPapers().catch((err) => {
            if (active) setPaperError(err.message || 'Unable to load saved question papers.')
            return null
          }),
          api.getAnswerHistory().catch((err) => {
            if (active) setHistoryError(err.message || 'Unable to load answer history.')
            return null
          }),
        ])
        if (!active) return
        if (profile) {
          setUserProfile(profile)
          if (profile.name) localStorage.setItem('userName', profile.name)
          if (profile.email) localStorage.setItem('userEmail', profile.email)
          if (profile.userId !== undefined) localStorage.setItem('userId', String(profile.userId))
        }
        if (providers && typeof providers === 'object') {
          setProviderStatus(providers)
        }
        if (aiHub) {
          if (Array.isArray(aiHub.providers)) setAiHubProviders(aiHub.providers)
          if (Array.isArray(aiHub.models)) setAiHubModels(aiHub.models)
        }
        if (Array.isArray(papers)) {
          setSavedPapers(papers)
        }
        if (Array.isArray(history)) {
          setAnswerHistory(history)
        }
      } catch (err) {
        console.error('Failed to bootstrap workspace:', err)
      }
    }

    bootstrapWorkspace()
    return () => {
      active = false
    }
  }, [isAuthenticated])

  // -----------------------------
  // Auth Handlers
  // -----------------------------
  const handleGoogleAuth = async (setFormError) => {
    if (oauthLoading || authProvidersLoading) {
      return
    }
    setFormError('')

    let googleEnabled = authProviders.google
    if (!googleEnabled) {
      setAuthProvidersLoading(true)
      setAuthProvidersError('')
      try {
        const providers = await loadAuthProvidersWithRetry(() => api.getAuthProviders(), {
          retries: 1,
          retryDelayMs: 500,
        })
        setAuthProviders(providers)
        googleEnabled = providers.google
      } catch {
        setAuthProvidersError('Unable to reach server to check Google Sign-In.')
        setFormError('Unable to reach server to start Google Sign-In. Please try again.')
        return
      } finally {
        setAuthProvidersLoading(false)
      }
    }

    if (!googleEnabled) {
      setFormError(
        'Google Sign-In is not configured on the backend yet (set GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET).'
      )
      return
    }

    setOauthLoading(true)
    window.location.href = api.getGoogleAuthUrl()
  }

  const getGoogleButtonLabel = (mode) => {
    if (oauthLoading) {
      return 'Completing Google Sign-In...'
    }
    if (authProvidersLoading) {
      return 'Checking Google Sign-In...'
    }
    if (authProvidersError) {
      return mode === 'register' ? 'Retry Google Sign-Up' : 'Retry Google Sign-In'
    }
    if (authProviders.google) {
      return mode === 'register' ? 'Sign up with Google' : 'Continue with Google'
    }
    return mode === 'register'
      ? 'Sign up with Google (Server Setup Required)'
      : 'Continue with Google (Server Setup Required)'
  }

  const handleLogin = async (event) => {
    event.preventDefault()

    const trimmedEmail = loginEmail.trim()
    if (!trimmedEmail || !loginPassword) {
      setLoginError('Please enter your email and password.')
      return
    }

    setLoginLoading(true)
    setLoginError('')
    setRegisterSuccess('')

    try {
      const data = await api.login({
        email: trimmedEmail,
        password: loginPassword,
      })

      if (!data?.token) {
        throw new Error('Login succeeded, but no JWT token was returned.')
      }

      localStorage.setItem('token', data.token)
      if (data.userId !== undefined) localStorage.setItem('userId', String(data.userId))
      if (data.name) localStorage.setItem('userName', data.name)
      if (data.email) localStorage.setItem('userEmail', data.email)

      setUserProfile((prev) => ({
        ...prev,
        userId: data.userId ?? prev.userId,
        name: data.name || prev.name,
        email: data.email || prev.email,
      }))
      setLoginPassword('')
      setIsAuthenticated(true)
    } catch (err) {
      console.error('Login error:', err)
      setLoginError(err.message || 'Unable to login.')
    } finally {
      setLoginLoading(false)
    }
  }

  const handleRegister = async (event) => {
    event.preventDefault()

    const trimmedName = registerName.trim()
    const trimmedEmail = registerEmail.trim()

    if (!trimmedName || !trimmedEmail || !registerPassword) {
      setRegisterError('Please fill in all fields.')
      return
    }
    if (registerPassword.length < 6) {
      setRegisterError('Password must be at least 6 characters long.')
      return
    }

    setRegisterLoading(true)
    setRegisterError('')
    setRegisterSuccess('')

    try {
      await api.register({
        name: trimmedName,
        email: trimmedEmail,
        password: registerPassword,
      })

      setLoginEmail(trimmedEmail)
      setRegisterName('')
      setRegisterEmail('')
      setRegisterPassword('')
      setRegisterSuccess('Account created successfully! Please log in.')
      setAuthMode('login')
    } catch (err) {
      console.error('Registration error:', err)
      setRegisterError(err.message || 'Unable to create your account.')
    } finally {
      setRegisterLoading(false)
    }
  }

  // -----------------------------
  // Paper & File Handlers
  // -----------------------------
  const validateAndSelectFile = (file) => {
    setPaperError('')
    setPaperSuccess('')
    if (!file) {
      setSelectedFile(null)
      return
    }
    if (!file.name.toLowerCase().endsWith('.pdf')) {
      setSelectedFile(null)
      setPaperError('Only PDF (.pdf) files are supported.')
      return
    }
    if (file.size === 0) {
      setSelectedFile(null)
      setPaperError('The selected PDF file is empty.')
      return
    }
    if (file.size > MAX_PDF_SIZE_BYTES) {
      setSelectedFile(null)
      setPaperError('PDF file exceeds the 10 MB limit. Please choose a smaller file.')
      return
    }
    setSelectedFile(file)
  }

  const handleDrop = (event) => {
    event.preventDefault()
    setIsDragActive(false)
    const droppedFile = event.dataTransfer?.files?.[0]
    if (droppedFile) {
      validateAndSelectFile(droppedFile)
    }
  }

  const loadPaperQuestions = async (paperId) => {
    setSelectedPaperId(String(paperId || ''))
    setPaperError('')
    setPaperSuccess('')

    if (!paperId) {
      setQuestions([])
      setSelectedQuestionId(null)
      return
    }

    setUploadLoading(true)
    try {
      const data = await api.getPaperQuestions(paperId)
      setQuestions(
        (Array.isArray(data) ? data : []).map((item) => ({
          id: item.id,
          questionNumber: item.questionNumber,
          question: item.question,
          marks: item.marks,
          part: item.part,
        }))
      )
      setSelectedQuestionId(null)
    } catch (err) {
      console.error('Failed to load questions:', err)
      setPaperError(err.message || 'Unable to load questions for this paper.')
    } finally {
      setUploadLoading(false)
    }
  }

  const uploadQuestionPaper = async () => {
    if (!selectedFile) {
      setPaperError('Please select a PDF file first.')
      return
    }

    setUploadLoading(true)
    setUploadProgress(0)
    setPaperError('')
    setPaperSuccess('')
    setQuestions([])
    setSelectedQuestionId(null)

    try {
      const data = await api.uploadQuestionPaper(selectedFile, setUploadProgress)
      setSelectedPaperId(String(data.questionPaperId))

      const savedQuestions = await api.getPaperQuestions(data.questionPaperId)
      const mapped = (Array.isArray(savedQuestions) ? savedQuestions : []).map((item) => ({
        id: item.id,
        questionNumber: item.questionNumber,
        question: item.question,
        marks: item.marks,
        part: item.part,
      }))

      setQuestions(mapped)
      setSelectedFile(null)
      if (fileInputRef.current) {
        fileInputRef.current.value = ''
      }
      setPaperSuccess(`Uploaded "${data.fileName}" and extracted ${mapped.length} question(s).`)
      await loadSavedPapers()
    } catch (err) {
      console.error('Question paper upload error:', err)
      setPaperError(err.message || 'Unable to upload question paper.')
    } finally {
      setUploadLoading(false)
      setUploadProgress(0)
    }
  }

  const deleteQuestionPaper = async (paperId) => {
    if (!window.confirm('Are you sure you want to delete this question paper? Your saved answers will be kept in History.')) {
      return
    }

    try {
      setPapersLoading(true)
      setPaperError('')
      setPaperSuccess('')

      await api.deleteQuestionPaper(paperId)

      setSavedPapers((prev) => prev.filter((paper) => paper.id !== Number(paperId)))
      if (selectedPaperId === String(paperId)) {
        setSelectedPaperId('')
        setQuestions([])
        setSelectedQuestionId(null)
      }
      setPaperSuccess('Question paper deleted successfully.')
    } catch (err) {
      console.error('Failed to delete question paper:', err)
      setPaperError(err.message || 'Unable to delete question paper.')
    } finally {
      setPapersLoading(false)
    }
  }

  const selectQuestionForAnswer = (item) => {
    setSelectedQuestionId(item.id || null)
    setQuestion(item.question)
    setMarks(item.marks || 10)
    setAnswer('')
    setActiveAnswerId(null)
    setUsedProviderLabel('')
    setFallbackNotice('')
    setIsEditingAnswer(false)
    setError('')
    setStatusBanner('')
    setActivePage('generate')
  }

  // -----------------------------
  // Answer Generation & History
  // -----------------------------
  const generateAnswer = async (providerOverride = null, modelOverride = null) => {
    const chosenProvider = typeof providerOverride === 'string' ? providerOverride : aiProvider
    const chosenModel = typeof modelOverride === 'string'
      ? modelOverride
      : (typeof providerOverride === 'string'
        ? (aiHubProviders.find((p) => p.id === providerOverride)?.defaultModel || '')
        : aiModel)

    if (typeof providerOverride === 'string') {
      setAiProvider(providerOverride)
      if (chosenModel) setAiModel(chosenModel)
    }

    if (!question.trim()) {
      setError('Please enter or select a question.')
      return
    }

    setLoading(true)
    setError('')
    setStatusBanner('')
    setFallbackNotice('')
    setAnswer('')
    setActiveAnswerId(null)
    setUsedModelLabel('')
    setIsEditingAnswer(false)

    try {
      const data = await api.generateAnswer({
        questionId: selectedQuestionId,
        question: question.trim(),
        marks,
        expectedLength,
        language,
        aiProvider: chosenProvider,
        model: chosenModel || undefined,
        includeDiagram,
        includeTable,
        includeExamples,
        allowFallback,
      })

      setAnswer(data.answer)
      setActiveAnswerId(data.id ?? null)
      setUsedProviderLabel(data.provider || chosenProvider)
      setUsedModelLabel(data.model || chosenModel || '')
      setEditedAnswerText(data.answer)
      if (data.fallbackUsed) {
        setFallbackNotice(
          `Primary provider was unavailable; generated safely using ${data.provider}${data.model ? ` (${data.model})` : ''}.`
        )
      }
      setStatusBanner('Answer generated and saved to your history.')
      loadAnswerHistory()
    } catch (err) {
      console.error('ExamMate API Error:', err)
      setError(err.message || 'Unable to connect to the backend server.')
    } finally {
      setLoading(false)
    }
  }

  const runProviderHealthCheck = async () => {
    setHealthLoading(true)
    try {
      const statuses = await api.checkAiHealth()
      setProviderHealth(Array.isArray(statuses) ? statuses : [])
    } catch (err) {
      setError(err.message || 'Unable to check AI provider health.')
    } finally {
      setHealthLoading(false)
    }
  }

  const handleProviderChange = (nextProvider) => {
    setAiProvider(nextProvider)
    const providerModels = aiHubModels.filter((m) => m.provider === nextProvider)
    const defaultModel =
      providerModels.find((m) => m.defaultForProvider)?.modelId ||
      providerModels[0]?.modelId ||
      aiHubProviders.find((p) => p.id === nextProvider)?.defaultModel ||
      ''
    setAiModel(defaultModel)
  }

  const viewAnswerHistory = async (answerId) => {
    try {
      setError('')
      setStatusBanner('')
      const data = await api.getAnswerById(answerId)
      setQuestion(data.question)
      setMarks(data.marks)
      setAnswer(data.answer)
      setActiveAnswerId(data.id)
      setSelectedQuestionId(data.questionId ?? null)
      setAiProvider(data.provider || 'gemini')
      if (data.model) setAiModel(data.model)
      setUsedProviderLabel(data.provider || 'gemini')
      setUsedModelLabel(data.model || '')
      setEditedAnswerText(data.answer)
      setIsEditingAnswer(false)
      setFallbackNotice('')
      setActivePage('generate')
    } catch (err) {
      console.error('Failed to load saved answer:', err)
      setHistoryError(err.message || 'Unable to load the saved answer.')
    }
  }

  const saveEditedAnswer = async () => {
    if (!activeAnswerId) return
    if (!editedAnswerText.trim()) {
      setError('Answer content cannot be empty.')
      return
    }

    setSavingEdit(true)
    setError('')
    setStatusBanner('')

    try {
      const updated = await api.updateAnswer(activeAnswerId, {
        question: question.trim() || undefined,
        marks,
        answer: editedAnswerText.trim(),
      })
      setAnswer(updated.answer)
      setEditedAnswerText(updated.answer)
      setIsEditingAnswer(false)
      setStatusBanner('Saved answer updated.')
      loadAnswerHistory()
    } catch (err) {
      console.error('Failed to update answer:', err)
      setError(err.message || 'Unable to update saved answer.')
    } finally {
      setSavingEdit(false)
    }
  }

  const deleteAnswerHistory = async (answerId) => {
    if (!window.confirm('Are you sure you want to delete this saved answer?')) {
      return
    }

    try {
      setHistoryError('')
      await api.deleteAnswer(answerId)
      setAnswerHistory((prev) => prev.filter((item) => item.id !== answerId))
      if (activeAnswerId === answerId) {
        setActiveAnswerId(null)
        setAnswer('')
      }
    } catch (err) {
      console.error('Failed to delete saved answer:', err)
      setHistoryError(err.message || 'Unable to delete saved answer.')
    }
  }

  const copyAnswerToClipboard = async () => {
    if (!answer) return
    try {
      await navigator.clipboard.writeText(answer)
      setCopiedAnswer(true)
      setTimeout(() => setCopiedAnswer(false), 2000)
    } catch {
      setError('Could not copy to clipboard.')
    }
  }

  const filteredHistory = useMemo(() => {
    const query = historySearch.trim().toLowerCase()
    return answerHistory.filter((item) => {
      const matchesProvider =
        historyProviderFilter === 'all' ||
        (item.provider || '').toLowerCase() === historyProviderFilter
      if (!matchesProvider) return false
      if (!query) return true
      return (
        (item.question || '').toLowerCase().includes(query) ||
        (item.answer || '').toLowerCase().includes(query) ||
        (item.provider || '').toLowerCase().includes(query)
      )
    })
  }, [answerHistory, historySearch, historyProviderFilter])

  const groupedParts = useMemo(() => {
    const order = ['A', 'B', 'C', 'General']
    const groups = new Map()
    for (const q of questions) {
      const partKey = q.part || 'General'
      if (!groups.has(partKey)) {
        groups.set(partKey, [])
      }
      groups.get(partKey).push(q)
    }
    return [...groups.entries()].sort((a, b) => {
      const idxA = order.indexOf(a[0])
      const idxB = order.indexOf(b[0])
      return (idxA === -1 ? 99 : idxA) - (idxB === -1 ? 99 : idxB)
    })
  }, [questions])

  const partLabel = (part) => {
    if (part === 'A') return 'Part A — 2 Marks'
    if (part === 'B') return 'Part B — 13 Marks'
    if (part === 'C') return 'Part C — 10 Marks'
    return 'Extracted Questions'
  }

  const customThemeStyle = useMemo(() => {
    const style = {
      '--glass-blur': `${glassBlur}px`,
    }

    if (theme === 'custom' || customAccentEnabled) {
      const strong = darkenHex(customAccentColor, 0.78)
      const ink = getContrastInk(customAccentColor)
      style['--green'] = customAccentColor
      style['--green-strong'] = strong
      style['--accent'] = customAccentColor
      style['--accent-ink'] = ink
      style['--button-text'] = ink
      style['--border-bright'] = hexToRgba(customAccentColor, 0.55)
      style['--page-glow'] = hexToRgba(customAccentColor, 0.24)
    }

    if (theme === 'custom') {
      style['--custom-glow-a'] = hexToRgba(customAccentColor, 0.34)
      style['--custom-glow-b'] = hexToRgba(customGlowColor, 0.28)
      style['--border'] = hexToRgba(customAccentColor, 0.22)
    }

    return style
  }, [theme, customAccentEnabled, customAccentColor, customGlowColor, glassBlur])

  // -----------------------------
  // Render
  // -----------------------------
  return (
    <div
      className="app"
      data-theme={theme}
      data-font={font}
      data-radius={cardRadius}
      data-density={uiDensity}
      data-scale={textScale}
      style={customThemeStyle}
    >
      {isAuthenticated ? (
        <div className="app-layout">
          <Sidebar
            activePage={activePage}
            setActivePage={setActivePage}
            onLogout={() => handleLogout('')}
            userName={userProfile.name}
          />

          <div className="main-content">
            <header className="header">
              <div>
                <h1>ExamMate AI</h1>
                <p>AI-powered examination answer assistant</p>
              </div>
              <button
                type="button"
                className="generate-button"
                onClick={() => setActivePage('generate')}
              >
                New Answer
              </button>
            </header>

            {activePage === 'dashboard' && (
              <Dashboard
                savedPapers={savedPapers}
                answerHistory={answerHistory}
                userProfile={userProfile}
                setActivePage={setActivePage}
                onSelectPaper={async (paperId) => {
                  setActivePage('papers')
                  await loadPaperQuestions(paperId)
                }}
                onSelectAnswer={viewAnswerHistory}
              />
            )}

            {activePage === 'papers' && (
              <main className="container">
                <section className="card">
                  <h2>Upload Question Paper</h2>
                  <p className="description">
                    Upload your college question paper PDF (up to 10 MB) and ExamMate AI will extract the questions automatically.
                  </p>

                  <div
                    className={`upload-area dropzone ${isDragActive ? 'drag-active' : ''}`}
                    onDragOver={(e) => {
                      e.preventDefault()
                      setIsDragActive(true)
                    }}
                    onDragLeave={() => setIsDragActive(false)}
                    onDrop={handleDrop}
                  >
                    <input
                      ref={fileInputRef}
                      type="file"
                      accept=".pdf,application/pdf"
                      aria-label="Choose a PDF question paper"
                      onChange={(e) => validateAndSelectFile(e.target.files?.[0] || null)}
                    />

                    <button
                      type="button"
                      className="generate-button"
                      onClick={uploadQuestionPaper}
                      disabled={uploadLoading || !selectedFile}
                    >
                      {uploadLoading ? 'Extracting Questions...' : 'Upload Question Paper'}
                    </button>
                  </div>

                  <p className="upload-hint">
                    Drag and drop a PDF file here, or choose one from your device.
                  </p>

                  {selectedFile && (
                    <p className="file-name">
                      Selected: <strong>{selectedFile.name}</strong> ({formatBytes(selectedFile.size)})
                    </p>
                  )}

                  {uploadLoading && (
                    <div className="progress-wrap" role="status" aria-live="polite">
                      <div className="progress-bar">
                        <div
                          className="progress-fill"
                          style={{ width: `${Math.max(uploadProgress, 12)}%` }}
                        />
                      </div>
                      <span className="progress-text">
                        {uploadProgress < 100
                          ? `Uploading... ${uploadProgress}%`
                          : 'Processing PDF and extracting questions...'}
                      </span>
                    </div>
                  )}

                  {paperError && <div className="error">{paperError}</div>}
                  {paperSuccess && <div className="success">{paperSuccess}</div>}
                </section>

                {savedPapers.length > 0 && (
                  <section className="card">
                    <h2>Saved Question Papers</h2>
                    <p className="description">
                      Select a previously uploaded question paper to review its questions.
                    </p>

                    {papersLoading ? (
                      <p className="description">Loading saved papers...</p>
                    ) : (
                      <div className="paper-selector-row">
                        <select
                          aria-label="Saved Question Papers"
                          value={selectedPaperId}
                          onChange={(e) => loadPaperQuestions(e.target.value)}
                        >
                          <option value="">-- Select Question Paper --</option>
                          {savedPapers.map((paper) => (
                            <option key={paper.id} value={paper.id}>
                              {paper.fileName}
                              {typeof paper.questionCount === 'number'
                                ? ` (${paper.questionCount} questions)`
                                : ''}
                            </option>
                          ))}
                        </select>

                        {selectedPaperId && (
                          <button
                            type="button"
                            className="danger-button"
                            onClick={() => deleteQuestionPaper(selectedPaperId)}
                          >
                            Delete Paper
                          </button>
                        )}
                      </div>
                    )}
                  </section>
                )}

                {questions.length > 0 && (
                  <section className="card">
                    <h2>Extracted Questions</h2>
                    <p className="description">
                      Click any question to open it in the Answer Generator with its marks pre-filled.
                    </p>

                    {groupedParts.map(([part, partQuestions]) => (
                      <div className="question-section" key={part}>
                        <h3>{partLabel(part)}</h3>
                        {partQuestions.map((item, index) => (
                          <button
                            type="button"
                            key={`${item.id || item.questionNumber}-${index}`}
                            className={`question-item ${
                              selectedQuestionId && selectedQuestionId === item.id ? 'selected' : ''
                            }`}
                            onClick={() => selectQuestionForAnswer(item)}
                          >
                            <span className="question-number">{item.questionNumber}</span>
                            <span className="question-text">{item.question}</span>
                            <span className="question-marks-pill">{item.marks}M</span>
                          </button>
                        ))}
                      </div>
                    ))}
                  </section>
                )}
              </main>
            )}

            {activePage === 'generate' && (
              <main className="container">
                <section className="card">
                  <div className="answer-header">
                    <div>
                      <h2>Generate Your Answer</h2>
                      <p className="description">
                        Enter an examination question manually or select one from an uploaded question paper.
                      </p>
                    </div>
                    {selectedQuestionId && (
                      <button
                        type="button"
                        className="secondary-pill-button"
                        onClick={() => setSelectedQuestionId(null)}
                      >
                        Linked to Paper · Switch to Manual ✕
                      </button>
                    )}
                  </div>

                  <label htmlFor="question-input">Question</label>
                  <textarea
                    id="question-input"
                    className="question-box"
                    placeholder="Example: Explain normalization in DBMS with 1NF, 2NF, and 3NF."
                    value={question}
                    onChange={(e) => setQuestion(e.target.value)}
                  />

                  <div className="grid">
                    <div className="field">
                      <label htmlFor="marks-select">Marks</label>
                      <select
                        id="marks-select"
                        value={marks}
                        onChange={(e) => setMarks(Number(e.target.value))}
                      >
                        <option value={2}>2 Marks</option>
                        <option value={5}>5 Marks</option>
                        <option value={8}>8 Marks</option>
                        <option value={10}>10 Marks</option>
                        <option value={13}>13 Marks</option>
                        <option value={15}>15 Marks</option>
                        <option value={16}>16 Marks</option>
                      </select>
                    </div>

                    <div className="field">
                      <label htmlFor="length-select">Expected Length</label>
                      <select
                        id="length-select"
                        value={expectedLength}
                        onChange={(e) => setExpectedLength(e.target.value)}
                      >
                        <option>1 page</option>
                        <option>2 pages</option>
                        <option>3 pages</option>
                        <option>4 pages</option>
                        <option>5 pages</option>
                      </select>
                    </div>

                    <div className="field">
                      <label htmlFor="language-select">Language</label>
                      <select
                        id="language-select"
                        value={language}
                        onChange={(e) => setLanguage(e.target.value)}
                      >
                        <option>Simple English</option>
                        <option>English</option>
                        <option>Technical English</option>
                      </select>
                    </div>

                    <div className="field">
                      <label htmlFor="provider-select">AI Provider</label>
                      <select
                        id="provider-select"
                        value={aiProvider}
                        onChange={(e) => handleProviderChange(e.target.value)}
                      >
                        {(aiHubProviders.length > 0
                          ? aiHubProviders
                          : [
                              { id: 'gemini', displayName: 'Google Gemini', configured: providerStatus.gemini !== false },
                              { id: 'anthropic', displayName: 'Anthropic Claude', configured: providerStatus.anthropic === true },
                              { id: 'kimi', displayName: 'Moonshot AI (Kimi)', configured: providerStatus.kimi === true },
                              { id: 'groq', displayName: 'Groq', configured: providerStatus.groq !== false },
                              { id: 'hunyuan', displayName: 'Tencent Hunyuan', configured: providerStatus.hunyuan === true },
                            ]
                        ).map((provider) => (
                          <option key={provider.id} value={provider.id}>
                            {provider.displayName} {provider.configured ? '✓' : '(Credentials Missing)'}
                          </option>
                        ))}
                      </select>
                    </div>

                    <div className="field">
                      <label htmlFor="model-select">AI Model</label>
                      <select
                        id="model-select"
                        value={aiModel}
                        onChange={(e) => setAiModel(e.target.value)}
                      >
                        {aiHubModels
                          .filter((m) => m.provider === aiProvider)
                          .map((model) => (
                            <option key={model.modelId} value={model.modelId}>
                              {model.displayName} — {model.tier} {model.available ? '' : '(Unavailable)'}
                            </option>
                          ))}
                        {aiHubModels.filter((m) => m.provider === aiProvider).length === 0 && (
                          <option value={aiModel || 'default'}>{aiModel || 'Default Model'}</option>
                        )}
                      </select>
                    </div>
                  </div>

                  {(() => {
                    const selectedModelMeta = aiHubModels.find(
                      (m) => m.provider === aiProvider && m.modelId === aiModel
                    )
                    if (!selectedModelMeta) return null
                    return (
                      <div className="model-hub-card">
                        <div className="model-hub-header">
                          <div>
                            <strong>{selectedModelMeta.displayName}</strong>
                            <span className="model-hub-provider">
                              {selectedModelMeta.providerDisplayName} · {selectedModelMeta.modelId}
                            </span>
                          </div>
                          <div className="model-hub-actions">
                            <span
                              className={`availability-pill ${
                                selectedModelMeta.available ? 'available' : 'unavailable'
                              }`}
                            >
                              {selectedModelMeta.available ? 'Configured' : 'API Key Missing'}
                            </span>
                            <button
                              type="button"
                              className="secondary-pill-button"
                              onClick={runProviderHealthCheck}
                              disabled={healthLoading}
                            >
                              {healthLoading ? 'Checking...' : 'Check Provider Health'}
                            </button>
                          </div>
                        </div>
                        <p className="model-hub-description">{selectedModelMeta.description}</p>
                        <div className="capability-row">
                          {selectedModelMeta.capabilities.map((cap) => (
                            <span key={cap} className="capability-chip">
                              {cap}
                            </span>
                          ))}
                        </div>
                        {providerHealth.length > 0 && (
                          <div className="health-grid">
                            {providerHealth.map((status) => (
                              <div
                                key={status.provider}
                                className={`health-item ${
                                  status.healthy
                                    ? 'ok'
                                    : status.configured
                                      ? 'warn'
                                      : 'unconfigured'
                                }`}
                              >
                                <strong>{status.displayName}</strong>
                                <span>{status.message}</span>
                              </div>
                            ))}
                          </div>
                        )}
                      </div>
                    )
                  })()}

                  <div className="options">
                    <label className="checkbox">
                      <input
                        type="checkbox"
                        checked={includeDiagram}
                        onChange={(e) => setIncludeDiagram(e.target.checked)}
                      />
                      Include Diagram
                    </label>

                    <label className="checkbox">
                      <input
                        type="checkbox"
                        checked={includeTable}
                        onChange={(e) => setIncludeTable(e.target.checked)}
                      />
                      Include Table
                    </label>

                    <label className="checkbox">
                      <input
                        type="checkbox"
                        checked={includeExamples}
                        onChange={(e) => setIncludeExamples(e.target.checked)}
                      />
                      Include Examples
                    </label>

                    <label className="checkbox">
                      <input
                        type="checkbox"
                        checked={allowFallback}
                        onChange={(e) => setAllowFallback(e.target.checked)}
                      />
                      Auto-fallback if provider hits quota
                    </label>
                  </div>

                  {error && (
                    <div className="error">
                      <div>{error}</div>
                      <div className="retry-provider-row">
                        {(aiHubProviders.length > 0
                          ? aiHubProviders.filter((p) => p.id !== aiProvider && p.configured)
                          : Object.entries(providerStatus)
                              .filter(([id, ok]) => id !== aiProvider && ok)
                              .map(([id]) => ({ id, displayName: id }))
                        ).map((alt) => (
                          <button
                            key={alt.id}
                            type="button"
                            className="retry-provider-button"
                            onClick={() => generateAnswer(alt.id)}
                            disabled={loading}
                          >
                            Retry with {alt.displayName}
                          </button>
                        ))}
                      </div>
                    </div>
                  )}

                  {statusBanner && <div className="success">{statusBanner}</div>}
                  {fallbackNotice && <div className="info-banner">{fallbackNotice}</div>}

                  <button
                    type="button"
                    className="generate-button"
                    onClick={() => generateAnswer()}
                    disabled={loading}
                  >
                    {loading ? 'Generating Answer...' : 'Generate Answer'}
                  </button>
                </section>

                {answer && (
                  <section className="card answer-card">
                    <div className="answer-header">
                      <h2>Generated Answer</h2>
                      <div className="answer-header-actions">
                        <span className="provider">
                          {usedProviderLabel || aiProvider}
                          {usedModelLabel ? ` · ${usedModelLabel}` : ''}
                        </span>
                        <button
                          type="button"
                          className="secondary-pill-button"
                          onClick={copyAnswerToClipboard}
                        >
                          {copiedAnswer ? 'Copied ✓' : 'Copy'}
                        </button>
                        {activeAnswerId && (
                          <button
                            type="button"
                            className="secondary-pill-button"
                            onClick={() => {
                              setEditedAnswerText(answer)
                              setIsEditingAnswer((prev) => !prev)
                            }}
                          >
                            {isEditingAnswer ? 'Cancel Edit' : 'Edit & Save'}
                          </button>
                        )}
                      </div>
                    </div>

                    {isEditingAnswer ? (
                      <div className="edit-answer-area">
                        <textarea
                          className="question-box"
                          value={editedAnswerText}
                          onChange={(e) => setEditedAnswerText(e.target.value)}
                          aria-label="Edit saved answer markdown"
                        />
                        <div className="history-actions">
                          <button
                            type="button"
                            className="generate-button"
                            onClick={saveEditedAnswer}
                            disabled={savingEdit}
                          >
                            {savingEdit ? 'Saving...' : 'Save Changes'}
                          </button>
                        </div>
                      </div>
                    ) : (
                      <div className="answer">
                        <ReactMarkdown remarkPlugins={[remarkGfm]}>
                          {answer}
                        </ReactMarkdown>
                      </div>
                    )}
                  </section>
                )}
              </main>
            )}

            {activePage === 'history' && (
              <main className="container">
                <section className="card">
                  <div className="answer-header">
                    <div>
                      <h2>Answer History</h2>
                      <p className="description">
                        Search, review, edit, or delete your previously generated answers.
                      </p>
                    </div>

                    <button
                      type="button"
                      onClick={loadAnswerHistory}
                      disabled={historyLoading}
                      className="generate-button"
                    >
                      {historyLoading ? 'Loading...' : 'Refresh'}
                    </button>
                  </div>

                  <div className="history-toolbar">
                    <input
                      type="search"
                      placeholder="Search questions or answers..."
                      value={historySearch}
                      onChange={(e) => setHistorySearch(e.target.value)}
                      aria-label="Search answer history"
                    />
                    <select
                      value={historyProviderFilter}
                      onChange={(e) => setHistoryProviderFilter(e.target.value)}
                      aria-label="Filter by AI provider"
                    >
                      <option value="all">All Providers</option>
                      <option value="gemini">Google Gemini</option>
                      <option value="anthropic">Anthropic Claude</option>
                      <option value="kimi">Moonshot Kimi</option>
                      <option value="groq">Groq</option>
                      <option value="hunyuan">Tencent Hunyuan</option>
                    </select>
                  </div>

                  {historyError && <div className="error">{historyError}</div>}

                  {!historyLoading && !historyError && answerHistory.length === 0 && (
                    <p className="description">
                      No saved answers yet. Generate an answer to see it here.
                    </p>
                  )}

                  {!historyLoading &&
                    answerHistory.length > 0 &&
                    filteredHistory.length === 0 && (
                      <p className="description">
                        No answers match your current search or filter.
                      </p>
                    )}

                  <div className="history-list">
                    {filteredHistory.map((item) => (
                      <div className="history-item" key={item.id}>
                        <div className="answer-header">
                          <strong>
                            {item.questionNumber ? `Q${item.questionNumber}` : 'Manual Question'}
                          </strong>
                          <span className="provider">{item.provider}</span>
                        </div>

                        <p className="history-question">{item.question}</p>

                        <p className="history-marks">
                          {item.marks} Marks
                          {item.createdAt ? ` · ${formatTimestamp(item.createdAt)}` : ''}
                        </p>

                        <div className="history-actions">
                          <button
                            type="button"
                            onClick={() => viewAnswerHistory(item.id)}
                          >
                            View / Edit Answer
                          </button>

                          <button
                            type="button"
                            onClick={() => deleteAnswerHistory(item.id)}
                            className="delete-history-button"
                          >
                            Delete
                          </button>
                        </div>
                      </div>
                    ))}
                  </div>
                </section>
              </main>
            )}

            {activePage === 'profile' && (
              <main className="container">
                <section className="card">
                  <h2>Profile</h2>
                  <p className="description">Your ExamMate AI account details.</p>
                  <div className="profile-grid">
                    <div className="field">
                      <label>Name</label>
                      <p>{userProfile.name || 'Student'}</p>
                    </div>
                    <div className="field">
                      <label>Email</label>
                      <p>{userProfile.email || 'Not available'}</p>
                    </div>
                    <div className="field">
                      <label>Role</label>
                      <p>{userProfile.role || 'STUDENT'}</p>
                    </div>
                    <div className="field">
                      <label>Sign-In Methods</label>
                      <p>{userProfile.authProvider || 'LOCAL'}{userProfile.emailVerified ? ' · Verified' : ''}</p>
                    </div>
                    <div className="field">
                      <label>Member Since</label>
                      <p>{formatTimestamp(userProfile.createdAt) || 'Active account'}</p>
                    </div>
                    <div className="field">
                      <label>Saved Papers</label>
                      <p>{savedPapers.length}</p>
                    </div>
                    <div className="field">
                      <label>Saved Answers</label>
                      <p>{answerHistory.length}</p>
                    </div>
                  </div>
                </section>
              </main>
            )}

            {activePage === 'settings' && (
              <main className="container">
                <section className="card settings-card">
                  <h2>Appearance &amp; Personalization</h2>
                  <p className="description">
                    Choose a glassmorphism or classic theme, switch typography, or build your own custom color palette.
                    Every preference saves automatically.
                  </p>

                  <h3>UI Themes</h3>
                  <p className="settings-group-label">Glassmorphism Themes (Red, Yellow &amp; Translucent Frost)</p>
                  <div className="settings-options">
                    {GLASS_THEMES.map((item) => (
                      <button
                        type="button"
                        key={item.id}
                        className={`setting-choice theme-choice ${theme === item.id ? 'selected' : ''}`}
                        onClick={() => {
                          setTheme(item.id)
                          if (item.id === 'custom') {
                            setCustomAccentEnabled(true)
                          }
                        }}
                        aria-pressed={theme === item.id}
                      >
                        <span className="theme-choice-left">
                          <span
                            className="theme-swatch-split"
                            style={{ background: item.swatch }}
                          />
                          <span>{item.name}</span>
                        </span>
                        <span className="theme-choice-meta">
                          <span className="glass-badge">Glass</span>
                          {theme === item.id && <span>✓</span>}
                        </span>
                      </button>
                    ))}
                  </div>

                  <p className="settings-group-label">Classic Solid Themes</p>
                  <div className="settings-options">
                    {CLASSIC_THEMES.map((item) => (
                      <button
                        type="button"
                        key={item.id}
                        className={`setting-choice theme-choice ${theme === item.id ? 'selected' : ''}`}
                        onClick={() => setTheme(item.id)}
                        aria-pressed={theme === item.id}
                      >
                        <span className="theme-choice-left">
                          <span
                            className="theme-swatch"
                            style={{ backgroundColor: item.swatch }}
                          />
                          <span>{item.name}</span>
                        </span>
                        {theme === item.id && <span>✓</span>}
                      </button>
                    ))}
                  </div>

                  <h3>Custom Color &amp; Glass Studio</h3>
                  <div className="personalization-grid">
                    <div className="personalization-panel">
                      <div className="personalization-panel-header">
                        <strong>Accent Color Override</strong>
                        <label className="checkbox">
                          <input
                            type="checkbox"
                            checked={customAccentEnabled || theme === 'custom'}
                            onChange={(e) => setCustomAccentEnabled(e.target.checked)}
                          />
                          Enable
                        </label>
                      </div>
                      <div className="color-picker-row">
                        <input
                          type="color"
                          aria-label="Pick custom accent color"
                          className="color-input-native"
                          value={customAccentColor}
                          onChange={(e) => {
                            setCustomAccentColor(e.target.value)
                            setCustomAccentEnabled(true)
                          }}
                        />
                        <span className="color-hex-pill">{customAccentColor.toUpperCase()}</span>
                      </div>
                      <div className="swatch-row">
                        {ACCENT_PRESETS.map((preset) => (
                          <button
                            key={preset.color}
                            type="button"
                            title={preset.label}
                            aria-label={`Use ${preset.label} accent`}
                            className={`quick-swatch ${
                              customAccentEnabled &&
                              customAccentColor.toLowerCase() === preset.color.toLowerCase()
                                ? 'active'
                                : ''
                            }`}
                            style={{ backgroundColor: preset.color }}
                            onClick={() => {
                              setCustomAccentColor(preset.color)
                              setCustomAccentEnabled(true)
                            }}
                          />
                        ))}
                      </div>
                    </div>

                    <div className="personalization-panel">
                      <div className="personalization-panel-header">
                        <strong>Secondary Ambient Glow</strong>
                        <button
                          type="button"
                          className="secondary-pill-button"
                          onClick={() => {
                            setTheme('custom')
                            setCustomAccentEnabled(true)
                          }}
                        >
                          Use Custom Glass
                        </button>
                      </div>
                      <div className="color-picker-row">
                        <input
                          type="color"
                          aria-label="Pick secondary ambient glow color"
                          className="color-input-native"
                          value={customGlowColor}
                          onChange={(e) => {
                            setCustomGlowColor(e.target.value)
                            setTheme('custom')
                            setCustomAccentEnabled(true)
                          }}
                        />
                        <span className="color-hex-pill">{customGlowColor.toUpperCase()}</span>
                      </div>
                      <p className="upload-hint">
                        Blends with your accent color in Custom Glass Studio (e.g. Red + Yellow).
                      </p>
                    </div>

                    <div className="personalization-panel">
                      <div className="personalization-panel-header">
                        <strong>Glass Blur Intensity</strong>
                        <span className="personalization-value">{glassBlur}px</span>
                      </div>
                      <input
                        type="range"
                        min={4}
                        max={28}
                        step={1}
                        value={glassBlur}
                        onChange={(e) => setGlassBlur(Number(e.target.value))}
                        className="range-slider"
                        aria-label="Glass blur intensity"
                      />
                      <p className="upload-hint">
                        Adjusts frost blur across all Glass themes and Custom Glass Studio.
                      </p>
                    </div>

                    <div className="personalization-panel">
                      <div className="personalization-panel-header">
                        <strong>Card Corner Style</strong>
                        <span className="personalization-value">{cardRadius}</span>
                      </div>
                      <div className="segmented-control">
                        {[
                          { id: 'sharp', label: 'Sharp' },
                          { id: 'balanced', label: 'Balanced' },
                          { id: 'soft', label: 'Soft' },
                        ].map((opt) => (
                          <button
                            key={opt.id}
                            type="button"
                            className={`segmented-btn ${cardRadius === opt.id ? 'active' : ''}`}
                            onClick={() => setCardRadius(opt.id)}
                          >
                            {opt.label}
                          </button>
                        ))}
                      </div>
                    </div>

                    <div className="personalization-panel">
                      <div className="personalization-panel-header">
                        <strong>Workspace Spacing</strong>
                        <span className="personalization-value">{uiDensity}</span>
                      </div>
                      <div className="segmented-control">
                        {[
                          { id: 'compact', label: 'Compact' },
                          { id: 'comfortable', label: 'Default' },
                          { id: 'spacious', label: 'Spacious' },
                        ].map((opt) => (
                          <button
                            key={opt.id}
                            type="button"
                            className={`segmented-btn ${uiDensity === opt.id ? 'active' : ''}`}
                            onClick={() => setUiDensity(opt.id)}
                          >
                            {opt.label}
                          </button>
                        ))}
                      </div>
                    </div>

                    <div className="personalization-panel">
                      <div className="personalization-panel-header">
                        <strong>Answer Reading Size</strong>
                        <span className="personalization-value">{textScale}</span>
                      </div>
                      <div className="segmented-control">
                        {[
                          { id: 'small', label: 'Small' },
                          { id: 'medium', label: 'Medium' },
                          { id: 'large', label: 'Large' },
                        ].map((opt) => (
                          <button
                            key={opt.id}
                            type="button"
                            className={`segmented-btn ${textScale === opt.id ? 'active' : ''}`}
                            onClick={() => setTextScale(opt.id)}
                          >
                            {opt.label}
                          </button>
                        ))}
                      </div>
                    </div>
                  </div>

                  <h3>Choose a Font ({FONT_OPTIONS.length})</h3>
                  <div className="settings-options">
                    {FONT_OPTIONS.map((item) => (
                      <button
                        type="button"
                        key={item.id}
                        className={`setting-choice font-${item.id} ${font === item.id ? 'selected' : ''}`}
                        onClick={() => setFont(item.id)}
                        aria-pressed={font === item.id}
                      >
                        <span>
                          <strong>{item.name}</strong>
                          <span className="font-sample">{item.sample}</span>
                        </span>
                        {font === item.id && <span>✓</span>}
                      </button>
                    ))}
                  </div>

                  <div className="settings-actions-row">
                    <button
                      type="button"
                      className="generate-button"
                      onClick={() => {
                        setTheme('midnight')
                        setFont('inter')
                        setCustomAccentEnabled(false)
                        setCustomAccentColor('#ff4d5a')
                        setCustomGlowColor('#ffd447')
                        setGlassBlur(18)
                        setCardRadius('balanced')
                        setUiDensity('comfortable')
                        setTextScale('medium')
                      }}
                    >
                      Reset to Default
                    </button>
                  </div>
                </section>
              </main>
            )}

            {activePage === 'games' && (
              <Suspense
                fallback={
                  <main className="container">
                    <section className="card">
                      <h2>Loading 3D Academy Runner...</h2>
                      <p className="description">Preparing the 3D scene and controls.</p>
                    </section>
                  </main>
                }
              >
                <ExamMateAdventure />
              </Suspense>
            )}
          </div>
        </div>
      ) : (
        <main className="container auth-container">
          <section className="card auth-card">
            {authMode === 'login' ? (
              <>
                <h2>Login to ExamMate AI</h2>
                <p className="description">
                  Login to access your question papers, generated answers, and Answer History.
                </p>

                {registerSuccess && <div className="success">{registerSuccess}</div>}

                <form onSubmit={handleLogin} className="auth-form">
                  <div className="field">
                    <label htmlFor="login-email">Email</label>
                    <input
                      id="login-email"
                      type="email"
                      value={loginEmail}
                      onChange={(e) => setLoginEmail(e.target.value)}
                      placeholder="Enter your email"
                      autoComplete="email"
                      required
                    />
                  </div>

                  <div className="field">
                    <label htmlFor="login-password">Password</label>
                    <div className="password-input-wrap">
                      <input
                        id="login-password"
                        type={showLoginPassword ? 'text' : 'password'}
                        value={loginPassword}
                        onChange={(e) => setLoginPassword(e.target.value)}
                        placeholder="Enter your password"
                        autoComplete="current-password"
                        required
                      />
                      <button
                        type="button"
                        className="password-toggle"
                        onClick={() => setShowLoginPassword((prev) => !prev)}
                      >
                        {showLoginPassword ? 'Hide' : 'Show'}
                      </button>
                    </div>
                  </div>

                  {loginError && <div className="error">{loginError}</div>}

                  <button
                    type="submit"
                    className="generate-button"
                    disabled={loginLoading || oauthLoading}
                  >
                    {loginLoading ? 'Logging in...' : 'Login'}
                  </button>
                </form>

                <div className="oauth-divider"><span>or</span></div>

                <button
                  type="button"
                  className="google-auth-button"
                  disabled={oauthLoading || authProvidersLoading}
                  onClick={() => handleGoogleAuth(setLoginError)}
                >
                  <svg viewBox="0 0 24 24" aria-hidden="true" className="google-icon">
                    <path fill="#EA4335" d="M12 10.2v3.9h5.5c-.2 1.3-1.5 3.8-5.5 3.8-3.3 0-6-2.7-6-6s2.7-6 6-6c1.9 0 3.1.8 3.9 1.5l2.7-2.6C16.9 3.2 14.7 2.2 12 2.2 6.6 2.2 2.2 6.6 2.2 12s4.4 9.8 9.8 9.8c5.7 0 9.4-4 9.4-9.6 0-.6-.1-1.1-.2-1.6H12Z" />
                  </svg>
                  <span>{getGoogleButtonLabel('login')}</span>
                </button>

                <p className="description auth-footer-text">
                  Don&apos;t have an account?{' '}
                  <button
                    type="button"
                    className="auth-switch"
                    onClick={() => {
                      setAuthMode('register')
                      setLoginError('')
                      setRegisterError('')
                      setRegisterSuccess('')
                    }}
                  >
                    Create Account
                  </button>
                </p>
              </>
            ) : (
              <>
                <h2>Create Account</h2>
                <p className="description">
                  Create your account to start using ExamMate AI.
                </p>

                <form onSubmit={handleRegister} className="auth-form">
                  <div className="field">
                    <label htmlFor="register-name">Full Name</label>
                    <input
                      id="register-name"
                      type="text"
                      value={registerName}
                      onChange={(e) => setRegisterName(e.target.value)}
                      placeholder="Enter your full name"
                      autoComplete="name"
                      required
                    />
                  </div>

                  <div className="field">
                    <label htmlFor="register-email">Email</label>
                    <input
                      id="register-email"
                      type="email"
                      value={registerEmail}
                      onChange={(e) => setRegisterEmail(e.target.value)}
                      placeholder="Enter your email"
                      autoComplete="email"
                      required
                    />
                  </div>

                  <div className="field">
                    <label htmlFor="register-password">Password</label>
                    <div className="password-input-wrap">
                      <input
                        id="register-password"
                        type={showRegisterPassword ? 'text' : 'password'}
                        value={registerPassword}
                        onChange={(e) => setRegisterPassword(e.target.value)}
                        placeholder="Create a password (min 6 characters)"
                        autoComplete="new-password"
                        minLength={6}
                        required
                      />
                      <button
                        type="button"
                        className="password-toggle"
                        onClick={() => setShowRegisterPassword((prev) => !prev)}
                      >
                        {showRegisterPassword ? 'Hide' : 'Show'}
                      </button>
                    </div>
                  </div>

                  {registerError && <div className="error">{registerError}</div>}

                  <button
                    type="submit"
                    className="generate-button"
                    disabled={registerLoading || oauthLoading}
                  >
                    {registerLoading ? 'Creating Account...' : 'Create Account'}
                  </button>
                </form>

                <div className="oauth-divider"><span>or</span></div>

                <button
                  type="button"
                  className="google-auth-button"
                  disabled={oauthLoading || authProvidersLoading}
                  onClick={() => handleGoogleAuth(setRegisterError)}
                >
                  <svg viewBox="0 0 24 24" aria-hidden="true" className="google-icon">
                    <path fill="#EA4335" d="M12 10.2v3.9h5.5c-.2 1.3-1.5 3.8-5.5 3.8-3.3 0-6-2.7-6-6s2.7-6 6-6c1.9 0 3.1.8 3.9 1.5l2.7-2.6C16.9 3.2 14.7 2.2 12 2.2 6.6 2.2 2.2 6.6 2.2 12s4.4 9.8 9.8 9.8c5.7 0 9.4-4 9.4-9.6 0-.6-.1-1.1-.2-1.6H12Z" />
                  </svg>
                  <span>{getGoogleButtonLabel('register')}</span>
                </button>

                <p className="description auth-footer-text">
                  Already have an account?{' '}
                  <button
                    type="button"
                    className="auth-switch"
                    onClick={() => {
                      setAuthMode('login')
                      setRegisterError('')
                    }}
                  >
                    Login
                  </button>
                </p>
              </>
            )}
          </section>
        </main>
      )}
    </div>
  )
}

export default App
