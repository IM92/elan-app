import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../api/client'
import type { TreatmentDetailsRequest, TreatmentResponse, UpdateTreatmentRequest } from '../api/schema'
import { ROLES, type Role } from '../auth'
import { useDevices, useRooms, useTreatments } from '../catalog'
import { Checkbox, Field, fieldError, FormError, LoadError, Loading, Note, primaryButton, Select } from '../components/ui'
import { CatalogTable } from './CatalogTable'

export function Treatments() {
  const { t } = useTranslation()
  const treatments = useTreatments()

  if (treatments.isPending) return <Loading />
  if (treatments.isError) return <LoadError error={treatments.error} retry={() => void treatments.refetch()} />
  return (
    <CatalogTable
      items={treatments.data}
      addLabel={t('settings.addTreatment')}
      columns={[
        { label: t('settings.duration'), cell: (item) => item.durationMin },
        { label: t('settings.buffer'), cell: (item) => item.bufferMin },
        { label: t('settings.performedBy'), cell: (item) => item.performedBy.map((role) => t(`roles.${role}`)).join(', ') },
        { label: t('settings.roomType'), cell: (item) => item.roomType },
        { label: t('settings.deviceType'), cell: (item) => item.deviceType ?? t('settings.noDevice') },
      ]}
      form={(item, close) => <TreatmentForm treatment={item} onSaved={close} />}
    />
  )
}

