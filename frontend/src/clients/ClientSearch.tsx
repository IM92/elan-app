import { useQuery } from '@tanstack/react-query'
import { useEffect, useState, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../api/client'
import type { ClientResponse } from '../api/schema'
import { Field, FormError } from '../components/ui'

const MIN_LENGTH = 2
const TYPING_PAUSE_MS = 250

/** A search box with its results; `children` renders one result. */
export function ClientSearch({ children }: { children: (client: ClientResponse) => ReactNode }) {
  const { t } = useTranslation()
  const [text, setText] = useState('')
  const [searched, setSearched] = useState('')

  useEffect(() => {
    const timer = setTimeout(() => setSearched(text.trim()), TYPING_PAUSE_MS)
    return () => clearTimeout(timer)
  }, [text])

  const results = useQuery({
    queryKey: ['client-search', searched],
    queryFn: () => api.post<ClientResponse[]>('/api/clients/search', { text: searched }),
    enabled: searched.length >= MIN_LENGTH,
  })

  return (
    <div className="space-y-4">
      <Field
        label={t('booking.searchClient')}
        hint={t('booking.searchHint')}
        type="search"
        autoComplete="off"
        autoFocus
        value={text}
        onChange={(event) => setText(event.target.value)}
      />
      <FormError error={results.error} />
      {results.data?.length === 0 && <p className="text-muted">{t('booking.noClients')}</p>}
      {results.data && results.data.length > 0 && (
        <ul className="divide-y divide-blush rounded-xl border border-blush bg-white">
          {results.data.map((client) => (
            <li key={client.id}>{children(client)}</li>
          ))}
        </ul>
      )}
    </div>
  )
}

export const clientRowClass = 'flex min-h-11 w-full flex-wrap items-center justify-between gap-x-4 px-4 py-2 text-left hover:bg-blush/60'

export function ClientSummary({ client }: { client: ClientResponse }) {
  return (
    <>
      <span className="font-semibold text-primary">
        {client.firstName} {client.lastName}
      </span>
      <span className="text-muted">{client.phone ?? (client.instagram && `@${client.instagram}`) ?? client.email}</span>
    </>
  )
}
