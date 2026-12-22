import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { NavLink, useParams } from 'react-router'
import { api } from '../api/client'
import type { ConversationResponse, StaffResponse } from '../api/schema'
import { FormError, LoadError, Loading, PageTitle, primaryButton, secondaryButton } from '../components/ui'
import { formatDateTime } from '../time'
import { useConversations, useMessages } from './data'

export function InboxPage({ me }: { me: StaffResponse }) {
  const { t } = useTranslation()
  const { id } = useParams()
  const conversations = useConversations(me)

  if (conversations.isPending) return <Loading />
  if (conversations.isError) return <LoadError error={conversations.error} retry={() => void conversations.refetch()} />
  const open = conversations.data.find((conversation) => conversation.id === Number(id))

  return (
    <div className="space-y-6">
      <PageTitle>{t('nav.inbox')}</PageTitle>
      {conversations.data.length === 0 ? (
        <p className="text-muted">{t('inbox.empty')}</p>
      ) : (
        <div className="grid gap-6 md:grid-cols-[18rem_1fr]">
          <ul className="max-h-[calc(100dvh-11rem)] divide-y divide-blush self-start overflow-y-auto rounded-xl border border-blush bg-white">
            {conversations.data.map((conversation) => (
              <li key={conversation.id}>
                <NavLink
                  to={`/inbox/${conversation.id}`}
                  className={({ isActive }) => `block space-y-1 px-4 py-3 hover:bg-blush/60 ${isActive ? 'bg-blush' : ''}`}
                >
                  <span className="flex justify-between gap-2">
                    <span className="truncate font-semibold">{conversation.clientName ?? t('inbox.visitor')}</span>
                    <span className="shrink-0 text-sm text-muted">
                      {t(`inbox.channels.${conversation.channel}`)}
                    </span>
                  </span>
                  <span className="block truncate text-sm">{conversation.preview}</span>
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
    return (
      <span className="inline-block rounded-md border border-amber-600 bg-amber-100 px-2 py-0.5 text-sm font-semibold text-amber-950">
        {t('inbox.waiting')}
      </span>
    )
  }
  return <span className="text-sm text-muted">{t(`inbox.handlers.${conversation.handler}`)}</span>
}

function Thread({ conversation, me }: { conversation: ConversationResponse; me: StaffResponse }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const messages = useMessages(conversation.id)
  const [text, setText] = useState('')
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['conversations'] })

  const reply = useMutation({
    mutationFn: () => api.post(`/api/conversations/${conversation.id}/messages`, { text }),
    onSuccess: () => {
      setText('')
      return refresh()
    },
  })
  const release = useMutation({
    mutationFn: () => api.post(`/api/conversations/${conversation.id}/return-to-bot`),
    onSuccess: refresh,
  })

  if (messages.isPending) return <Loading />
  if (messages.isError) return <LoadError error={messages.error} retry={() => void messages.refetch()} />
  const mayAnswer = conversation.handler !== 'DOCTOR' || me.roles.includes('DOCTOR')

  return (
    <section className="space-y-4">
      <ol className="space-y-3">
        {messages.data.map((message) => (
          <li key={message.id} className={`flex ${message.direction === 'OUT' ? 'justify-end' : ''}`}>
            <div
              className={`max-w-[85%] rounded-2xl border px-4 py-2 ${message.direction === 'OUT' ? 'border-blush bg-blush' : 'border-blush bg-white'}`}
            >
              <p className="text-sm text-muted">
                {message.direction === 'IN' ? t('inbox.visitor') : (message.staffName ?? t('inbox.bot'))},{' '}
                {formatDateTime(message.sentAt)}
                {message.direction === 'IN' && message.category && (
                  <span className={message.category === 'MEDICAL' ? 'font-semibold text-danger' : ''}>
                    {' '}
                    · {t(`inbox.categories.${message.category}`)}
                  </span>
                )}
              </p>
              <p className="whitespace-pre-wrap">{message.body}</p>
              {message.shortened && <p className="text-sm text-muted italic">{t('inbox.shortened')}</p>}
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
          <label className="block">
            <span className="mb-1 block font-medium">{t('inbox.reply')}</span>
            <textarea
              required
              rows={3}
              maxLength={2000}
              className="w-full rounded-lg border border-muted/60 bg-white px-3 py-2"
              value={text}
              onChange={(event) => setText(event.target.value)}
            />
          </label>
          {conversation.handler === 'BOT' && <p className="text-sm text-muted">{t('inbox.takeOver')}</p>}
          <FormError error={reply.error ?? release.error} />
          <div className="flex flex-wrap gap-3">
            <button type="submit" className={primaryButton} disabled={reply.isPending}>
              {t('inbox.send')}
            </button>
            {conversation.handler !== 'BOT' && (
              <button
                type="button"
                className={secondaryButton}
                disabled={release.isPending}
                onClick={() => release.mutate()}
              >
                {t('inbox.returnToBot')}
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
