import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useParams } from 'react-router'
import { api } from '../api/client'
import type { ClientResponse, StaffResponse } from '../api/schema'
import { LoadError, Loading, PageTitle, primaryButton, secondaryButton } from '../components/ui'
import { ClientAppointments } from './ClientAppointments'
import { ClientForm } from './ClientForm'
import { ClientSearch, ClientSummary, clientRowClass } from './ClientSearch'

export function ClientsPage() {
  const { t } = useTranslation()
  return (
    <div className="max-w-2xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <PageTitle>{t('nav.clients')}</PageTitle>
        <Link to="/clients/new" className={primaryButton}>
          {t('clients.add')}
        </Link>
      </div>
      <ClientSearch>
        {(client) => (
          <Link to={`/clients/${client.id}`} className={clientRowClass}>
            <ClientSummary client={client} />
          </Link>
        )}
      </ClientSearch>
    </div>
  )
}

export function NewClientPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  return (
    <div className="max-w-2xl space-y-6">
      <PageTitle>{t('clients.newTitle')}</PageTitle>
      <ClientForm onSaved={() => void navigate('/clients')} actions={<BackToClients />} />
    </div>
  )
}

export function EditClientPage({ me }: { me: StaffResponse }) {
  const { id } = useParams()
  const navigate = useNavigate()
  const client = useQuery({
    queryKey: ['client', Number(id)],
    queryFn: () => api.get<ClientResponse>(`/api/clients/${id}`),
  })

  if (client.isPending) return <Loading />
  if (client.isError) return <LoadError error={client.error} retry={() => void client.refetch()} />
  return (
    <div className="max-w-2xl space-y-6">
      <PageTitle>
        {client.data.firstName} {client.data.lastName}
      </PageTitle>
      <ClientAppointments clientId={client.data.id} me={me} />
      <ClientForm
        key={client.data.id}
        client={client.data}
        onSaved={() => void navigate('/clients')}
        actions={<BackToClients />}
      />
    </div>
  )
}

function BackToClients() {
  const { t } = useTranslation()
  return (
    <Link to="/clients" className={secondaryButton}>
      {t('common.cancel')}
    </Link>
  )
}
