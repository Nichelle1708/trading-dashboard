export const API_URL = import.meta.env.VITE_API_URL || 'http://localhost:8080'

// credentials: 'include' sends the session cookie so the backend knows who you are
export const api = (path, options = {}) =>
  fetch(`${API_URL}${path}`, { credentials: 'include', ...options })

/** Reads the backend's error message from a failed response, if it has one. */
export const errorMessage = async (response, fallback) => {
  try {
    const body = await response.json()
    return body.message || fallback
  } catch {
    return fallback
  }
}

/** Sends JSON and returns the parsed reply, or throws an Error with the backend's message. */
export const sendJson = async (path, method, body, fallbackError) => {
  const response = await api(path, {
    method,
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body ?? {})
  })
  if (!response.ok) {
    throw new Error(await errorMessage(response, fallbackError))
  }
  return response.json()
}

/** Sends the browser to Zerodha's login page using the signed-in account's stored API key. */
export const startZerodhaLogin = async () => {
  const { loginUrl } = await sendJson('/api/kite/connect', 'POST', {}, 'Could not start Zerodha login.')
  window.location.href = loginUrl
}
