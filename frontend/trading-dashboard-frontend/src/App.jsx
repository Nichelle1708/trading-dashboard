import { useCallback, useEffect, useState } from 'react'
import './App.css'
import { api, startZerodhaLogin } from './api'
import AuthScreen from './AuthScreen'
import KiteKeysForm from './KiteKeysForm'

const formatCurrency = (value) =>
  value.toLocaleString('en-IN', {
    style: 'currency',
    currency: 'INR',
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  })

// Zerodha sends the browser back with ?login=... ; these are the outcomes worth telling the user about
const loginMessages = {
  cancelled: 'Zerodha login was cancelled.',
  failed: 'Zerodha login failed. Please try again.',
  expired: 'That login took too long. Please try again.',
  'id-mismatch':
    'You logged in to Zerodha with a different user ID. Connect again and log in to Zerodha with the ID you signed in with.',
  'id-mismatch-removed':
    "You logged in to Zerodha with a different user ID than the one you registered, so that registration was removed. Register again using your own Zerodha user ID.",
  'bad-secret':
    "Zerodha rejected your app keys. Check the API secret belongs to the same app as the API key, and that the app's Redirect URL matches."
}

function App() {
  const [user, setUser] = useState(null)
  const [checkingSession, setCheckingSession] = useState(true)
  const [holdings, setHoldings] = useState([])
  const [loading, setLoading] = useState(false)
  const [needsConnect, setNeedsConnect] = useState(false)
  const [editingKeys, setEditingKeys] = useState(false)
  const [error, setError] = useState('')
  // Read once: the result of the Zerodha redirect we just came back from, if any
  const [loginResult] = useState(() => new URLSearchParams(window.location.search).get('login'))
  const [connectError, setConnectError] = useState(() => loginMessages[loginResult] || '')

  const portfolioValue = holdings.reduce(
    (total, stock) => total + stock.last_price * stock.quantity,
    0
  )
  const investedAmount = holdings.reduce(
    (total, stock) => total + stock.average_price * stock.quantity,
    0
  )
  const totalPnL = holdings.reduce((total, stock) => total + stock.pnl, 0)

  const connectZerodha = async () => {
    setConnectError('')
    try {
      await startZerodhaLogin()
    } catch (err) {
      setConnectError(err.message)
    }
  }

  const fetchHoldings = useCallback(async () => {
    setLoading(true)
    setError('')

    try {
      const response = await api('/api/kite/holdings')

      if (response.status === 401) {
        setUser(null)
        setHoldings([])
        return
      }
      if (response.status === 428) {
        setHoldings([])
        setNeedsConnect(true)
        return
      }
      if (!response.ok) {
        throw new Error('Unable to fetch holdings from Zerodha.')
      }

      const data = await response.json()
      setNeedsConnect(false)
      setHoldings(data.data)
    } catch (err) {
      setError(err.message)
    } finally {
      setLoading(false)
    }
  }, [])

  // After signing in or registering: show holdings if Zerodha is already connected today,
  // otherwise go straight to Zerodha's login using the account's stored API key.
  const handleSignedIn = async (me) => {
    setUser(me)
    if (me.kiteConnected) {
      fetchHoldings()
    } else {
      await startZerodhaLogin()
    }
  }

  const handleKeysSaved = async (me) => {
    setUser(me)
    setEditingKeys(false)
    await connectZerodha()
  }

  const signOut = async () => {
    await api('/api/auth/logout', { method: 'POST' })
    setUser(null)
    setHoldings([])
    setError('')
    setConnectError('')
    setNeedsConnect(false)
    setEditingKeys(false)
  }

  // On load: check who is signed in on this browser
  useEffect(() => {
    if (window.location.search) {
      window.history.replaceState({}, '', window.location.pathname)
    }

    api('/api/me')
      .then((res) => (res.ok ? res.json() : null))
      .then((me) => {
        setUser(me)
        if (!me) return
        if (me.kiteConnected) {
          fetchHoldings()
        } else {
          setNeedsConnect(true)
          // Wrong keys are the usual cause of a rejected login: open the form to fix them
          if (loginResult === 'bad-secret') setEditingKeys(true)
        }
      })
      .catch(() => setUser(null))
      .finally(() => setCheckingSession(false))
  }, [fetchHoldings, loginResult])

  if (checkingSession) {
    return <div className="login-screen"><p>Loading...</p></div>
  }

  if (!user) {
    return <AuthScreen onSignedIn={handleSignedIn} initialError={connectError} />
  }

  return (
    <div className="dashboard">
      <aside className="sidebar">
        <h2>TradeView</h2>

        <nav>
          <p className="active">Dashboard</p>
          <p>My Holdings</p>
          <p>Market Overview</p>
          <p>Settings</p>
        </nav>
      </aside>

      <main className="main-content">
        <header>
          <div>
            <h1>Dashboard</h1>
            <p>Welcome, {user.kiteUserName || user.username}</p>
          </div>

          <div className="header-actions">
            <button onClick={fetchHoldings} disabled={loading || needsConnect}>
              Refresh Holdings
            </button>
            <button className="secondary" onClick={() => setEditingKeys((v) => !v)}>
              Kite keys
            </button>
            <button className="secondary" onClick={signOut}>
              Sign out
            </button>
          </div>
        </header>

        {editingKeys && (
          <section className="panel">
            <KiteKeysForm
              currentApiKey={user.apiKey}
              onSaved={handleKeysSaved}
              onCancel={() => setEditingKeys(false)}
            />
          </section>
        )}

        <section className="summary-cards">
          <div className="card">
            <p>Portfolio Value</p>
            <h2>{formatCurrency(portfolioValue)}</h2>
          </div>

          <div className="card">
            <p>Invested Amount</p>
            <h2>{formatCurrency(investedAmount)}</h2>
          </div>

          <div className="card">
            <p>Total Profit / Loss</p>
            <h2 className={totalPnL >= 0 ? 'profit' : 'loss'}>
              {totalPnL >= 0 ? '+' : '-'}
              {formatCurrency(Math.abs(totalPnL))}
            </h2>
          </div>
        </section>

        <section className="holdings-section">
          <h2>My Holdings</h2>

          {needsConnect && (
            <div className="reconnect-banner">
              <div>
                <p>Connect to Zerodha to see your holdings. Zerodha asks you to log in once a day.</p>
                {connectError && <p className="banner-error">{connectError}</p>}
              </div>
              <button onClick={connectZerodha}>Connect Zerodha</button>
            </div>
          )}

          {loading && <p>Loading holdings...</p>}

          {error && <p>{error}</p>}

          {!loading && !error && !needsConnect && holdings.length === 0 && (
            <p>You have no holdings in this Zerodha account.</p>
          )}

          {holdings.length > 0 && (
            <table>
              <thead>
                <tr>
                  <th>Instrument</th>
                  <th>Quantity</th>
                  <th>Average Price</th>
                  <th>Last Price</th>
                  <th>Profit/Loss</th>
                </tr>
              </thead>

              <tbody>
                {holdings.map((stock) => (
                  <tr key={`${stock.exchange}:${stock.tradingsymbol}`}>
                    <td>{stock.tradingsymbol}</td>
                    <td>{stock.quantity}</td>
                    <td>₹{Number(stock.average_price).toFixed(2)}</td>
                    <td>₹{Number(stock.last_price).toFixed(2)}</td>
                    <td className={stock.pnl >= 0 ? 'profit' : 'loss'}>
                      {stock.pnl >= 0 ? '+' : '-'}₹{Math.abs(stock.pnl).toFixed(2)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </section>
      </main>
    </div>
  )
}

export default App
