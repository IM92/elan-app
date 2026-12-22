import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, ApiError } from '../api/client'
import type { SameDayApprovalRequest, SameDayApprovalResponse } from '../api/schema'
import { useMe } from '../auth'
import { useTreatments } from '../catalog'
import { FormError, secondaryButton, Select } from '../components/ui'

const approve = (body: SameDayApprovalRequest) => api.post<SameDayApprovalResponse>('/api/same-day-approvals', body)

/**
 * The reason why a slot was refused. When a doctor's approval is missing, a doctor can give it here
 * and anyone else reads what to do.
 */
export function BookingError(props: { error: Error | null; clientId: number; treatmentId: number; day: string }) {
  const { t } = useTranslation()
  const me = useMe()
  const approval = useMutation({ mutationFn: approve })

  if (!props.error) return null
  if (!(props.error instanceof ApiError && props.error.code === 'same-day-approval-required')) {
    return <FormError error={props.error} />
  }
  if (approval.isSuccess) return <p role="status">{t('booking.approved')}</p>
  return (
    <div className="space-y-3">
      <FormError error={props.error} />
      {me.data?.roles.includes('DOCTOR') ? (
        <button
          type="button"
          className={secondaryButton}
          disabled={approval.isPending}
          onClick={() => approval.mutate({ clientId: props.clientId, treatmentId: props.treatmentId, day: props.day })}
        >
          {t('booking.approveMyself')}
        </button>
      ) : (
        <p>{t('booking.askDoctor')}</p>
      )}
      <FormError error={approval.error} />
    </div>
  )
}

/** Lets a doctor approve one more treatment for a client on the day of an appointment. */
export function SameDayApprovalForm({ clientId, day }: { clientId: number; day: string }) {
  const { t } = useTranslation()
  const treatments = useTreatments()
  const [treatmentId, setTreatmentId] = useState('')
  const approval = useMutation({ mutationFn: approve })

  return (
    <form
      className="space-y-3 border-t border-blush pt-5"
      onSubmit={(event) => {
        event.preventDefault()
        approval.mutate({ clientId, treatmentId: Number(treatmentId), day })
      }}
    >
      <h3 className="font-semibold">{t('appointment.approvalTitle')}</h3>
      <Select
        label={t('booking.treatment')}
        hint={t('appointment.approvalHint')}
        required
        value={treatmentId}
        onChange={(event) => {
          approval.reset()
          setTreatmentId(event.target.value)
        }}
      >
        <option value="">{t('common.choose')}</option>
        {treatments.data
          ?.filter((treatment) => treatment.active)
          .map((treatment) => (
            <option key={treatment.id} value={treatment.id}>
              {treatment.name}
            </option>
          ))}
      </Select>
      <FormError error={treatments.error ?? approval.error} />
      {approval.isSuccess && <p role="status">{t('appointment.approvalDone')}</p>}
      <button type="submit" className={secondaryButton} disabled={approval.isPending}>
        {t('appointment.approve')}
      </button>
    </form>
  )
}
