import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { NavLink, useParams } from 'react-router'
import { api } from '../api/client'
import type { ConversationResponse, DraftResponse, MessageResponse, StaffResponse } from '../api/schema'
import { PickClient } from '../calendar/BookingDialog'
import {
  AttentionLabel,
  Checkbox,
  Choice,
  Dialog,
  fieldError,
  FormError,
  LoadError,
  Loading,
  PageTitle,
  primaryButton,
  secondaryButton,
  TextArea,
} from '../components/ui'
import { formatDateTime } from '../time'
import { canSuggest, useConversations, useInboxSettings, useMessages } from './data'
import { SimulationDialog } from './SimulationDialog'

type Channel = ConversationResponse['channel']

const CHANNELS: Channel[] = ['WEB', 'INSTAGRAM', 'WHATSAPP', 'SMS']
const CATEGORIES: NonNullable<MessageResponse['category']>[] = ['GENERAL', 'BOOKING', 'MEDICAL', 'COMPLAINT', 'SPAM']

/** Where staff can see the photos that clients send, because we do not keep them. */
const ORIGINAL_APP: Partial<Record<Channel, string>> = {
  INSTAGRAM: 'https://www.instagram.com/direct/inbox/',
  WHATSAPP: 'https://web.whatsapp.com/',
}

export function InboxPage({ me }: { me: StaffResponse }) {
  const { t } = useTranslation()
  const { id } = useParams()
  const conversations = useConversations(me)
  const settings = useInboxSettings()
  const [channel, setChannel] = useState<Channel | 'ALL'>('ALL')
  const [onlyWaiting, setOnlyWaiting] = useState(false)
  const [simulating, setSimulating] = useState(false)

  if (conversations.isPending) return <Loading />
  if (conversations.isError) return <LoadError error={conversations.error} retry={() => void conversations.refetch()} />
  const open = conversations.data.find((conversation) => conversation.id === Number(id))
  const shown = conversations.data.filter(
    (conversation) =>
      (channel === 'ALL' || conversation.channel === channel) && (!onlyWaiting || conversation.waitingSince !== null),
  )

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <PageTitle>{t('nav.inbox')}</PageTitle>
        {settings.data?.simulated && (
          <button type="button" className={secondaryButton} onClick={() => setSimulating(true)}>
            {t('inbox.simulation.open')}
          </button>
        )}
      </div>
      {settings.data?.simulated && <p className="text-muted">{t('inbox.simulation.notice')}</p>}
      {simulating && <SimulationDialog onClose={() => setSimulating(false)} />}
      <div className="flex flex-wrap items-center gap-x-6 gap-y-3">
        <Choice
          label={t('inbox.channel')}
          value={channel}
          onChange={setChannel}
          options={(['ALL', ...CHANNELS] as const).map((value) => ({ value, label: t(`inbox.channels.${value}`) }))}
        />
        <Checkbox label={t('inbox.onlyWaiting')} checked={onlyWaiting} onChange={setOnlyWaiting} />
      </div>
      {shown.length === 0 && !open ? (
        <p className="text-muted">{t(conversations.data.length === 0 ? 'inbox.empty' : 'inbox.noneShown')}</p>
      ) : (
        <div className="grid gap-6 md:grid-cols-[18rem_1fr]">
          <ul className="max-h-[calc(100dvh-11rem)] divide-y divide-blush self-start overflow-y-auto rounded-xl border border-blush bg-white">
            {shown.length === 0 && <li className="px-4 py-3 text-muted">{t('inbox.noneShown')}</li>}
            {shown.map((conversation) => (
              <li key={conversation.id}>
                <NavLink
                  to={`/inbox/${conversation.id}`}
                  className={({ isActive }) => `block space-y-1 px-4 py-3 hover:bg-blush/60 ${isActive ? 'bg-blush' : ''}`}
                >
                  <span className="flex justify-between gap-2">
                    <span className="truncate font-semibold">{nameOf(conversation) ?? t('inbox.visitor')}</span>
                    <span className="shrink-0 text-sm text-muted">
                      {t(`inbox.channels.${conversation.channel}`)}
                    </span>
                  </span>
                  <span className="block truncate text-sm">{conversation.preview || t('inbox.photo')}</span>
                  <StateLabel conversation={conversation} />
                </NavLink>
              </li>
            ))}
          </ul>
          {open ? (
            <Thread key={open.id} conversation={open} me={me} />
          ) : (
            <p className="text-muted">{t('inbox.pick')}</p>
          )}
        </div>
      )}
    </div>
  )
}

function nameOf(conversation: ConversationResponse): string | null {
  return conversation.clientName ?? conversation.contactName
}

