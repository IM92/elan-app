import { useQuery } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../api/client'
import type {
  NewWaitlistEntryRequest,
  StaffResponse,
  UpdateWaitlistEntryRequest,
  WaitlistEntryResponse,
} from '../api/schema'
import { useTreatments } from '../catalog'
import {
  AttentionLabel,
  Checkbox,
  Choice,
  Dialog,
  Field,
  fieldError,
  FormError,
  LoadError,
  Loading,
  PageTitle,
  primaryButton,
  secondaryButton,
  Select,
  TextArea,
} from '../components/ui'
import { formatDateTime, today } from '../time'
import { useWaitlist, useWaitlistChange } from './data'
import { WaitlistBooking } from './WaitlistBooking'

const STATUSES: WaitlistEntryResponse['status'][] = ['NEW', 'CONTACTED', 'BOOKED', 'CLOSED']
const LANGUAGES: WaitlistEntryResponse['preferredLanguage'][] = ['sr', 'en', 'ru', 'uk']

type Open = { kind: 'new' } | { kind: 'edit' | 'book'; entry: WaitlistEntryResponse }

export function WaitlistPage({ me }: { me: StaffResponse }) {
  const { t } = useTranslation()
  const [view, setView] = useState<'waiting' | 'finished'>('waiting')
  const [open, setOpen] = useState<Open>()
  const waiting = useWaitlist(me)
  const finished = useQuery({
    queryKey: ['waitlist', 'finished'],
    queryFn: () => api.get<WaitlistEntryResponse[]>('/api/waitlist?finished=true'),
    enabled: view === 'finished',
  })
  const entries = view === 'waiting' ? waiting : finished
  const close = () => setOpen(undefined)

  return (
    <div className="max-w-3xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <PageTitle>{t('nav.waitlist')}</PageTitle>
        <button type="button" className={primaryButton} onClick={() => setOpen({ kind: 'new' })}>
          {t('waitlist.add')}
        </button>
      </div>
      <Choice
        label={t('waitlist.view')}
        value={view}
        onChange={setView}
        options={[
          { value: 'waiting', label: t('waitlist.waiting') },
          { value: 'finished', label: t('waitlist.finished') },
        ]}
      />
      {entries.isPending ? (
        <Loading />
      ) : entries.isError ? (
        <LoadError error={entries.error} retry={() => void entries.refetch()} />
      ) : entries.data.length === 0 ? (
        <p className="text-muted">{t(view === 'waiting' ? 'waitlist.nobody' : 'waitlist.nothingFinished')}</p>
      ) : (
        <ul className="divide-y divide-blush rounded-xl border border-blush bg-white">
          {entries.data.map((entry) => (
            <li key={entry.id} className="flex flex-wrap items-center justify-between gap-4 px-4 py-3">
              <div className="min-w-0 flex-1 basis-64 space-y-1">
                <p className="flex flex-wrap items-center gap-x-3 gap-y-1">
                  <span className="font-semibold">
                    {entry.firstName} {entry.lastName}
                  </span>
                  {entry.status === 'NEW' ? (
                    <AttentionLabel>{t('waitlist.statuses.NEW')}</AttentionLabel>
                  ) : (
                    <span className="text-sm text-muted">{t(`waitlist.statuses.${entry.status}`)}</span>
                  )}
                </p>
                <p className="break-words">
                  {entry.treatmentName && <span className="font-medium">{entry.treatmentName}: </span>}
                  {entry.interest}
                </p>
                {entry.note && <p className="break-words whitespace-pre-wrap text-muted">{entry.note}</p>}
                <p className="text-sm text-muted">
                  <a
                    href={`tel:${entry.phone}`}
                    className="inline-flex min-h-11 items-center font-semibold text-primary underline-offset-4 hover:underline"
                  >
                    {entry.phone}
                  </a>
                  {' · '}
                  {t(`languages.${entry.preferredLanguage}`)}
                  {' · '}
                  {t(`waitlist.sources.${entry.source}`)}, {formatDateTime(entry.createdAt)}
                </p>
              </div>
              <div className="flex flex-wrap gap-3">
                <button type="button" className={secondaryButton} onClick={() => setOpen({ kind: 'edit', entry })}>
                  {t('waitlist.edit')}
                </button>
                {view === 'waiting' && (
                  <button type="button" className={primaryButton} onClick={() => setOpen({ kind: 'book', entry })}>
                    {t('waitlist.book')}
                  </button>
                )}
              </div>
            </li>
          ))}
        </ul>
      )}
      {open?.kind === 'new' && <NewEntry onClose={close} />}
      {open?.kind === 'edit' && <EditEntry entry={open.entry} onClose={close} />}
      {open?.kind === 'book' && <WaitlistBooking entry={open.entry} day={today()} onClose={close} />}
    </div>
  )
}

