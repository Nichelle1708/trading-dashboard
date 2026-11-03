import { useState } from 'react'
import './App.css'

function App() {
  const [holdings, setHoldings] = useState([])
const [loading, setLoading] = useState(false)
const [error, setError] = useState('')
const portfolioValue = holdings.reduce(
  (total, stock) => total + stock.last_price * stock.quantity,
  0
)

const investedAmount = holdings.reduce(
  (total, stock) => total + stock.average_price * stock.quantity,
  0
)

const totalPnL = holdings.reduce(
  (total, stock) => total + stock.pnl,
  0
)

const formatCurrency = (value) =>
  value.toLocaleString('en-IN', {
    style: 'currency',
    currency: 'INR',
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  })
const fetchHoldings = async () => {
  setLoading(true)
  setError('')

  try {
    const response = await fetch('http://localhost:8080/api/kite/holdings')

    if (!response.ok) {
      throw new Error('Unable to fetch holdings. Please connect to Zerodha.')
    }

    const data = await response.json()
    setHoldings(data.data)
  } catch (err) {
    setError(err.message)
  } finally {
    setLoading(false)
  }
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
            <p>Welcome to your trading dashboard</p>
          </div>

          <button onClick={() => window.open("http://localhost:8080/api/kite/login", "_blank")}>
           Connect Zerodha
          </button>
          <button onClick={fetchHoldings}>
          Refresh Holdings
      </button>
        </header>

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

  {loading && <p>Loading holdings...</p>}

  {error && <p>{error}</p>}

  {!loading && !error && holdings.length === 0 && (
    <p>No holdings loaded yet. Click Refresh Holdings.</p>
  )}

  {holdings.length > 0 && (
    <table>
      <thead>
        <tr>
          <th>Instrument  </th>
          <th>Quantity  </th>
          <th>Average Price   </th>
          <th>Last Price  </th>
          <th>Profit/Loss   </th>
        </tr>
      </thead>

      <tbody>
        {holdings.map((stock, index) => (
          <tr key={index}>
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
