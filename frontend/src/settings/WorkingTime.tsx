import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../api/client'
import type { AbsenceResponse, CreateAbsenceRequest, Shift, WorkingWeek } from '../api/schema'
import { ImpossibleNotice } from '../calendar/Attention'
import { Field, fieldError, FormError, LoadError, Loading, primaryButton, secondaryButton } from '../components/ui'
import { addDays, formatDateTime, today, toInstant } from '../time'

const DAYS: Shift['dayOfWeek'][] = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']

export function WorkingTimeSections({ staffId }: { staffId: number }) {
  const week = useQuery({
    queryKey: ['working-hours', staffId],
    queryFn: () => api.get<WorkingWeek>(`/api/staff/${staffId}/working-hours`),
    // Unsaved shifts in the form must survive switching to another window and back.
    refetchOnWindowFocus: false,
  })

  if (week.isPending) return <Loading />
  if (week.isError) return <LoadError error={week.error} retry={() => void week.refetch()} />
  return (
    <>
      <WeekForm staffId={staffId} saved={week.data.shifts} />
      <ImpossibleNotice staffId={staffId} />
      <Absences staffId={staffId} />
    </>
  )
}

function WeekForm({ staffId, saved }: { staffId: number; saved: Shift[] }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [shifts, setShifts] = useState(() =>
    saved.map((shift) => ({ ...shift, startsAt: shift.startsAt.slice(0, 5), endsAt: shift.endsAt.slice(0, 5) })),
  )

  const save = useMutation({
    mutationFn: () => api.put<WorkingWeek>(`/api/staff/${staffId}/working-hours`, { shifts }),
    onSuccess: (week) => {
      queryClient.setQueryData(['working-hours', staffId], week)
      void queryClient.invalidateQueries({ queryKey: ['appointments'] })
      return queryClient.invalidateQueries({ queryKey: ['working-times'] })
    },
  })

  function change(changed: Shift[]) {
    setShifts(changed)
    save.reset()
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    save.mutate()
  }

  return (
    <form onSubmit={submit} className="space-y-4 border-t border-blush pt-8">
      <div>
        <h2 className="text-lg font-semibold">{t('workingTime.title')}</h2>
        <p className="text-sm text-muted">{t('workingTime.hint')}</p>
      </div>
      {DAYS.map((day) => (
        <fieldset key={day} className="flex flex-wrap items-center gap-3 border-b border-blush pb-3">
          <legend className="sr-only">{t(`workingTime.days.${day}`)}</legend>
          <span aria-hidden className="w-28 font-medium">
            {t(`workingTime.days.${day}`)}
          </span>
          <div className="flex flex-1 flex-col gap-2">
            {shifts.every((shift) => shift.dayOfWeek !== day) && (
              <span className="text-muted">{t('workingTime.free')}</span>
            )}
            {shifts.map(
              (shift, index) =>
                shift.dayOfWeek === day && (
                  <div key={index} className="flex flex-wrap items-center gap-2">
                    {(['startsAt', 'endsAt'] as const).map((edge) => (
                      <input
                        key={edge}
                        type="time"
                        required
                        aria-label={t(edge === 'startsAt' ? 'workingTime.from' : 'workingTime.to')}
                        className="min-h-11 rounded-lg border border-muted/60 bg-white px-3"
                        value={shift[edge]}
                        onChange={(event) =>
                          change(shifts.map((other, i) => (i === index ? { ...other, [edge]: event.target.value } : other)))
                        }
                      />
                    ))}
                    <button
                      type="button"
                      className={secondaryButton}
                      onClick={() => change(shifts.filter((_, i) => i !== index))}
                    >
                      {t('common.remove')}
                    </button>
                  </div>
                ),
            )}
          </div>
          <button
            type="button"
            className={secondaryButton}
            onClick={() => change([...shifts, { dayOfWeek: day, startsAt: '09:00', endsAt: '17:00' }])}
          >
            {t('workingTime.addShift')}
          </button>
        </fieldset>
      ))}
      {fieldError(save.error, 'shifts') ? (
        <p role="alert" className="font-medium text-danger">
          {fieldError(save.error, 'shifts')}
        </p>
      ) : (
        <FormError error={save.error} />
      )}
      {save.isSuccess && <p role="status">{t('common.saved')}</p>}
      <button type="submit" className={primaryButton} disabled={save.isPending}>
        {t('workingTime.save')}
      </button>
    </form>
  )
}

