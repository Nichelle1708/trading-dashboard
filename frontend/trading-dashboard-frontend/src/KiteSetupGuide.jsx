import { useEffect, useState } from 'react'
import { api } from './api'

/** How to create a Kite Connect app, with the Redirect URL to paste into it. */
function KiteSetupGuide({ open = false }) {
  const [callbackUrl, setCallbackUrl] = useState('')
  const [copied, setCopied] = useState(false)

  useEffect(() => {
    api('/api/config')
      .then((res) => res.json())
      .then((config) => setCallbackUrl(config.callbackUrl))
      .catch(() => {})
  }, [])

  const copy = async () => {
    await navigator.clipboard.writeText(callbackUrl)
    setCopied(true)
    setTimeout(() => setCopied(false), 2000)
  }

  return (
    <details className="setup-steps" open={open}>
      <summary>How do I get an API key and secret? (5 minutes)</summary>
      <ol>
        <li>
          Sign in at{' '}
          <a href="https://developers.kite.trade" target="_blank" rel="noreferrer">
            developers.kite.trade
          </a>{' '}
          with your Zerodha account.
        </li>
        <li>Create a new app. The free <strong>Personal</strong> type is enough.</li>
        <li>
          Set its <strong>Redirect URL</strong> to:
          <div className="callback-url">
            <code>{callbackUrl || '…'}</code>
            <button type="button" onClick={copy} disabled={!callbackUrl}>
              {copied ? 'Copied' : 'Copy'}
            </button>
          </div>
        </li>
        <li>Copy the app's <strong>API key</strong> and <strong>API secret</strong> into the fields below.</li>
      </ol>
    </details>
  )
}

export default KiteSetupGuide
