import i18n from '../i18n'

interface FieldProblem {
  field: string
  message: string
}

export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
    readonly fields: FieldProblem[] = [],
    /** Names the problem, for example "slot-taken". */
    readonly code?: string,
  ) {
    super(message)
  }

  forField(field: string): string | undefined {
    return this.fields.find((problem) => problem.field === field)?.message
  }
}

let onSignedOut = () => {}

/** Called whenever the server says that nobody is signed in any more. */
export function setSignedOutHandler(handler: () => void) {
  onSignedOut = handler
}

export const api = {
  get: <T>(path: string) => request<T>('GET', path),
  post: <T = void>(path: string, body?: unknown) => write<T>('POST', path, body),
  put: <T>(path: string, body: unknown) => write<T>('PUT', path, body),
  delete: (path: string) => write<void>('DELETE', path),
}

async function write<T>(method: string, path: string, body?: unknown): Promise<T> {
  if (!csrfToken()) {
    // Any answer sets the cookie, including the 401 for someone who is not signed in.
    await send('GET', '/api/auth/me')
  }
  return request<T>(method, path, body)
}

async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  return read<T>(await send(method, path, body))
}

/** For the clinic's home page: a visitor has no session, so no cookies are sent. */
export const publicApi = {
  get: <T>(path: string) => requestAsVisitor<T>('GET', path),
  post: <T>(path: string, body: unknown) => requestAsVisitor<T>('POST', path, body),
}

async function requestAsVisitor<T>(method: string, path: string, body?: unknown): Promise<T> {
  let response: Response
  try {
    response = await fetch(path, {
      method,
      credentials: 'omit',
      headers: body === undefined ? {} : { 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    throw new ApiError(0, i18n.t('errors.network'))
  }
  return read<T>(response)
}

async function read<T>(response: Response): Promise<T> {
  const text = await response.text()
  if (response.ok) {
    return (text ? JSON.parse(text) : undefined) as T
  }
  if (response.status === 401) {
    onSignedOut()
  }
  if (response.headers.get('Content-Type')?.includes('application/problem+json')) {
    const problem = JSON.parse(text) as { detail: string; errors?: FieldProblem[]; code?: string }
    throw new ApiError(response.status, problem.detail, problem.errors, problem.code)
  }
  throw new ApiError(response.status, i18n.t('errors.network'))
}

async function send(method: string, path: string, body?: unknown): Promise<Response> {
  const headers: Record<string, string> = {}
  const token = csrfToken()
  if (token) headers['X-XSRF-TOKEN'] = token
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  try {
    return await fetch(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) })
  } catch {
    throw new ApiError(0, i18n.t('errors.network'))
  }
}

function csrfToken(): string | undefined {
  return document.cookie
    .split('; ')
    .find((cookie) => cookie.startsWith('XSRF-TOKEN='))
    ?.slice('XSRF-TOKEN='.length)
}