function NewEntry({ onClose }: { onClose: () => void }) {
  const { t } = useTranslation()
  const [firstName, setFirstName] = useState('')
  const [lastName, setLastName] = useState('')
  const [phone, setPhone] = useState('')
  const [email, setEmail] = useState('')
  const [preferredLanguage, setPreferredLanguage] = useState<WaitlistEntryResponse['preferredLanguage']>('sr')
  const [interest, setInterest] = useState('')
  const [treatmentId, setTreatmentId] = useState<number>()
  const [contactConsent, setContactConsent] = useState(false)
  const add = useWaitlistChange((body: NewWaitlistEntryRequest) =>
    api.post<WaitlistEntryResponse>('/api/waitlist', body),
  )

  function submit(event: FormEvent) {
    event.preventDefault()
    add.mutate(
      { firstName, lastName, phone, email, preferredLanguage, interest, treatmentId, contactConsent },
      { onSuccess: onClose },
    )
  }

  return (
    <Dialog title={t('waitlist.newTitle')} onClose={onClose}>
      <form onSubmit={submit} className="space-y-5">
        <div className="grid gap-5 sm:grid-cols-2">
          <Field
            label={t('clients.firstName')}
            required
            maxLength={100}
            value={firstName}
            onChange={(event) => setFirstName(event.target.value)}
            error={fieldError(add.error, 'firstName')}
          />
          <Field
            label={t('clients.lastName')}
            required
            maxLength={100}
            value={lastName}
            onChange={(event) => setLastName(event.target.value)}
            error={fieldError(add.error, 'lastName')}
          />
          <Field
            label={t('clients.phone')}
            type="tel"
            required
            hint={t('clients.phoneHint')}
            value={phone}
            onChange={(event) => setPhone(event.target.value)}
            error={fieldError(add.error, 'phone')}
          />
          <Field
            label={t('clients.email')}
            type="email"
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            error={fieldError(add.error, 'email')}
          />
          <TreatmentSelect value={treatmentId} onChange={setTreatmentId} />
          <Select
            label={t('clients.language')}
            value={preferredLanguage}
            onChange={(event) => setPreferredLanguage(event.target.value as WaitlistEntryResponse['preferredLanguage'])}
          >
            {LANGUAGES.map((language) => (
              <option key={language} value={language}>
                {t(`languages.${language}`)}
              </option>
            ))}
          </Select>
        </div>
        <Field
          label={t('waitlist.interest')}
          required
          maxLength={200}
          hint={t('waitlist.interestHint')}
          value={interest}
          onChange={(event) => setInterest(event.target.value)}
          error={fieldError(add.error, 'interest')}
        />
        <div>
          <Checkbox label={t('waitlist.consent')} checked={contactConsent} onChange={setContactConsent} />
          {fieldError(add.error, 'contactConsent') && (
            <p className="text-sm font-medium text-danger">{t('waitlist.consentNeeded')}</p>
          )}
        </div>
        <FormError error={add.error} />
        <button type="submit" className={primaryButton} disabled={add.isPending}>
          {t('common.save')}
        </button>
      </form>
    </Dialog>
  )
}

function EditEntry({ entry, onClose }: { entry: WaitlistEntryResponse; onClose: () => void }) {
  const { t } = useTranslation()
  const [status, setStatus] = useState(entry.status)
  const [treatmentId, setTreatmentId] = useState(entry.treatmentId ?? undefined)
  const [note, setNote] = useState(entry.note ?? '')
  const save = useWaitlistChange((body: UpdateWaitlistEntryRequest) =>
    api.put<WaitlistEntryResponse>(`/api/waitlist/${entry.id}`, body),
  )

  function submit(event: FormEvent) {
    event.preventDefault()
    save.mutate({ status, treatmentId, note, version: entry.version }, { onSuccess: onClose })
  }

  return (
    <Dialog title={`${entry.firstName} ${entry.lastName}`} onClose={onClose}>
      <form onSubmit={submit} className="space-y-5">
        <p>{entry.interest}</p>
        <div className="grid gap-5 sm:grid-cols-2">
          <Select
            label={t('waitlist.status')}
            value={status}
            onChange={(event) => setStatus(event.target.value as WaitlistEntryResponse['status'])}
          >
            {STATUSES.map((option) => (
              <option key={option} value={option}>
                {t(`waitlist.statuses.${option}`)}
              </option>
            ))}
          </Select>
          <TreatmentSelect value={treatmentId} onChange={setTreatmentId} />
        </div>
        <TextArea
          label={t('waitlist.note')}
          maxLength={1000}
          hint={t('common.noHealthData')}
          value={note}
          onChange={(event) => setNote(event.target.value)}
        />
        <FormError error={save.error} />
        <button type="submit" className={primaryButton} disabled={save.isPending}>
          {t('common.save')}
        </button>
      </form>
    </Dialog>
  )
}

function TreatmentSelect(props: { value?: number; onChange: (id: number | undefined) => void }) {
  const { t } = useTranslation()
  const treatments = useTreatments()
  return (
    <Select
      label={t('booking.treatment')}
      value={props.value ?? ''}
      onChange={(event) => props.onChange(event.target.value ? Number(event.target.value) : undefined)}
      error={treatments.error?.message}
    >
      <option value="">{t('waitlist.notChosen')}</option>
      {treatments.data
        ?.filter((treatment) => treatment.active || treatment.id === props.value)
        .map((treatment) => (
          <option key={treatment.id} value={treatment.id}>
            {treatment.name}
          </option>
        ))}
    </Select>
  )
}