function StateLabel({ conversation }: { conversation: ConversationResponse }) {
  const { t } = useTranslation()
  if (conversation.waitingSince && conversation.handler === 'DOCTOR') {
    return (
      <span className="inline-flex items-center gap-1 rounded-md border border-danger bg-danger/5 px-2 py-0.5 text-sm font-semibold text-danger">
        <svg aria-hidden viewBox="0 0 16 16" className="size-4 fill-current">
          <path d="M8 1 15.5 14.5H.5Zm-.8 5v4h1.6V6Zm0 5v1.6h1.6V11Z" fillRule="evenodd" />
        </svg>
        {t('inbox.urgent')}
      </span>
    )
  }
  if (conversation.waitingSince) {
    return <AttentionLabel>{t('inbox.waiting')}</AttentionLabel>
  }
  return <span className="text-sm text-muted">{t(`inbox.handlers.${conversation.handler}`)}</span>
}

function Thread({ conversation, me }: { conversation: ConversationResponse; me: StaffResponse }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const messages = useMessages(conversation.id)
  const settings = useInboxSettings()
  const [text, setText] = useState('')
  /** The AI's suggestion that the text began as; none when it was written from scratch. */
  const [draft, setDraft] = useState<DraftResponse>()
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['conversations'] })

  const reply = useMutation({
    mutationFn: () => api.post(`/api/conversations/${conversation.id}/messages`, { text, draftMessageId: draft?.messageId ?? null }),
    onSuccess: () => {
      setText('')
      setDraft(undefined)
      return refresh()
    },
  })
  const release = useMutation({
    mutationFn: () => api.post(`/api/conversations/${conversation.id}/release`),
    onSuccess: refresh,
  })
  const suggest = useMutation({
    mutationFn: () => api.post<DraftResponse>(`/api/conversations/${conversation.id}/draft`),
    onSuccess: (suggestion) => {
      reply.reset()
      setText(suggestion.text)
      setDraft(suggestion)
    },
    // The AI may have found the message to be medical, or a new one has arrived.
    onError: refresh,
  })
  const settle = useMutation({
    mutationFn: () => api.post(`/api/conversations/${conversation.id}/no-answer-needed`),
    onSuccess: refresh,
  })

  if (messages.isPending) return <Loading />
  if (messages.isError) return <LoadError error={messages.error} retry={() => void messages.refetch()} />
  const doctor = me.roles.includes('DOCTOR')
  const mayAnswer = conversation.handler !== 'DOCTOR' || doctor
  const canRelease = conversation.channel === 'WEB' ? conversation.handler !== 'BOT' : conversation.handler === 'DOCTOR'
  const busy = reply.isPending || release.isPending || settle.isPending || suggest.isPending

  return (
    <section className="space-y-4">
      {conversation.channel !== 'WEB' && <Contact conversation={conversation} me={me} />}
      <ol className="space-y-3">
        {messages.data.map((message) => (
          <li key={message.id} className={`flex ${message.direction === 'OUT' ? 'justify-end' : ''}`}>
            <div
              className={`max-w-[85%] rounded-2xl border px-4 py-2 ${message.direction === 'OUT' ? 'border-blush bg-blush' : 'border-blush bg-white'}`}
            >
              <p className="text-sm text-muted">
                {message.direction === 'IN' ? (nameOf(conversation) ?? t('inbox.visitor')) : (message.staffName ?? t('inbox.bot'))},{' '}
                {formatDateTime(message.sentAt)}
                {message.aiDrafted && ` · ${t('inbox.aiDrafted')}`}
              </p>
              {message.photo && (
                <p className="flex flex-wrap items-center gap-x-3">
                  <span className="font-medium">{t('inbox.photo')}</span>
                  {ORIGINAL_APP[conversation.channel] && (
                    <a
                      href={ORIGINAL_APP[conversation.channel]}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex min-h-11 items-center text-primary underline"
                    >
                      {t('inbox.openApp', { app: t(`inbox.channels.${conversation.channel}`) })}
                    </a>
                  )}
                </p>
              )}
              {message.body && <p className="whitespace-pre-wrap">{message.body}</p>}
              {message.shortened && <p className="text-sm text-muted italic">{t('inbox.shortened')}</p>}
              {message.direction === 'IN' && (
                <CategoryOf conversationId={conversation.id} message={message} doctor={doctor} />
              )}
            </div>
          </li>
        ))}
      </ol>
      {mayAnswer ? (
        <form
          className="space-y-3 border-t border-blush pt-4"
          onSubmit={(event: FormEvent) => {
            event.preventDefault()
            reply.mutate()
          }}
        >
          {settings.data?.drafts && canSuggest(conversation, messages.data) && (
            <button
              type="button"
              className={secondaryButton}
              // Never replaces what a person has typed.
              disabled={busy || (text !== '' && text !== draft?.text)}
              onClick={() => suggest.mutate()}
            >
              {t(suggest.isPending ? 'inbox.suggesting' : draft ? 'inbox.suggestAgain' : 'inbox.suggest')}
            </button>
          )}
          <TextArea
            label={t('inbox.reply')}
            hint={draft && t('inbox.checkSuggestion')}
            error={fieldError(reply.error, 'text')}
            required
            rows={draft ? 6 : 3}
            maxLength={2000}
            readOnly={suggest.isPending}
            value={text}
            onChange={(event) => {
              setText(event.target.value)
              if (event.target.value === '') setDraft(undefined)
            }}
          />
          {conversation.handler === 'BOT' && <p className="text-sm text-muted">{t('inbox.takeOver')}</p>}
          <FormError error={fieldError(reply.error, 'text') ? null : (reply.error ?? suggest.error ?? release.error ?? settle.error)} />
          <div className="flex flex-wrap gap-3">
            <button type="submit" className={primaryButton} disabled={busy}>
              {t('inbox.send')}
            </button>
            {canRelease && (
              <button
                type="button"
                className={secondaryButton}
                disabled={busy}
                onClick={() => release.mutate()}
              >
                {t(conversation.channel === 'WEB' ? 'inbox.returnToBot' : 'inbox.returnToReception')}
              </button>
            )}
            {conversation.waitingSince && (
              <button type="button" className={secondaryButton} disabled={busy} onClick={() => settle.mutate()}>
                {t('inbox.noAnswerNeeded')}
              </button>
            )}
          </div>
        </form>
      ) : (
        <p className="border-t border-blush pt-4 text-muted">{t('inbox.doctorOnly')}</p>
      )}
    </section>
  )
}

