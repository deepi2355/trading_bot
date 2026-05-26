import React from 'react'

interface State {
  hasError: boolean
  error: Error | null
}

export class ErrorBoundary extends React.Component<{ children: React.ReactNode }, State> {
  state: State = { hasError: false, error: null }

  static getDerivedStateFromError(error: Error): State {
    return { hasError: true, error }
  }

  componentDidCatch(error: Error, info: React.ErrorInfo) {
    console.error('[Trading Bot] Render error:', error, info)
  }

  render() {
    if (this.state.hasError) {
      return (
        <div style={{
          padding: '2rem',
          background: '#0a0e1a',
          minHeight: '100vh',
          fontFamily: "'JetBrains Mono', monospace",
          color: '#e2e8f0',
        }}>
          <div style={{
            maxWidth: '640px',
            margin: '4rem auto',
            border: '1px solid #ff4757',
            borderRadius: '12px',
            padding: '2rem',
            background: '#0f1629',
          }}>
            <div style={{ color: '#ff4757', fontSize: '1.1rem', fontWeight: 700, marginBottom: '1rem' }}>
              ⚠ Dashboard Error
            </div>
            <pre style={{
              color: '#ffd32a',
              fontSize: '0.75rem',
              whiteSpace: 'pre-wrap',
              wordBreak: 'break-all',
              marginBottom: '1.5rem',
              background: '#151d35',
              padding: '1rem',
              borderRadius: '6px',
            }}>
              {this.state.error?.message ?? 'Unknown error'}
            </pre>
            <button
              onClick={() => this.setState({ hasError: false, error: null })}
              style={{
                padding: '0.5rem 1.5rem',
                background: '#151d35',
                color: '#4fc3f7',
                border: '1px solid #4fc3f7',
                borderRadius: '6px',
                cursor: 'pointer',
                fontFamily: 'inherit',
                fontSize: '0.75rem',
                fontWeight: 600,
              }}
            >
              RETRY
            </button>
          </div>
        </div>
      )
    }
    return this.props.children
  }
}
