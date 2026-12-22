import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../api/client'
import type { ClientDetailsRequest, ClientResponse, UpdateClientRequest } from '../api/schema'
import { Checkbox, Field, fieldError, FormError, primaryButton, Select } from '../components/ui'

const LANGUAGES: ClientResponse['preferredLanguage'][] = ['sr', 'en', 'ru', 'uk']

/** Adds a client, or changes the given one. `actions` are buttons next to "save". */
export function ClientForm(props: { client?: ClientResponse; onSaved: (client: ClientResponse) => void; actions?: ReactNode }) {
  const { client, onSaved } = props
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  // Taken once, when the form opens: a background refresh must not hide that someone else saved meanwhile.
  const [version] = useState(client?.version)
  const [firstName, setFirstName] = useState(client?.firstName ?? '')
  const [lastName, setLastName] = useState(client?.lastName ?? '')
  const [phone, setPhone] = useState(client?.phone ?? '')
  const [instagram, setInstagram] = useState(client?.instagram ?? '')
  const [email, setEmail] = useState(client?.email ?? '')
  const [preferredLanguage, setPreferredLanguage] = useState(client?.preferredLanguage ?? 'sr')
  const [reminderConsent, setReminderConsent] = useState(Boolean(client?.reminderConsentAt))
  const [marketingConsent, setMarketingConsent] = useState(Boolean(client?.marketingConsentAt))

  const save = useMutation({
    mutationFn: () => {
      const details: ClientDetailsRequest = {
        firstName,
        lastName,
        phone,
        instagram,
        email,
        preferredLanguage,
        reminderConsent,
        marketingConsent,
      }
      if (client && version !== undefined) {
        const body: UpdateClientRequest = { client: details, version }
        return api.put<ClientResponse>(`/api/clients/${client.id}`, body)
      }
      return api.post<ClientResponse>('/api/clients', details)
    },
    onSuccess: (saved) => {
      queryClient.setQueryData(['client', saved.id], saved)
      void queryClient.invalidateQueries({ queryKey: ['client-search'] })
      void queryClient.invalidateQueries({ queryKey: ['appointments'] })
      onSaved(saved)
    },
  })

  // Field names of a changed client arrive as "client.firstName".
  const errorOf = (field: string) => fieldError(save.error, field) ?? fieldError(save.error, `client.${field}`)

  function submit(event: FormEvent) {
    event.preventDefault()
    save.mutate()
  }

  return (
    <form onSubmit={submit} className="space-y-5">
      <div className="grid gap-5 sm:grid-cols-2">
        <Field
          label={t('clients.firstName')}
          required
          maxLength={100}
          value={firstName}
          onChange={(event) => setFirstName(event.target.value)}
          error={errorOf('firstName')}
        />
        <Field
          label={t('clients.lastName')}
          required
          maxLength={100}
          value={lastName}
          onChange={(event) => setLastName(event.target.value)}
          error={errorOf('lastName')}
        />
        <Field
          label={t('clients.phone')}
          type="tel"
          hint={t('clients.phoneHint')}
          value={phone}
          onChange={(event) => setPhone(event.target.value)}
          error={errorOf('phone')}
        />
        <Field
          label={t('clients.instagram')}
          autoCapitalize="none"
          value={instagram}
          onChange={(event) => setInstagram(event.target.value)}
          error={errorOf('instagram')}
        />
        <Field
          label={t('clients.email')}
          type="email"
          value={email}
          onChange={(event) => setEmail(event.target.value)}
          error={errorOf('email')}
        />
        <Select
          label={t('clients.language')}
          value={preferredLanguage}
          onChange={(event) => setPreferredLanguage(event.target.value as ClientResponse['preferredLanguage'])}
        >
          {LANGUAGES.map((language) => (
            <option key={language} value={language}>
              {t(`languages.${language}`)}
            </option>
          ))}
        </Select>
      </div>
      <fieldset>
        <legend className="mb-1 font-medium">{t('clients.consents')}</legend>
        <Checkbox label={t('clients.reminderConsent')} checked={reminderConsent} onChange={setReminderConsent} />
        <Checkbox label={t('clients.marketingConsent')} checked={marketingConsent} onChange={setMarketingConsent} />
      </fieldset>
      <FormError error={save.error} />
      <div className="flex flex-wrap gap-3">
        <button type="submit" className={primaryButton} disabled={save.isPending}>
          {t('common.save')}
        </button>
        {props.actions}
      </div>
    </form>
  )
}