/** Who is writing: the name in the other app, and the client that the reception connected with it. */
function Contact({ conversation, me }: { conversation: ConversationResponse; me: StaffResponse }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [picking, setPicking] = useState(false)
  const connect = useMutation({
    mutationFn: (clientId: number) => api.put(`/api/conversations/${conversation.id}/client`, { clientId }),
    onSuccess: () => {
      setPicking(false)
      return queryClient.invalidateQueries({ queryKey: ['conversations'] })
    },
  })

  return (
    <div className="flex flex-wrap items-center justify-between gap-3 border-b border-blush pb-4">
      <p>
        <span className="font-semibold">{conversation.contactName}</span>
        <br />
        <span className="text-sm text-muted">
          {conversation.clientName
            ? t('inbox.isClient', { name: conversation.clientName })
            : t('inbox.unknownClient')}
        </span>
      </p>
      {(me.roles.includes('RECEPTION') || me.roles.includes('ADMIN')) && (
        <button type="button" className={secondaryButton} onClick={() => setPicking(true)}>
          {t(conversation.clientName ? 'inbox.changeClient' : 'inbox.connectClient')}
        </button>
      )}
      {picking && (
        <Dialog title={t('inbox.connectClient')} onClose={() => setPicking(false)}>
          <FormError error={connect.error} />
          <PickClient onPick={(client) => connect.mutate(client.id)} />
        </Dialog>
      )}
    </div>
  )
}

/** Staff can correct the category. Only a doctor may say that a message is not medical after all. */
function CategoryOf(props: { conversationId: number; message: MessageResponse; doctor: boolean }) {
  const { message } = props
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const correct = useMutation({
    mutationFn: (category: string) =>
      api.put(`/api/conversations/${props.conversationId}/messages/${message.id}/category`, { category }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['conversations'] }),
  })
  const medical = message.category === 'MEDICAL'

  if (medical && !props.doctor) {
    return <p className="text-sm font-semibold text-danger">{t('inbox.categories.MEDICAL')}</p>
  }
  return (
    <>
      <select
        aria-label={t('inbox.category')}
        className={`min-h-11 text-sm ${medical ? 'font-semibold text-danger' : 'text-muted'}`}
        value={message.category ?? ''}
        disabled={correct.isPending}
        onChange={(event) => correct.mutate(event.target.value)}
      >
        {message.category === null && (
          <option value="" disabled>
            {t('inbox.pickCategory')}
          </option>
        )}
        {CATEGORIES.map((category) => (
          <option key={category} value={category}>
            {t(`inbox.categories.${category}`)}
          </option>
        ))}
      </select>
      <FormError error={correct.error} />
    </>
  )
}