function Absences({ staffId }: { staffId: number }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [fromDay, setFromDay] = useState('')
  const [fromTime, setFromTime] = useState('00:00')
  const [toDay, setToDay] = useState('')
  const [toTime, setToTime] = useState('23:59')

  const absences = useQuery({
    queryKey: ['absences'],
    queryFn: () => api.get<AbsenceResponse[]>(`/api/absences?from=${today()}&to=${addDays(today(), 30)}`),
  })
  const refresh = () =>
    Promise.all(['absences', 'working-times', 'appointments'].map((key) => queryClient.invalidateQueries({ queryKey: [key] })))

  const add = useMutation({
    mutationFn: (body: CreateAbsenceRequest) => api.post<AbsenceResponse>('/api/absences', body),
    onSuccess: () => {
      setFromDay('')
      setToDay('')
      return refresh()
    },
  })
  const remove = useMutation({ mutationFn: (id: number) => api.delete(`/api/absences/${id}`), onSuccess: refresh })

  function submit(event: FormEvent) {
    event.preventDefault()
    add.mutate({ staffId, startsAt: toInstant(fromDay, fromTime), endsAt: toInstant(toDay, toTime) })
  }

  const own = absences.data?.filter((absence) => absence.staffId === staffId) ?? []
  return (
    <section className="space-y-4 border-t border-blush pt-8">
      <div>
        <h2 className="text-lg font-semibold">{t('workingTime.absences')}</h2>
        <p className="text-sm text-muted">{t('workingTime.absencesHint')}</p>
      </div>
      <FormError error={absences.error ?? remove.error} />
      {absences.isSuccess && own.length === 0 && <p className="text-muted">{t('workingTime.noAbsences')}</p>}
      {own.length > 0 && (
        <ul className="divide-y divide-blush rounded-xl border border-blush bg-white">
          {own.map((absence) => (
            <li key={absence.id} className="flex flex-wrap items-center justify-between gap-3 px-4 py-2">
              <span>
                {formatDateTime(absence.startsAt)} – {formatDateTime(absence.endsAt)}
              </span>
              <button
                type="button"
                className={secondaryButton}
                disabled={remove.isPending}
                onClick={() => remove.mutate(absence.id)}
              >
                {t('common.remove')}
              </button>
            </li>
          ))}
        </ul>
      )}
      <form onSubmit={submit} className="space-y-4">
        <div className="grid gap-4 sm:grid-cols-4">
          <Field
            label={t('workingTime.fromDay')}
            type="date"
            required
            value={fromDay}
            onChange={(event) => {
              setFromDay(event.target.value)
              if (!toDay || toDay < event.target.value) setToDay(event.target.value)
            }}
          />
          <Field
            label={t('workingTime.fromTime')}
            type="time"
            required
            value={fromTime}
            onChange={(event) => setFromTime(event.target.value)}
          />
          <Field
            label={t('workingTime.toDay')}
            type="date"
            required
            min={fromDay}
            value={toDay}
            onChange={(event) => setToDay(event.target.value)}
            error={fieldError(add.error, 'endsAt')}
          />
          <Field
            label={t('workingTime.toTime')}
            type="time"
            required
            value={toTime}
            onChange={(event) => setToTime(event.target.value)}
          />
        </div>
        <FormError error={add.error} />
        <button type="submit" className={secondaryButton} disabled={add.isPending}>
          {t('workingTime.addAbsence')}
        </button>
      </form>
    </section>
  )
}
