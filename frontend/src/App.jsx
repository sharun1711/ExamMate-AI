import { useState, useEffect } from 'react'
import Dashboard from './Dashboard'
import ReactMarkdown from 'react-markdown'
import remarkGfm from 'remark-gfm'
import Sidebar from './Sidebar'
import ExamMateAdventure from './ExamMateAdventure'

import './App.css'

const getStoredToken = () =>
  localStorage.getItem('token') ||
  localStorage.getItem('jwtToken') ||
  localStorage.getItem('authToken') ||
  localStorage.getItem('accessToken')

function App() {

  // -----------------------------
  // Authentication
  // -----------------------------

  const [isAuthenticated, setIsAuthenticated] = useState(
    () => Boolean(getStoredToken())
  )
  const [loginEmail, setLoginEmail] = useState('')
  const [loginPassword, setLoginPassword] = useState('')
  const [loginLoading, setLoginLoading] = useState(false)
  const [loginError, setLoginError] = useState('')
  
const [authMode, setAuthMode] = useState('login')

const [registerName, setRegisterName] = useState('')
const [registerEmail, setRegisterEmail] = useState('')
const [registerPassword, setRegisterPassword] = useState('')
const [registerLoading, setRegisterLoading] = useState(false)
const [registerError, setRegisterError] = useState('')
const [registerSuccess, setRegisterSuccess] = useState('')

  // -----------------------------
  // Manual question
  // -----------------------------

  const [question, setQuestion] = useState('')
  const [selectedQuestionId, setSelectedQuestionId] = useState(null)
  const [activePage, setActivePage] = useState('dashboard')
  
const [theme, setTheme] = useState(
  () => localStorage.getItem('exammate-theme') || 'midnight'
)

const [font, setFont] = useState(
  () => localStorage.getItem('exammate-font') || 'inter'
)

useEffect(() => {
  localStorage.setItem('exammate-theme', theme)
}, [theme])

useEffect(() => {
  localStorage.setItem('exammate-font', font)
}, [font])

  const [marks, setMarks] = useState(13)
  const [expectedLength, setExpectedLength] = useState('3 pages')
  const [language, setLanguage] = useState('Simple English')
  const [aiProvider, setAiProvider] = useState('gemini')
  const [answerHistory, setAnswerHistory] = useState([])
const [historyLoading, setHistoryLoading] = useState(false)
const [historyError, setHistoryError] = useState('')

  const [includeDiagram, setIncludeDiagram] = useState(true)
  const [includeTable, setIncludeTable] = useState(true)
  const [includeExamples, setIncludeExamples] = useState(true)

  // -----------------------------
  // PDF upload
  // -----------------------------

  const [selectedFile, setSelectedFile] = useState(null)
  const [questions, setQuestions] = useState([])
  const [uploadLoading, setUploadLoading] = useState(false)

  const [savedPapers, setSavedPapers] = useState([])
  const [selectedPaperId, setSelectedPaperId] = useState('')
  const [papersLoading, setPapersLoading] = useState(false)

  // -----------------------------
  // Answer
  // -----------------------------

  const [answer, setAnswer] = useState('')
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')

  // -----------------------------
  // Load saved question papers
  // -----------------------------

  useEffect(() => {
    if (!isAuthenticated) {
      return
    }

    loadSavedPapers()
    loadAnswerHistory()
  }, [isAuthenticated])

  const getAuthHeaders = () => {
    const token = getStoredToken()

    return token
      ? { Authorization: `Bearer ${token}` }
      : {}
  }

  const handleLogin = async (event) => {
    event.preventDefault()

    if (!loginEmail.trim() || !loginPassword) {
      setLoginError('Please enter your email and password.')
      return
    }

    setLoginLoading(true)
    setLoginError('')

    try {
      const response = await fetch(
        'http://localhost:8080/api/auth/login',
        {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            ...getAuthHeaders(),
          },
          body: JSON.stringify({
            email: loginEmail.trim(),
            password: loginPassword,
          }),
        }
      )

      const data = await response.json().catch(() => null)

      if (!response.ok) {
        throw new Error(
          typeof data === 'string'
            ? data
            : data?.message || 'Invalid email or password.'
        )
      }

      if (!data?.token) {
        throw new Error('Login succeeded, but no JWT token was returned.')
      }

      localStorage.setItem('token', data.token)

      if (data.userId !== undefined) {
        localStorage.setItem('userId', String(data.userId))
      }

      if (data.name) {
        localStorage.setItem('userName', data.name)
      }

      if (data.email) {
        localStorage.setItem('userEmail', data.email)
      }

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

  if (
    !registerName.trim() ||
    !registerEmail.trim() ||
    !registerPassword
  ) {
    setRegisterError('Please fill in all fields.')
    return
  }

  setRegisterLoading(true)
  setRegisterError('')
  setRegisterSuccess('')

  try {
    const response = await fetch(
      'http://localhost:8080/api/auth/register',
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({
          name: registerName.trim(),
          email: registerEmail.trim(),
          password: registerPassword,
        }),
      }
    )

    const message = await response.text()

    if (!response.ok) {
      throw new Error(
        message || 'Unable to create your account.'
      )
    }

    setLoginEmail(registerEmail.trim())
    setRegisterName('')
    setRegisterEmail('')
    setRegisterPassword('')
    setRegisterSuccess(
      'Account created successfully! Please log in.'
    )
    setAuthMode('login')
  } catch (err) {
    console.error('Registration error:', err)
    setRegisterError(
      err.message || 'Unable to create your account.'
    )
  } finally {
    setRegisterLoading(false)
  }
}

  const handleLogout = () => {
    localStorage.removeItem('token')
    localStorage.removeItem('jwtToken')
    localStorage.removeItem('authToken')
    localStorage.removeItem('accessToken')
    localStorage.removeItem('userId')
    localStorage.removeItem('userName')
    localStorage.removeItem('userEmail')

    setIsAuthenticated(false)
    setAnswerHistory([])
    setAnswer('')
    setQuestions([])
    setSelectedQuestionId(null)
    setSelectedPaperId('')
  }

  const loadAnswerHistory = async () => {
    setHistoryLoading(true)
    setHistoryError('')

    try {
      const response = await fetch(
        'http://localhost:8080/api/answers/history',
        {
          headers: getAuthHeaders(),
        }
      )

      if (!response.ok) {
        if (response.status === 401 || response.status === 403) {
          handleLogout()
          throw new Error('Your session is not valid. Please login again.')
        }

        const message = await response.text()
        throw new Error(
          message || `Server returned ${response.status}`
        )
      }

      const data = await response.json()
      setAnswerHistory(data)
    } catch (err) {
      console.error('Failed to load answer history:', err)
      setHistoryError(
        err.message || 'Unable to load answer history.'
      )
    } finally {
      setHistoryLoading(false)
    }
  }

  const viewAnswerHistory = async (answerId) => {
    try {
      const response = await fetch(
        `http://localhost:8080/api/answers/${answerId}`,
        {
          headers: getAuthHeaders(),
        }
      )

      if (!response.ok) {
        const message = await response.text()
        throw new Error(
          message || `Server returned ${response.status}`
        )
      }

      const data = await response.json()
      setQuestion(data.question)
      setMarks(data.marks)
      setAnswer(data.answer)
      setAiProvider(data.provider || 'gemini')
      setError('')
      setActivePage('generate')

      window.scrollTo({ top: document.body.scrollHeight, behavior: 'smooth' })
    } catch (err) {
      console.error('Failed to load saved answer:', err)
      setError(
        err.message || 'Unable to load the saved answer.'
      )
    }
  }

  const deleteAnswerHistory = async (answerId) => {
    const confirmed = window.confirm(
      'Are you sure you want to delete this saved answer?'
    )

    if (!confirmed) {
      return
    }

    try {
      const response = await fetch(
        `http://localhost:8080/api/answers/${answerId}`,
        {
          method: 'DELETE',
          headers: getAuthHeaders(),
        }
      )

      if (!response.ok) {
        const message = await response.text()
        throw new Error(
          message || `Server returned ${response.status}`
        )
      }

      setAnswerHistory((previousAnswers) =>
        previousAnswers.filter((item) => item.id !== answerId)
      )
    } catch (err) {
      console.error('Failed to delete saved answer:', err)
      setError(
        err.message || 'Unable to delete saved answer.'
      )
    }
  }

  const loadSavedPapers = async () => {
    setPapersLoading(true)

    try {
      const response = await fetch(
        'http://localhost:8080/api/question-paper',
        {
          headers: getAuthHeaders(),
        }
      )

      if (!response.ok) {
        throw new Error(
          `Server returned ${response.status}`
        )
      }

      const data = await response.json()

      setSavedPapers(data)

    } catch (err) {
      console.error(
        'Failed to load saved question papers:',
        err
      )

    } finally {
      setPapersLoading(false)
    }
  }

  // -----------------------------
  // Delete saved question paper
  // -----------------------------

  const deleteQuestionPaper = async (paperId) => {

    const confirmed = window.confirm(
      'Are you sure you want to delete this question paper?'
    )

    if (!confirmed) {
      return
    }

    try {

      setPapersLoading(true)
      setError('')

      const response = await fetch(
        `http://localhost:8080/api/question-paper/${paperId}`,
        {
          method: 'DELETE',
          headers: getAuthHeaders(),
        }
      )

      if (!response.ok) {
        throw new Error(
          `Server returned ${response.status}`
        )
      }

      setSavedPapers((previousPapers) =>
        previousPapers.filter(
          (paper) => paper.id !== Number(paperId)
        )
      )

      if (selectedPaperId === String(paperId)) {
        setSelectedPaperId('')
        setQuestions([])
        setSelectedQuestionId(null)
        setAnswer('')
      }

    } catch (err) {

      console.error(
        'Failed to delete question paper:',
        err
      )

      setError(
        err.message ||
        'Unable to delete question paper.'
      )

    } finally {

      setPapersLoading(false)
    }
  }

  // -----------------------------
  // Upload Question Paper
  // -----------------------------

  const uploadQuestionPaper = async () => {

    if (!selectedFile) {
      setError('Please select a PDF file first.')
      return
    }

    if (!selectedFile.name.toLowerCase().endsWith('.pdf')) {
      setError('Only PDF files are supported.')
      return
    }

    setUploadLoading(true)
    setError('')
    setQuestions([])
    setSelectedQuestionId(null)
    setAnswer('')

    try {

      const formData = new FormData()

      formData.append('file', selectedFile)

      const response = await fetch(
        'http://localhost:8080/api/question-paper/upload',
        {
          method: 'POST',
          headers: getAuthHeaders(),
          body: formData,
        }
      )

      if (!response.ok) {

        const message = await response.text()

        throw new Error(
          message || `Server returned ${response.status}`
        )
      }

      const data = await response.json()

      // Store the newly created question paper ID
      setSelectedPaperId(String(data.questionPaperId))

      // Reload questions from the database.
      // This gives every question its database ID.
      const questionsResponse = await fetch(
        `http://localhost:8080/api/question-paper/${data.questionPaperId}/questions`,
        {
          headers: getAuthHeaders(),
        }
      )

      if (!questionsResponse.ok) {
        throw new Error(
          `Failed to load saved questions: ${questionsResponse.status}`
        )
      }

      const savedQuestions = await questionsResponse.json()

      setQuestions(
        savedQuestions.map((item) => ({
          id: item.id,
          questionNumber: item.questionNumber,
          question: item.question,
          marks: item.marks,
          part: item.part
        }))
      )

      loadSavedPapers()

    } catch (err) {

      console.error(
        'Question paper upload error:',
        err
      )

      setError(
        err.message ||
        'Unable to upload question paper.'
      )

    } finally {

      setUploadLoading(false)
    }
  }

  // -----------------------------
  // Select parsed question
  // -----------------------------

  const selectQuestion = (item) => {

    setSelectedQuestionId(item.id || null)
    setQuestion(item.question)
    setMarks(item.marks)

    setAnswer('')
    setError('')
  }

  // -----------------------------
  // Generate Answer
  // -----------------------------

  const generateAnswer = async () => {

    if (!question.trim()) {

      setError(
        'Please enter or select a question.'
      )

      return
    }

    setLoading(true)
    setError('')
    setAnswer('')

    try {

      const response = await fetch(
        'http://localhost:8080/api/answers/generate',
        {
          method: 'POST',

          headers: {
            'Content-Type': 'application/json',
            ...getAuthHeaders(),
          },

          body: JSON.stringify({
            questionId: selectedQuestionId,
            question,
            marks,
            expectedLength,
            language,
            aiProvider,
            includeDiagram,
            includeTable,
            includeExamples,
          }),
        }
      )

      const data = await response.json()

      if (!response.ok) {

        throw new Error(
          data.answer ||
          `Server returned ${response.status}`
        )
      }

      setAnswer(data.answer)

    } catch (err) {

      console.error(
        'ExamMate API Error:',
        err
      )

      setError(
        err.message ||
        'Unable to connect to the Spring Boot backend.'
      )

    } finally {

      setLoading(false)
    }
  }

  // -----------------------------
  // UI
  // -----------------------------

  
