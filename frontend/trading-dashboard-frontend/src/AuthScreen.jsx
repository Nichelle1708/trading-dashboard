import { useState } from 'react'
import { sendJson } from './api'
import KiteSetupGuide from './KiteSetupGuide'

/**
 * Sign in with your Zerodha user ID and TradeView password, or register a new account together
 * with the API key and secret of your own Kite Connect app (stored encrypted on the server).
 * The Zerodha user ID is confirmed when you first log in on Zerodha's page.
 */
function AuthScreen({ onSignedIn, initialError }) {
  const [mode, setMode] = useState('signin')
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [apiKey, setApiKey] = useState('')
  const [apiSecret, setApiSecret] = useState('')
  const [error, setError] = useState(initialError)
  const [submitting, setSubmitting] = useState(false)

  const switchMode = (next) => {
    setMode(next)
    setError('')
  }

  const submit = async (event) => {
    event.preventDefault()
    setError('')

    if (mode === 'register' && password !== confirmPassword) {
      setError('Passwords do not match.')
      return
    }

    setSubmitting(true)
    try {
      const me =
        mode === 'signin'
          ? await sendJson('/api/auth/login', 'POST', { username, password }, 'Sign in failed.')
          : await sendJson(
              '/api/auth/register',
              'POST',
              { username, password, apiKey, apiSecret },
              'Registration failed.'
            )
      await onSignedIn(me)
    } catch (err) {
      setError(err.message)
      setSubmitting(false)
    }
  }

  const registering = mode === 'register'

  return (
    <div className="login-screen">
      <div className="login-card">
        <h1>TradeView</h1>
        <p>See your Zerodha holdings in one place.</p>

        <div className="auth-tabs" role="tablist">
          <button
            type="button"
            role="tab"
            aria-selected={!registering}
            className={!registering ? 'active' : ''}
            onClick={() => switchMode('signin')}
          >
            Sign in
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={registering}
            className={registering ? 'active' : ''}
            onClick={() => switchMode('register')}
          >
            Register
          </button>
        </div>

        <form onSubmit={submit}>
          <label>
            Zerodha user ID
            <input
              value={username}
              onChange={(e) => setUsername(e.target.value.toUpperCase())}
              autoComplete="username"
              autoCapitalize="characters"
              spellCheck="false"
              placeholder="e.g. AB1234"
              pattern="[A-Za-z]{2,4}[0-9]{3,6}"
              title="Your Zerodha user ID, e.g. AB1234"
              required
            />
          </label>

          <label>
            Password
            <input
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              autoComplete={registering ? 'new-password' : 'current-password'}
              minLength={registering ? 8 : undefined}
              required
            />
          </label>

          {registering && (
            <>
              <label>
                Confirm password
                <input
                  type="password"
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  autoComplete="new-password"
                  required
                />
              </label>

              <div className="form-divider">Your Kite Connect app</div>
              <KiteSetupGuide />

              <label>
                API key
                <input
                  value={apiKey}
                  onChange={(e) => setApiKey(e.target.value)}
                  autoComplete="off"
                  spellCheck="false"
                  required
                />
              </label>

              <label>
                API secret
                <input
                  type="password"
                  value={apiSecret}
                  onChange={(e) => setApiSecret(e.target.value)}
                  autoComplete="off"
                  required
                />
              </label>
            </>
          )}

          {error && <p className="login-error">{error}</p>}

          <button type="submit" disabled={submitting}>
            {submitting
              ? 'Please wait…'
              : registering
                ? 'Create account & connect Zerodha'
                : 'Sign in'}
          </button>
        </form>

        <p className="login-note">
          {registering
            ? "Choose a new password for TradeView. Don't reuse your Zerodha password. Your API secret is stored encrypted. You'll then log in on Zerodha's page to confirm your user ID."
            : "After signing in you may be sent to Zerodha to log in. Zerodha requires this once a day."}
        </p>
      </div>
    </div>
  )
}

export default AuthScreen
