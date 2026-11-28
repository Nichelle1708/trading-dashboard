import { useState } from 'react'
import { sendJson } from './api'
import KiteSetupGuide from './KiteSetupGuide'

/** Replace the Kite app key and secret stored for this account. */
function KiteKeysForm({ currentApiKey, onSaved, onCancel }) {
  const [apiKey, setApiKey] = useState(currentApiKey || '')
  const [apiSecret, setApiSecret] = useState('')
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)

  const save = async (event) => {
    event.preventDefault()
    setSaving(true)
    setError('')
    try {
      const me = await sendJson('/api/account/kite-keys', 'PUT', { apiKey, apiSecret }, 'Could not save keys.')
      await onSaved(me)
    } catch (err) {
      setError(err.message)
      setSaving(false)
    }
  }

  return (
    <form className="kite-keys-form" onSubmit={save}>
      <h3>Kite app keys</h3>
      <KiteSetupGuide />
      <label>
        API key
        <input value={apiKey} onChange={(e) => setApiKey(e.target.value)} spellCheck="false" required />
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
      {error && <p className="form-error">{error}</p>}
      <div className="form-actions">
        <button type="submit" disabled={saving}>
          {saving ? 'Saving…' : 'Save & connect Zerodha'}
        </button>
        <button type="button" className="secondary" onClick={onCancel}>
          Cancel
        </button>
      </div>
    </form>
  )
}

export default KiteKeysForm
