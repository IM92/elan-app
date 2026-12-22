import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react'
import type { ChatAnswered, ChatMessage, ChatStarted } from '../api/schema'
import { primaryButton, secondaryButton } from '../components/ui'
import { LANGUAGES, type Language } from '../languages'
import texts from '../locales/chat.json'

/** Staff can answer at any time, so the page keeps looking for new messages. */
const POLL_MS = 4000
const STORAGE_KEY = 'elan-chat'

const headerButton = 'min-h-11 rounded-lg px-2 font-semibold whitespace-nowrap hover:bg-white/10'

interface Session {
  token: string
  language: Language
}

/** The website chat as a page of its own, for trying it out. It works without signing in. */
export function ChatPage() {
  return <Chat className="mx-auto h-dvh max-w-xl" />
}

/** Fills the space its class gives it. With onClose it is a panel on another page. */
export function Chat(props: {
  className: string
  /** The language of the page around it. The visitor can choose another one for the chat. */
  pageLanguage?: Language
  onClose?: () => void
  onBooked?: () => void
}) {
  const { className, pageLanguage = 'sr', onClose, onBooked } = props
  const [session, setSession] = useState<Session | null>(() => {
    const stored = localStorage.getItem(STORAGE_KEY)
    return stored ? (JSON.parse(stored) as Session) : null
  })
  const [chosen, setChosen] = useState<Language>()
  const language = session?.language ?? chosen ?? pageLanguage
  const t = texts[language]
  const Title = onClose ? 'h2' : 'h1'

  function change(changed: Session | null) {
    if (changed) localStorage.setItem(STORAGE_KEY, JSON.stringify(changed))
    else localStorage.removeItem(STORAGE_KEY)
    setSession(changed)
  }

  return (
    <div lang={language} className={`flex flex-col bg-white shadow-sm ${className}`}>
      <header className="flex items-center justify-between gap-2 bg-burgundy px-5 py-3 text-white">
        <Title className={`font-display font-semibold whitespace-nowrap ${onClose ? 'text-xl' : 'text-2xl tracking-wide'}`}>ÉLAN Institute</Title>
        <div className="flex">
          {session && (
            <button type="button" className={headerButton} onClick={() => change(null)}>
              {t.again}
            </button>
          )}
          {onClose && (
            <button type="button" className={headerButton} onClick={onClose}>
              {t.close}
            </button>
          )}
        </div>
      </header>
      <p className="bg-black px-5 py-2 text-center text-sm text-white">{t.test}</p>
      {session ? (
        <Conversation key={session.token} session={session} onLost={() => change(null)} onBooked={onBooked} />
      ) : (
        <Start language={language} onLanguage={setChosen} onStarted={(token) => change({ token, language })} />
      )}
    </div>
  )
}

function Start(props: { language: Language; onLanguage: (language: Language) => void; onStarted: (token: string) => void }) {
  const t = texts[props.language]
  const [problem, setProblem] = useState<string>()
  const [starting, setStarting] = useState(false)

  async function start() {
    setStarting(true)
    const response = await call('POST', 'conversations', undefined, { language: props.language })
    setStarting(false)
    if (response?.ok) props.onStarted(((await response.json()) as ChatStarted).token)
    else setProblem(response?.status === 429 ? t.tooMany : t.off)
  }

  return (
    <div className="space-y-6 p-5">
      <h2 className="font-display text-3xl font-semibold">{t.title}</h2>
      <div role="group" aria-label="Jezik / Language / Язык / Мова" className="grid grid-cols-2 gap-2">
        {LANGUAGES.map(({ language, name }) => (
          <button
            key={language}
            type="button"
            lang={language}
            aria-pressed={language === props.language}
            className="min-h-11 rounded-lg border border-muted/40 px-2 font-medium text-primary hover:bg-blush aria-pressed:border-primary aria-pressed:bg-primary aria-pressed:text-white"
            onClick={() => props.onLanguage(language)}
          >
            {name}
          </button>
        ))}
      </div>
      <p className="text-muted">{t.assistant}</p>
      {problem && (
        <p role="alert" className="font-medium text-danger">
          {problem}
        </p>
      )}
      <button type="button" className={primaryButton} disabled={starting} onClick={() => void start()}>
        {t.start}
      </button>
    </div>
  )
}

