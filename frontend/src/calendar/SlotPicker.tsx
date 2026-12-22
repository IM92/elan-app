import { useMutation, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import type { SlotResponse } from '../api/schema'
import { Field, FormError, Loading, secondaryButton, Select } from '../components/ui'
import { addDays, dayOf, formatTime, today } from '../time'
import { fetchSlots } from './data'

interface SlotPickerProps {
  treatmentId: number
  movingAppointmentId?: number
  day: string
  onDay: (day: string) => void
  staffId?: number
  disabled: boolean
  onPick: (slot: SlotResponse) => void
}

/** Free slots of one day, by person. */
export function SlotPicker(props: SlotPickerProps) {
  const { treatmentId, movingAppointmentId, day, onDay } = props
  const { t } = useTranslation()
  const [staffId, setStaffId] = useState(props.staffId)

  const slots = useQuery({
    queryKey: ['availability', treatmentId, movingAppointmentId, day],
    queryFn: () => fetchSlots(treatmentId, day, day, movingAppointmentId),
    enabled: day !== '',
  })
  const findFirst = useMutation({
    mutationFn: () => fetchSlots(treatmentId, day, addDays(day, 30), movingAppointmentId),
    onSuccess: (found) => {
      const first = found.find((slot) => !staffId || slot.staffId === staffId)
      if (first) onDay(dayOf(first.startsAt))
    },
  })

  const people = new Map(slots.data?.map((slot) => [slot.staffId, slot.staffName]))
  // A person without free slots on this day cannot stay chosen, or the list would be empty for no visible reason.
  const chosen = staffId !== undefined && people.has(staffId) ? staffId : undefined
  const shown = [...people].filter(([id]) => chosen === undefined || id === chosen)

  return (
    <div className="space-y-4">
      <div className="grid gap-4 sm:grid-cols-2">
        <Field
          label={t('calendar.date')}
          type="date"
          required
          min={today()}
          value={day}
          onChange={(event) => {
            findFirst.reset()
            onDay(event.target.value)
          }}
        />
        <Select
          label={t('calendar.person')}
          value={chosen ?? ''}
          onChange={(event) => setStaffId(event.target.value ? Number(event.target.value) : undefined)}
        >
          <option value="">{t('booking.anyone')}</option>
          {[...people].map(([id, name]) => (
            <option key={id} value={id}>
              {name}
            </option>
          ))}
        </Select>
      </div>
      <h3 className="font-semibold">{t('booking.pickSlot')}</h3>
      {slots.isLoading && <Loading />}
      <FormError error={slots.error ?? findFirst.error} />
      {slots.data?.length === 0 && (
        <div className="space-y-3">
          <p className="text-muted">
            {findFirst.isSuccess ? t('booking.noneInMonth') : t('booking.noSlots')}
          </p>
          {!findFirst.isSuccess && (
            <button
              type="button"
              className={secondaryButton}
              disabled={findFirst.isPending}
              onClick={() => findFirst.mutate()}
            >
              {t('booking.findFirst')}
            </button>
          )}
        </div>
      )}
      {shown.map(([id, name]) => (
        <div key={id}>
          <p className="mb-2 text-muted">{name}</p>
          <div className="flex flex-wrap gap-2">
            {slots.data
              ?.filter((slot) => slot.staffId === id)
              .map((slot) => (
                <button
                  key={slot.startsAt}
                  type="button"
                  className={secondaryButton}
                  disabled={props.disabled}
                  onClick={() => props.onPick(slot)}
                >
                  {formatTime(slot.startsAt)}
                </button>
              ))}
          </div>
        </div>
      ))}
    </div>
  )
}