function TreatmentForm({ treatment, onSaved }: { treatment?: TreatmentResponse; onSaved: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const rooms = useRooms()
  const devices = useDevices()
  const [name, setName] = useState(treatment?.name ?? '')
  const [nameEn, setNameEn] = useState(treatment?.nameEn ?? '')
  const [nameRu, setNameRu] = useState(treatment?.nameRu ?? '')
  const [nameUk, setNameUk] = useState(treatment?.nameUk ?? '')
  const [duration, setDuration] = useState(String(treatment?.durationMin ?? 30))
  const [buffer, setBuffer] = useState(String(treatment?.bufferMin ?? 10))
  const [staffBuffer, setStaffBuffer] = useState(String(treatment?.staffBufferMin ?? 5))
  const [performedBy, setPerformedBy] = useState<Role[]>(treatment?.performedBy ?? ['DOCTOR'])
  const [roomType, setRoomType] = useState(treatment?.roomType ?? '')
  const [deviceType, setDeviceType] = useState(treatment?.deviceType ?? '')
  const [consultation, setConsultation] = useState(treatment?.consultation ?? false)
  const [requiresPriorConsultation, setRequires] = useState(treatment?.requiresPriorConsultation ?? false)
  const [active, setActive] = useState(treatment?.active ?? true)

  const save = useMutation({
    mutationFn: () => {
      const details: TreatmentDetailsRequest = {
        name,
        nameEn,
        nameRu,
        nameUk,
        durationMin: Number(duration),
        bufferMin: Number(buffer),
        staffBufferMin: Number(staffBuffer),
        performedBy,
        roomType,
        deviceType,
        consultation,
        requiresPriorConsultation: requiresPriorConsultation && !consultation,
      }
      if (treatment) {
        const body: UpdateTreatmentRequest = { treatment: details, active, version: treatment.version }
        return api.put<TreatmentResponse>(`/api/treatments/${treatment.id}`, body)
      }
      return api.post<TreatmentResponse>('/api/treatments', details)
    },
    onSuccess: async () => {
      await Promise.all(
        ['treatments', 'working-times', 'availability'].map((key) => queryClient.invalidateQueries({ queryKey: [key] })),
      )
      onSaved()
    },
  })

  const errorOf = (field: string) => fieldError(save.error, field) ?? fieldError(save.error, `treatment.${field}`)
  const typesOf = (types: string[] | undefined, current: string) =>
    [...new Set([...(types ?? []), ...(current ? [current] : [])])].sort((a, b) => a.localeCompare(b, 'sr'))

  function submit(event: FormEvent) {
    event.preventDefault()
    save.mutate()
  }

  return (
    <form onSubmit={submit} className="space-y-5">
      <Field
        label={t('settings.name')}
        required
        maxLength={100}
        value={name}
        onChange={(event) => setName(event.target.value)}
        error={errorOf('name')}
      />
      <fieldset>
        <legend className="mb-1 font-medium">{t('settings.translations')}</legend>
        <Note hint={t('settings.translationsHint')} />
        <div className="mt-2 grid gap-5 sm:grid-cols-3">
          <Field
            label={t('settings.nameEn')}
            lang="en"
            maxLength={100}
            value={nameEn}
            onChange={(event) => setNameEn(event.target.value)}
            error={errorOf('nameEn')}
          />
          <Field
            label={t('settings.nameRu')}
            lang="ru"
            maxLength={100}
            value={nameRu}
            onChange={(event) => setNameRu(event.target.value)}
            error={errorOf('nameRu')}
          />
          <Field
            label={t('settings.nameUk')}
            lang="uk"
            maxLength={100}
            value={nameUk}
            onChange={(event) => setNameUk(event.target.value)}
            error={errorOf('nameUk')}
          />
        </div>
      </fieldset>
      <div className="grid gap-5 sm:grid-cols-3">
        <Field
          label={t('settings.duration')}
          type="number"
          min={1}
          max={480}
          required
          value={duration}
          onChange={(event) => setDuration(event.target.value)}
          error={errorOf('durationMin')}
        />
        <Field
          label={t('settings.buffer')}
          hint={t('settings.bufferHint')}
          type="number"
          min={0}
          max={480}
          required
          value={buffer}
          onChange={(event) => setBuffer(event.target.value)}
          error={errorOf('bufferMin')}
        />
        <Field
          label={t('settings.staffBuffer')}
          hint={t('settings.staffBufferHint')}
          type="number"
          min={0}
          max={480}
          required
          value={staffBuffer}
          onChange={(event) => setStaffBuffer(event.target.value)}
          error={errorOf('staffBufferMin')}
        />
      </div>
      <fieldset>
        <legend className="mb-1 font-medium">{t('settings.performedBy')}</legend>
        {ROLES.map((role) => (
          <Checkbox
            key={role}
            label={t(`roles.${role}`)}
            checked={performedBy.includes(role)}
            onChange={(checked) =>
              setPerformedBy(checked ? [...performedBy, role] : performedBy.filter((other) => other !== role))
            }
          />
        ))}
        <Note error={errorOf('performedBy')} />
      </fieldset>
      <div className="grid gap-5 sm:grid-cols-2">
        <Select
          label={t('settings.roomType')}
          required
          value={roomType}
          onChange={(event) => setRoomType(event.target.value)}
          error={errorOf('roomType')}
        >
          <option value="">{t('common.choose')}</option>
          {typesOf(rooms.data?.map((room) => room.roomType), roomType).map((type) => (
            <option key={type}>{type}</option>
          ))}
        </Select>
        <Select
          label={t('settings.deviceType')}
          value={deviceType}
          onChange={(event) => setDeviceType(event.target.value)}
          error={errorOf('deviceType')}
        >
          <option value="">{t('settings.noDevice')}</option>
          {typesOf(devices.data?.map((device) => device.deviceType), deviceType).map((type) => (
            <option key={type}>{type}</option>
          ))}
        </Select>
      </div>
      <div>
        <Checkbox label={t('settings.consultation')} checked={consultation} onChange={setConsultation} />
        {!consultation && (
          <Checkbox label={t('settings.requiresConsultation')} checked={requiresPriorConsultation} onChange={setRequires} />
        )}
        {treatment && <Checkbox label={t('common.active')} checked={active} onChange={setActive} />}
      </div>
      {treatment && <p className="text-sm text-muted">{t('settings.bookedStay')}</p>}
      <FormError error={save.error} />
      <button type="submit" className={primaryButton} disabled={save.isPending}>
        {t('common.save')}
      </button>
    </form>
  )
}