function Conversation({ session, onLost, onBooked }: { session: Session; onLost: () => void; onBooked?: () => void }) {
  const t = texts[session.language]
  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [text, setText] = useState('')
  const [waiting, setWaiting] = useState(false)
  const [problem, setProblem] = useState<string>()
  const end = useRef<HTMLDivElement>(null)

  const load = useCallback(async () => {
    const response = await call('GET', 'messages', session.token)
    if (response?.ok) setMessages((await response.json()) as ChatMessage[])
    else if (response?.status === 404) onLost()
  }, [session.token, onLost])

  useEffect(() => {
    // The first look happens at once, in a timer like all the others.
    const first = setTimeout(() => void load(), 0)
    const timer = setInterval(() => void load(), POLL_MS)
    return () => {
      clearTimeout(first)
      clearInterval(timer)
    }
  }, [load])

  useEffect(() => {
    end.current?.scrollIntoView({ block: 'end' })
  }, [messages.length, waiting])

  async function send(event: FormEvent) {
    event.preventDefault()
    const sent = text.trim()
    if (!sent || waiting) return
    setText('')
    setProblem(undefined)
    setWaiting(true)
    // The message itself is saved long before the answer is ready.
    const show = setTimeout(() => void load(), 400)
    const response = await call('POST', 'messages', session.token, { text: sent })
    clearTimeout(show)
    await load()
    setWaiting(false)
    if (!response?.ok) {
      setText(sent)
      setProblem(response?.status === 429 ? t.tooMany : t.error)
    } else if (((await response.json()) as ChatAnswered).booked) {
      onBooked?.()
    }
  }

  return (
    <>
      <div role="log" className="flex-1 space-y-3 overflow-y-auto bg-background p-5">
        {messages.map((message) => (
          <div key={message.id} className={`flex ${message.fromVisitor ? 'justify-end' : 'justify-start'}`}>
            <div
              className={`max-w-[85%] rounded-2xl px-4 py-2 whitespace-pre-wrap ${message.fromVisitor ? 'bg-primary text-white' : 'border border-blush bg-white'}`}
            >
              {message.fromStaff && <p className="text-sm font-semibold text-muted">{t.staff}</p>}
              {message.text}
            </div>
          </div>
        ))}
        {waiting && (
          <p role="status" className="text-muted">
            {t.typing}
          </p>
        )}
        <div ref={end} />
      </div>
      <form onSubmit={(event) => void send(event)} className="space-y-2 border-t border-blush p-4">
        {problem && (
          <p role="alert" className="font-medium text-danger">
            {problem}
          </p>
        )}
        <div className="flex gap-3">
          <input
            aria-label={t.placeholder}
            placeholder={t.placeholder}
            autoComplete="off"
            maxLength={1000}
            className="min-h-11 min-w-0 flex-1 rounded-lg border border-muted/60 bg-white px-3"
            value={text}
            onChange={(event) => setText(event.target.value)}
          />
          <button type="submit" className={secondaryButton} disabled={waiting}>
            {t.send}
          </button>
        </div>
      </form>
    </>
  )
}

/** Separate from the staff's client, because a visitor has no session. Undefined without a connection. */
async function call(method: string, path: string, token?: string, body?: unknown): Promise<Response | undefined> {
  const headers: Record<string, string> = {}
  if (token) headers['X-Chat-Token'] = token
  if (body) headers['Content-Type'] = 'application/json'
  try {
    return await fetch(`/api/public/chat/${path}`, {
      method,
      headers,
      credentials: 'omit',
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    return undefined
  }
}
