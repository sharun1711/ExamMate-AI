import './Dashboard.css'

function Dashboard({
  savedPapers = [],
  answerHistory = [],
  userProfile = null,
  setActivePage,
  onSelectPaper,
  onSelectAnswer,
}) {
  const userName = userProfile?.name || localStorage.getItem('userName') || 'Student'
  const firstName = userName.trim().split(/\s+/)[0] || 'Student'
  const recentPapers = [...savedPapers].slice(-3).reverse()
  const recentAnswers = [...answerHistory].slice(0, 4)

  return (
    <main className="container dashboard-page">
      <section className="dashboard-hero">
        <div className="dashboard-hero-copy">
          <span className="dashboard-eyebrow">YOUR PERSONAL STUDY SPACE</span>
          <h1>Welcome back, {firstName} <span aria-hidden="true">👋</span></h1>
          <p>Turn your question papers into clear, exam-ready answers. What would you like to work on today?</p>
          <div className="dashboard-hero-actions">
            <button type="button" className="dashboard-primary-action" onClick={() => setActivePage('papers')}>
              <span aria-hidden="true">＋</span> Upload question paper
            </button>
            <button type="button" className="dashboard-secondary-action" onClick={() => setActivePage('generate')}>
              Generate an answer <span aria-hidden="true">→</span>
            </button>
          </div>
        </div>
        <div className="dashboard-hero-art" aria-hidden="true">
          <div className="dashboard-art-orbit dashboard-art-orbit-one" />
          <div className="dashboard-art-orbit dashboard-art-orbit-two" />
          <div className="dashboard-art-paper">
            <div className="dashboard-art-paper-top"><span /><span /><span /></div>
            <div className="dashboard-art-line dashboard-art-line-long" />
            <div className="dashboard-art-line" />
            <div className="dashboard-art-line dashboard-art-line-short" />
            <div className="dashboard-art-check">✓</div>
            <div className="dashboard-art-line dashboard-art-line-long" />
            <div className="dashboard-art-line" />
          </div>
          <div className="dashboard-art-spark dashboard-art-spark-one">✦</div>
          <div className="dashboard-art-spark dashboard-art-spark-two">✧</div>
        </div>
      </section>

      <section className="dashboard-stat-grid" aria-label="Study statistics">
        <article className="dashboard-stat-card">
          <div className="dashboard-stat-icon dashboard-stat-icon-blue" aria-hidden="true">▤</div>
          <div className="dashboard-stat-copy"><span>Question papers</span><strong>{savedPapers.length}</strong><small>Saved in your workspace</small></div>
          <span className="dashboard-stat-arrow" aria-hidden="true">↗</span>
        </article>
        <article className="dashboard-stat-card">
          <div className="dashboard-stat-icon dashboard-stat-icon-violet" aria-hidden="true">✎</div>
          <div className="dashboard-stat-copy"><span>Generated answers</span><strong>{answerHistory.length}</strong><small>Ready to review</small></div>
          <span className="dashboard-stat-arrow" aria-hidden="true">↗</span>
        </article>
        <article className="dashboard-stat-card">
          <div className="dashboard-stat-icon dashboard-stat-icon-green" aria-hidden="true">◎</div>
          <div className="dashboard-stat-copy"><span>Study workspace</span><strong>Active</strong><small>Your work stays organized</small></div>
          <span className="dashboard-stat-status" aria-label="Active" />
        </article>
      </section>

      <section className="dashboard-content-grid">
        <article className="dashboard-panel dashboard-recent-panel">
          <div className="dashboard-panel-heading">
            <div><h2>Recent question papers</h2><p>Pick up where you left off.</p></div>
            <button type="button" className="dashboard-text-link" onClick={() => setActivePage('papers')}>View all <span aria-hidden="true">→</span></button>
          </div>
          {recentPapers.length === 0 ? (
            <div className="dashboard-empty-state">
              <div className="dashboard-empty-icon" aria-hidden="true">▤</div>
              <strong>No question papers yet</strong>
              <p>Upload a PDF to keep your study material in one place.</p>
              <button type="button" className="dashboard-inline-action" onClick={() => setActivePage('papers')}>Upload a paper</button>
            </div>
          ) : (
            <div className="dashboard-recent-list">
              {recentPapers.map((paper) => (
                <button
                  type="button"
                  className="dashboard-recent-item"
                  key={paper.id}
                  onClick={() => (onSelectPaper ? onSelectPaper(paper.id) : setActivePage('papers'))}
                >
                  <span className="dashboard-file-icon" aria-hidden="true">PDF</span>
                  <span className="dashboard-recent-item-copy">
                    <strong>{paper.fileName || 'Untitled question paper'}</strong>
                    <small>
                      {typeof paper.questionCount === 'number'
                        ? `${paper.questionCount} questions · Saved`
                        : 'Question paper · Saved'}
                    </small>
                  </span>
                  <span className="dashboard-item-chevron" aria-hidden="true">›</span>
                </button>
              ))}
            </div>
          )}
        </article>

        <article className="dashboard-panel dashboard-activity-panel">
          <div className="dashboard-panel-heading">
            <div><h2>Recent answers</h2><p>Your latest AI-generated answers.</p></div>
            <button type="button" className="dashboard-text-link" onClick={() => setActivePage('history')}>View history <span aria-hidden="true">→</span></button>
          </div>
          {recentAnswers.length === 0 ? (
            <div className="dashboard-empty-state dashboard-empty-compact">
              <div className="dashboard-empty-icon dashboard-empty-icon-violet" aria-hidden="true">✎</div>
              <strong>No generated answers yet</strong>
              <p>Generate your first answer and it will appear here.</p>
              <button type="button" className="dashboard-inline-action" onClick={() => setActivePage('generate')}>Generate answer</button>
            </div>
          ) : (
            <div className="dashboard-recent-list">
              {recentAnswers.map((item) => (
                <button
                  type="button"
                  className="dashboard-recent-item dashboard-answer-item"
                  key={item.id}
                  onClick={() => (onSelectAnswer ? onSelectAnswer(item.id) : setActivePage('history'))}
                >
                  <span className="dashboard-answer-icon" aria-hidden="true">✦</span>
                  <span className="dashboard-recent-item-copy">
                    <strong>{item.question || 'Generated answer'}</strong>
                    <small>{item.marks ?? '—'} marks · {(item.provider || 'AI').toString()}</small>
                  </span>
                  <span className="dashboard-item-chevron" aria-hidden="true">›</span>
                </button>
              ))}
            </div>
          )}
        </article>
      </section>

      <section className="dashboard-tip-banner">
        <div className="dashboard-tip-icon" aria-hidden="true">✦</div>
        <div><strong>Study smarter with ExamMate AI</strong><p>Choose your marks, answer length, language, and whether to include diagrams, tables, or examples.</p></div>
        <button type="button" onClick={() => setActivePage('generate')}>Start studying <span aria-hidden="true">→</span></button>
      </section>
    </main>
  )
}

export default Dashboard
