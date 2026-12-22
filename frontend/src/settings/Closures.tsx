import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../api/client'
import type { ClosureResponse, CreateClosureRequest } from '../api/schema'
import { ImpossibleNotice } from '../calendar/Attention'
import { Field, fieldError, FormError, LoadError, Loading, primaryButton, secondaryButton } from '../components/ui'
import { formatLongDay } from '../time'

export function Closures() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [firstDay, setFirstDay] = useState('')
  const [lastDay, setLastDay] = useState('')
  const [reason, setReason] = useState('')

  const closures = useQuery({ queryKey: ['closures'], queryFn: () => api.get<ClosureResponse[]>('/api/closures') })
  const refresh = () =>
    Promise.all(['closures', 'working-times', 'appointments'].map((key) => queryClient.invalidateQueries({ queryKey: [key] })))

  const add = useMutation({
    mutationFn: (body: CreateClosureRequest) => api.post<ClosureResponse>('/api/closures', body),
    onSuccess: () => {
      setFirstDay('')
      setLastDay('')
      setReason('')
      return refresh()
    },
  })
  const remove = useMutation({ mutationFn: (id: number) => api.delete(`/api/closures/${id}`), onSuccess: refresh })

  function submit(event: FormEvent) {
    event.preventDefault()
    add.mutate({ firstDay, lastDay, reason })
  }

  if (closures.isPending) return <Loading />
  if (closures.isError) return <LoadError error={closures.error} retry={() => void closures.refetch()} />
  return (
    <div className="max-w-2xl space-y-6">
      {closures.data.length === 0 ? (
        <p className="text-muted">{t('settings.empty')}</p>
      ) : (
        <ul className="divide-y divide-blush rounded-xl border border-blush bg-white">
          {closures.data.map((closure) => (
            <li key={closure.id} className="flex flex-wrap items-center justify-between gap-3 px-4 py-2">
              <span>
                <span className="font-semibold">{closure.reason}</span>
                <br />
                {formatLongDay(closure.firstDay)}
                {closure.lastDay !== closure.firstDay && ` – ${formatLongDay(closure.lastDay)}`}
              </span>
              <button
                type="button"
                className={secondaryButton}
                disabled={remove.isPending}
                onClick={() => remove.mutate(closure.id)}
              >
                {t('common.remove')}
              </button>
            </li>
          ))}
        </ul>
      )}
      <FormError error={remove.error} />
      <ImpossibleNotice />
      <form onSubmit={submit} className="space-y-5">
        <h2 className="text-lg font-semibold">{t('settings.addClosure')}</h2>
        <div className="grid gap-5 sm:grid-cols-2">
          <Field
            label={t('settings.firstDay')}
            type="date"
            required
            value={firstDay}
            onChange={(event) => {
              setFirstDay(event.target.value)
              if (!lastDay || lastDay < event.target.value) setLastDay(event.target.value)
            }}
          />
          <Field
            label={t('settings.lastDay')}
            type="date"
            required
            min={firstDay}
            value={lastDay}
            onChange={(event) => setLastDay(event.target.value)}
            error={fieldError(add.error, 'lastDay')}
          />
        </div>
        <Field
          label={t('settings.reason')}
          required
          maxLength={200}
          value={reason}
          onChange={(event) => setReason(event.target.value)}
        />
        <p className="text-sm text-muted">{t('workingTime.bookedListed')}</p>
        <FormError error={add.error} />
        <button type="submit" className={primaryButton} disabled={add.isPending}>
          {t('common.add')}
        </button>
      </form>
    </div>
  )
}
