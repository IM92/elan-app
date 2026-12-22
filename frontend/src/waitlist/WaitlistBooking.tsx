import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../api/client'
import type { ClientResponse, ConnectClientRequest, WaitlistEntryResponse } from '../api/schema'
import { BookingDialog } from '../calendar/BookingDialog'
import { ClientSummary, clientRowClass } from '../clients/ClientSearch'
import { Dialog, FormError, LoadError, Loading, primaryButton } from '../components/ui'
import { useWaitlistChange } from './data'

/** Makes the waiting person a client if they are not one yet, then books without typing anything again. */
export function WaitlistBooking(props: {
  entry: WaitlistEntryResponse
  day: string
  /** The treatment whose slot is offered, when that is why the person is called. */
  treatmentId?: number
  onClose: () => void
}) {
  const { entry, onClose } = props
  const { t } = useTranslation()
  const [clientId, setClientId] = useState(entry.clientId)
  const client = useQuery({
    queryKey: ['client', clientId],
    queryFn: () => api.get<ClientResponse>(`/api/clients/${clientId}`),
    enabled: clientId !== null,
  })
  const booked = useWaitlistChange(() => api.post<WaitlistEntryResponse>(`/api/waitlist/${entry.id}/booked`))
  const finish = () => booked.mutate(undefined, { onSuccess: onClose })

  if (clientId !== null && client.data && !booked.isError) {
    return (
      <BookingDialog
        day={props.day}
        client={client.data}
        treatmentId={props.treatmentId ?? entry.treatmentId ?? undefined}
        source={entry.source === 'WEB' ? 'WEB' : 'PHONE'}
        onBooked={finish}
        onClose={onClose}
      />
    )
  }
  return (
    <Dialog title={t('waitlist.bookTitle')} onClose={onClose}>
      {booked.isError ? (
        <LoadError error={booked.error} retry={finish} />
      ) : clientId === null ? (
        <Connect entry={entry} onConnected={setClientId} />
      ) : client.isError ? (
        <LoadError error={client.error} retry={() => void client.refetch()} />
      ) : (
        <Loading />
      )}
    </Dialog>
  )
}

function Connect({ entry, onConnected }: { entry: WaitlistEntryResponse; onConnected: (clientId: number | null) => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const known = useQuery({
    queryKey: ['client-search', entry.phone],
    queryFn: () => api.post<ClientResponse[]>('/api/clients/search', { text: entry.phone }),
  })
  const connect = useMutation({
    mutationFn: (body: ConnectClientRequest) =>
      api.post<WaitlistEntryResponse>(`/api/waitlist/${entry.id}/client`, body),
    onSuccess: (connected) => {
      void queryClient.invalidateQueries({ queryKey: ['waitlist'] })
      void queryClient.invalidateQueries({ queryKey: ['client-search'] })
      onConnected(connected.clientId)
    },
  })

  if (known.isPending) return <Loading />
  if (known.isError) return <LoadError error={known.error} retry={() => void known.refetch()} />
  return (
    <div className="space-y-5">
      <p>
        <span className="font-semibold">
          {entry.firstName} {entry.lastName}
        </span>
        , {entry.phone}
        <br />
        {entry.interest}
      </p>
      {known.data.length > 0 && (
        <div className="space-y-2">
          <p className="font-medium">{t('waitlist.sameNumber')}</p>
          <ul className="divide-y divide-blush rounded-xl border border-blush bg-white">
            {known.data.map((client) => (
              <li key={client.id}>
                <button
                  type="button"
                  className={clientRowClass}
                  disabled={connect.isPending}
                  onClick={() => connect.mutate({ clientId: client.id })}
                >
                  <ClientSummary client={client} />
                </button>
              </li>
            ))}
          </ul>
          <p className="text-muted">{t('waitlist.orNew')}</p>
        </div>
      )}
      <FormError error={connect.error} />
      <button type="button" className={primaryButton} disabled={connect.isPending} onClick={() => connect.mutate({})}>
        {t('waitlist.addClient')}
      </button>
    </div>
  )
}