return (
  <div
    className="app"
    data-theme={theme}
    data-font={font}
  >


      {isAuthenticated ? (
        <div className="app-layout">

          <Sidebar
            activePage={activePage}
            setActivePage={setActivePage}
            onLogout={handleLogout}
          />

          <div className="main-content">

      <header className="header">

        <div>

          <h1>ExamMate AI</h1>

          <p>
            AI-powered examination answer assistant
          </p>

        </div>


      </header>

      {activePage === 'dashboard' && (
        <Dashboard
          savedPapers={savedPapers}
          answerHistory={answerHistory}
          setActivePage={setActivePage}
        />
      )}

      {activePage === 'papers' && (
        <>
      <main className="container">

        {/* ================================= */}
        {/* QUESTION PAPER UPLOAD */}
        {/* ================================= */}

        <section className="card">

          <h2>Upload Question Paper</h2>

          <p className="description">
            Upload your college question paper PDF
            and ExamMate AI will extract the questions
            automatically.
          </p>

          <div className="upload-area">

            <input
              type="file"
              accept=".pdf,application/pdf"
              onChange={(e) => {

                const file = e.target.files[0]

                setSelectedFile(file || null)
                setQuestions([])
                setSelectedQuestionId(null)
                setAnswer('')
                setError('')
              }}
            />

            <button
              className="generate-button"
              onClick={uploadQuestionPaper}
              disabled={uploadLoading}
            >
              {uploadLoading
                ? 'Extracting Questions...'
                : 'Upload Question Paper'}
            </button>
            

          </div>

          {selectedFile && (

            <p className="file-name">

              Selected:

              <strong>
                {' '}
                {selectedFile.name}
              </strong>

            </p>

          )}

        </section>


        {/* ================================= */}
        {/* SAVED QUESTION PAPERS */}
        {/* ================================= */}

        {savedPapers.length > 0 && (

          <section className="card">

            <h2>Saved Question Papers</h2>

            <p className="description">
              Select a previously uploaded question paper.
            </p>

            {papersLoading ? (

              <p>Loading saved papers...</p>

            ) : (

              <>

                <select
                  value={selectedPaperId}
                  onChange={async (e) => {

                    const paperId = e.target.value

                    setSelectedPaperId(paperId)

                    if (!paperId) {
                      setQuestions([])
                      setSelectedQuestionId(null)
                      return
                    }

                    try {

                      setUploadLoading(true)
                      setError('')

                      const response = await fetch(
                        `http://localhost:8080/api/question-paper/${paperId}/questions`,
                        {
                          headers: getAuthHeaders(),
                        }
                      )

                      if (!response.ok) {

                        throw new Error(
                          `Server returned ${response.status}`
                        )
                      }

                      const data = await response.json()

                      setQuestions(
                        data.map((item) => ({
                          id: item.id,
                          questionNumber: item.questionNumber,
                          question: item.question,
                          marks: item.marks,
                          part: item.part
                        }))
                      )

                      setSelectedQuestionId(null)
                      setAnswer('')

                    } catch (err) {

                      console.error(
                        'Failed to load questions:',
                        err
                      )

                      setError(
                        err.message ||
                        'Unable to load questions.'
                      )

                    } finally {

                      setUploadLoading(false)
                    }
                  }}
                >

                  <option value="">
                    -- Select Question Paper --
                  </option>

                  {savedPapers.map((paper) => (

                    <option
                      key={paper.id}
                      value={paper.id}
                    >
                      {paper.fileName}
                    </option>

                  ))}

                </select>


                {selectedPaperId && (

                  <button
                    type="button"
                    onClick={() =>
                      deleteQuestionPaper(selectedPaperId)
                    }
                    style={{
                      marginTop: '10px',
                      backgroundColor: '#dc2626',
                      color: 'white',
                      border: 'none',
                      padding: '8px 14px',
                      borderRadius: '6px',
                      cursor: 'pointer'
                    }}
                  >
                    Delete Selected Paper
                  </button>

                )}

              </>

            )}

          </section>

        )}


        {/* ================================= */}
        {/* EXTRACTED QUESTIONS */}
        {/* ================================= */}

        {questions.length > 0 && (

          <section className="card">

            <h2>Extracted Questions</h2>

            <p className="description">
              Select a question to use it for
              answer generation.
            </p>


            {/* Part A */}

            {questions.some(
              (q) => q.part === 'A'
            ) && (

              <div className="question-section">

                <h3>Part A — 2 Marks</h3>

                {questions
                  .filter((q) => q.part === 'A')
                  .map((item, index) => (

                    <button
                      key={`${item.questionNumber}-${index}`}
                      className="question-item"
                      onClick={() =>
                        selectQuestion(item)
                      }
                    >

                      <span className="question-number">
                        {item.questionNumber}
                      </span>

                      <span className="question-text">
                        {item.question}
                      </span>

                    </button>

                  ))}

              </div>

            )}


            {/* Part B */}

            {questions.some(
              (q) => q.part === 'B'
            ) && (

              <div className="question-section">

                <h3>Part B — 13 Marks</h3>

                {questions
                  .filter((q) => q.part === 'B')
                  .map((item, index) => (

                    <button
                      key={`${item.questionNumber}-${index}`}
                      className="question-item"
                      onClick={() =>
                        selectQuestion(item)
                      }
                    >

                      <span className="question-number">
                        {item.questionNumber}
                      </span>

                      <span className="question-text">
                        {item.question}
                      </span>

                    </button>

                  ))}

              </div>

            )}


            {/* Part C */}

            {questions.some(
              (q) => q.part === 'C'
            ) && (

              <div className="question-section">

                <h3>Part C — 10 Marks</h3>

                {questions
                  .filter((q) => q.part === 'C')
                  .map((item, index) => (

                    <button
                      key={`${item.questionNumber}-${index}`}
                      className="question-item"
                      onClick={() =>
                        selectQuestion(item)
                      }
                    >

                      <span className="question-number">
                        {item.questionNumber}
                      </span>

                      <span className="question-text">
                        {item.question}
                      </span>

                    </button>

                  ))}

              </div>

            )}

          </section>

        )}


      </main>
        </>
      )}

      {activePage === 'generate' && (
        <main className="container">
        {/* ================================= */}
        {/* ANSWER GENERATION */}
        {/* ================================= */}

        <section className="card">

          <h2>Generate Your Answer</h2>

          <p className="description">
            Enter an examination question manually
            or select one from the uploaded question paper.
          </p>


          <label>
            Question
          </label>

          <textarea
            className="question-box"
            placeholder="Example: Explain normalization in DBMS."
            value={question}
            onChange={(e) =>
              setQuestion(e.target.value)
            }
          />


          <div className="grid">

            {/* Marks */}

            <div className="field">

              <label>
                Marks
              </label>

              <select
                value={marks}
                onChange={(e) =>
                  setMarks(
                    Number(e.target.value)
                  )
                }
              >

                <option value={2}>
                  2 Marks
                </option>

                <option value={5}>
                  5 Marks
                </option>

                <option value={8}>
                  8 Marks
                </option>

                <option value={10}>
                  10 Marks
                </option>

                <option value={13}>
                  13 Marks
                </option>

                <option value={15}>
                  15 Marks
                </option>

                <option value={16}>
                  16 Marks
                </option>

              </select>

            </div>


            {/* Expected Length */}

            <div className="field">

              <label>
                Expected Length
              </label>

              <select
                value={expectedLength}
                onChange={(e) =>
                  setExpectedLength(
                    e.target.value
                  )
                }
              >

                <option>
                  1 page
                </option>

                <option>
                  2 pages
                </option>

                <option>
                  3 pages
                </option>

                <option>
                  4 pages
                </option>

                <option>
                  5 pages
                </option>

              </select>

            </div>


            {/* Language */}

            <div className="field">

              <label>
                Language
              </label>

              <select
                value={language}
                onChange={(e) =>
                  setLanguage(
                    e.target.value
                  )
                }
              >

                <option>
                  Simple English
                </option>

                <option>
                  English
                </option>

                <option>
                  Technical English
                </option>

              </select>

            </div>


            {/* AI Provider */}

            <div className="field">

              <label>
                AI Provider
              </label>

              <select
                value={aiProvider}
                onChange={(e) =>
                  setAiProvider(
                    e.target.value
                  )
                }
              >

                <option value="gemini">
                  Gemini
                </option>

                <option value="groq">
                  Groq
                </option>

                <option disabled>
                  OpenAI — Coming Soon
                </option>

                <option disabled>
                  Claude — Coming Soon
                </option>

                <option disabled>
                  Open Source — Coming Soon
                </option>

              </select>

            </div>

          </div>


          {/* Options */}

          <div className="options">

            <label className="checkbox">

              <input
                type="checkbox"
                checked={includeDiagram}
                onChange={(e) =>
                  setIncludeDiagram(
                    e.target.checked
                  )
                }
              />

              Include Diagram

            </label>


            <label className="checkbox">

              <input
                type="checkbox"
                checked={includeTable}
                onChange={(e) =>
                  setIncludeTable(
                    e.target.checked
                  )
                }
              />

              Include Table

            </label>


            <label className="checkbox">

              <input
                type="checkbox"
                checked={includeExamples}
                onChange={(e) =>
                  setIncludeExamples(
                    e.target.checked
                  )
                }
              />

              Include Examples

            </label>

          </div>


          {/* Error */}

          {error && (

            <div className="error">
              {error}
            </div>

          )}


          {/* Generate */}

          <button
            className="generate-button"
            onClick={generateAnswer}
            disabled={loading}
          >

            {loading
              ? 'Generating Answer...'
              : 'Generate Answer'}

          </button>

        </section>
        </main>
      )}

      {activePage === 'history' && (
        <main className="container">
        {/* ================================= */}
        {/* ANSWER HISTORY */}
        {/* ================================= */}

        <section className="card">

          <div className="answer-header">
            <div>
              <h2>Answer History</h2>
              <p className="description">
                View or delete answers generated earlier.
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

          {historyError && (
            <div className="error">
              {historyError}
            </div>
          )}

          {!historyLoading && !historyError && answerHistory.length === 0 && (
            <p className="description">
              No saved answers yet. Generate an answer to see it here.
            </p>
          )}

          <div className="history-list">
            {answerHistory.map((item) => (
              <div className="history-item" key={item.id}>
                <div className="answer-header">
                  <strong>
                    Q{item.questionNumber || '?'}
                  </strong>
                  <span className="provider">
                    {item.provider}
                  </span>
                </div>

                <p className="history-question">
                  {item.question}
                </p>

                <p className="history-marks">
                  {item.marks} Marks
                </p>

                <div className="history-actions">
                  <button
                    type="button"
                    onClick={() => viewAnswerHistory(item.id)}
                  >
                    View Answer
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

      {activePage === 'generate' && answer && (
        <main className="container">
        {/* ================================= */}
        {/* GENERATED ANSWER */}
        {/* ================================= */}

          <section className="card answer-card">

            <div className="answer-header">

              <h2>
                Generated Answer
              </h2>

              <span className="provider">
                {aiProvider}
              </span>

            </div>


            <div className="answer">

              <ReactMarkdown
                remarkPlugins={[remarkGfm]}
              >
                {answer}
              </ReactMarkdown>

            </div>

          </section>
        </main>
      )}

      {activePage === 'profile' && (
        <main className="container">
          <section className="card">
            <h2>Profile</h2>
            <p className="description">Your ExamMate AI account details.</p>
            <div className="field">
              <label>Name</label>
              <p>{localStorage.getItem('userName') || 'Student'}</p>
            </div>
            <div className="field">
              <label>Email</label>
              <p>{localStorage.getItem('userEmail') || 'Not available'}</p>
            </div>
          </section>
        </main>
      )}
      
     
{activePage === 'settings' && (
  <main className="container">
    <section className="card settings-card">
      <h2>Appearance Settings</h2>
      <p className="description">
        Customize the look and typography of ExamMate AI.
        Your preferences are saved automatically.
      </p>

      <h3>Choose a Theme</h3>

      <div className="settings-options">
        {[
          { id: 'midnight', name: 'Midnight Green', color: '#9cf56d' },
          { id: 'ocean', name: 'Ocean Blue', color: '#60caff' },
          { id: 'royal', name: 'Royal Purple', color: '#c4a1ff' },
          { id: 'light', name: 'Clean Light', color: '#2878e5' },
        ].map((item) => (
          <button
            type="button"
            key={item.id}
            className={`setting-choice ${theme === item.id ? 'selected' : ''}`}
            onClick={() => setTheme(item.id)}
            aria-pressed={theme === item.id}
          >
            <span
              className="theme-swatch"
              style={{ backgroundColor: item.color }}
            />
            <span>{item.name}</span>
            {theme === item.id && <span>✓</span>}
          </button>
        ))}
      </div>

      <h3>Choose a Font</h3>

      <div className="settings-options">
        {[
          { id: 'inter', name: 'Inter', sample: 'Clean and modern' },
          { id: 'poppins', name: 'Poppins', sample: 'Friendly and rounded' },
          { id: 'roboto', name: 'Roboto', sample: 'Simple and readable' },
          { id: 'merriweather', name: 'Merriweather', sample: 'Classic and formal' },
        ].map((item) => (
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

      <button
        type="button"
        className="generate-button"
        onClick={() => {
          setTheme('midnight')
          setFont('inter')
        }}
      >
        Reset to Default
      </button>
    </section>
  </main>
)}

      {activePage === 'games' && (
        <ExamMateAdventure />
      )}


          </div>
        </div>
      ) : (
        <main className="container">


         
<section className="card">
  {authMode === 'login' ? (
    <>
      <h2>Login to ExamMate AI</h2>

      <p className="description">
        Login to access your question papers, generated
        answers, and Answer History.
      </p>

      {registerSuccess && (
        <div className="success">
          {registerSuccess}
        </div>
      )}

      <form onSubmit={handleLogin}>
        <div className="field">
          <label>Email</label>
          <input
            type="email"
            value={loginEmail}
            onChange={(e) => setLoginEmail(e.target.value)}
            placeholder="Enter your email"
            autoComplete="email"
            required
          />
        </div>

        <div className="field">
          <label>Password</label>
          <input
            type="password"
            value={loginPassword}
            onChange={(e) => setLoginPassword(e.target.value)}
            placeholder="Enter your password"
            autoComplete="current-password"
            required
          />
        </div>

        {loginError && (
          <div className="error">{loginError}</div>
        )}

        <button
          type="submit"
          className="generate-button"
          disabled={loginLoading}
        >
          {loginLoading ? 'Logging in...' : 'Login'}
        </button>
      </form>

      <p className="description">
        Don't have an account?{' '}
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

      <form onSubmit={handleRegister}>
        <div className="field">
          <label>Full Name</label>
          <input
            type="text"
            value={registerName}
            onChange={(e) => setRegisterName(e.target.value)}
            placeholder="Enter your full name"
            autoComplete="name"
            required
          />
        </div>

        <div className="field">
          <label>Email</label>
          <input
            type="email"
            value={registerEmail}
            onChange={(e) => setRegisterEmail(e.target.value)}
            placeholder="Enter your email"
            autoComplete="email"
            required
          />
        </div>

        <div className="field">
          <label>Password</label>
          <input
            type="password"
            value={registerPassword}
            onChange={(e) => setRegisterPassword(e.target.value)}
            placeholder="Create a password"
            autoComplete="new-password"
            required
          />
        </div>

        {registerError && (
          <div className="error">{registerError}</div>
        )}

        <button
          type="submit"
          className="generate-button"
          disabled={registerLoading}
        >
          {registerLoading
            ? 'Creating Account...'
            : 'Create Account'}
        </button>
      </form>

      <p className="description">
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
