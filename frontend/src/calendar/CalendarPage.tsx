import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useSearchParams } from 'react-router'
import type { StaffResponse } from '../api/schema'
import { canBook } from '../auth'
import { useRooms } from '../catalog'
import { Choice, LoadError, Loading, PageTitle, primaryButton, secondaryButton } from '../components/ui'
import { addDays, dayOf, formatLongDay, formatShortDay, formatTime, mondayOf, today } from '../time'
import { AppointmentDialog } from './AppointmentDialog'
import { BookingDialog } from './BookingDialog'
import { useAppointments, useUnseenAppointments, useWorkingTimes } from './data'
import { Grid, type Column } from './Grid'
import { blocksOf, isInCalendar, workingSpans, type Grouping } from './layout'
import { StatusLabel } from './StatusLabel'

type View = 'day' | 'week'

export function CalendarPage({ me }: { me: StaffResponse }) {
  const { t } = useTranslation()
  // Kept in the address, so that a reload or "back" returns to the same place. It holds no personal data.
  const [params, setParams] = useSearchParams()
  const [booking, setBooking] = useState<{ day: string; staffId?: number }>()
  const [openId, setOpenId] = useState<number>()

  const view: View = params.get('view') === 'week' ? 'week' : 'day'
  const grouping: Grouping = params.get('by') === 'room' ? 'room' : 'staff'
  const day = /^\d{4}-\d{2}-\d{2}$/.test(params.get('day') ?? '') ? params.get('day')! : today()
  const from = view === 'day' ? day : mondayOf(day)
  const to = view === 'day' ? day : addDays(from, 6)

  const appointments = useAppointments(from, to)
  const workingTimes = useWorkingTimes(from, to)
  const rooms = useRooms()
  const unseen = useUnseenAppointments(me).data ?? []

  const change = (changed: Record<string, string>) =>
    setParams({ ...Object.fromEntries(params), ...changed }, { replace: true })
  const step = view === 'day' ? 1 : 7

  function content() {
    if (appointments.isPending || workingTimes.isPending || rooms.isPending) return <Loading />
    for (const query of [appointments, workingTimes, rooms]) {
      if (query.isError) return <LoadError error={query.error} retry={() => void query.refetch()} />
    }
    const booked = appointments.data ?? []
    const times = workingTimes.data ?? []

    // People and rooms that are no longer active still show while they have appointments.
    const lanes = new Map<number, string>()
    if (grouping === 'staff') {
      times.forEach((time) => lanes.set(time.staffId, time.staffName))
      booked.filter(isInCalendar).forEach((a) => lanes.set(a.staffId, a.staffName))
    } else {
      rooms.data?.filter((room) => room.active).forEach((room) => lanes.set(room.id, room.name))
      booked.filter(isInCalendar).forEach((a) => lanes.set(a.roomId, a.roomName))
    }
    if (lanes.size === 0) {
      return <p className="text-muted">{t(grouping === 'staff' ? 'calendar.nobody' : 'calendar.noRooms')}</p>
    }

    const column = (id: number, columnDay: string, title: string): Column => ({
      key: `${id}-${columnDay}`,
      title,
      day: columnDay,
      id,
      working: grouping === 'staff' ? workingSpans(times, columnDay, id) : null,
      blocks: blocksOf(booked, columnDay, grouping, id),
    })
    const wanted = Number(params.get('id'))
    const chosen = lanes.has(wanted) ? wanted : [...lanes.keys()][0]!
    const columns =
      view === 'day'
        ? [...lanes].map(([id, name]) => column(id, day, name))
        : Array.from({ length: 7 }, (_, index) => addDays(from, index)).map((d) => column(chosen, d, formatShortDay(d)))

    const ended = booked.filter((appointment) => !isInCalendar(appointment))
    return (
      <div className="space-y-4">
        {view === 'week' && (
          <select
            aria-label={t(grouping === 'staff' ? 'calendar.person' : 'calendar.room')}
            className="min-h-11 rounded-lg border border-muted/60 bg-white px-3"
            value={chosen}
            onChange={(event) => change({ id: event.target.value })}
          >
            {[...lanes].map(([id, name]) => (
              <option key={id} value={id}>
                {name}
              </option>
            ))}
          </select>
        )}
        <Grid
          columns={columns}
          openingTimes={columns.flatMap(({ day }) => times.flatMap((time) => workingSpans(times, day, time.staffId)))}
          grouping={grouping}
          onOpen={(appointment) => setOpenId(appointment.id)}
          onFree={
            canBook(me)
              ? (free) =>
                  setBooking({
                    day: free.day < today() ? today() : free.day,
                    staffId: grouping === 'staff' ? free.id : undefined,
                  })
              : undefined
          }
        />
        {ended.length > 0 && (
          <details>
            <summary className="flex min-h-11 cursor-pointer items-center font-medium text-muted">
              {t('calendar.ended')} ({ended.length})
            </summary>
            <ul className="divide-y divide-blush rounded-xl border border-blush bg-white">
              {ended.map((appointment) => (
                <li key={appointment.id} className="flex flex-wrap items-center gap-x-4 gap-y-1 px-4 py-2">
                  <span>
                    {view === 'week' && `${formatShortDay(dayOf(appointment.startsAt))} `}
                    {formatTime(appointment.startsAt)}
                  </span>
                  <span className="font-semibold">{appointment.clientName}</span>
                  <span>{appointment.treatmentName}</span>
                  <StatusLabel status={appointment.status} />
                </li>
              ))}
            </ul>
          </details>
        )}
      </div>
    )
  }

  const open = appointments.data?.find((appointment) => appointment.id === openId)
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <PageTitle>
          {view === 'day' ? formatLongDay(day) : `${formatShortDay(from)} – ${formatShortDay(to)}`}
        </PageTitle>
        {canBook(me) && (
          <button
            type="button"
            className={primaryButton}
            onClick={() => setBooking({ day: day < today() ? today() : day })}
          >
            {t('calendar.newAppointment')}
          </button>
        )}
      </div>
      <div className="flex flex-wrap items-center gap-3">
        <button
          type="button"
          className={secondaryButton}
          aria-label={t('calendar.previous')}
          onClick={() => change({ day: addDays(day, -step) })}
        >
          ‹
        </button>
        <button type="button" className={secondaryButton} onClick={() => change({ day: today() })}>
          {t('calendar.today')}
        </button>
        <button
          type="button"
          className={secondaryButton}
          aria-label={t('calendar.next')}
          onClick={() => change({ day: addDays(day, step) })}
        >
          ›
        </button>
        <input
          type="date"
          aria-label={t('calendar.date')}
          className="min-h-11 rounded-lg border border-muted/60 bg-white px-3"
          value={day}
          onChange={(event) => event.target.value && change({ day: event.target.value })}
        />
        <Choice<View>
          label={t('calendar.view')}
          value={view}
          onChange={(value) => change({ view: value })}
          options={[
            { value: 'day', label: t('calendar.day') },
            { value: 'week', label: t('calendar.week') },
          ]}
        />
        <Choice<Grouping>
          label={t('calendar.grouping')}
          value={grouping}
          onChange={(value) => change({ by: value, id: '' })}
          options={[
            { value: 'staff', label: t('calendar.byStaff') },
            { value: 'room', label: t('calendar.byRoom') },
          ]}
        />
      </div>
      {unseen.length > 0 && (
        <details className="rounded-xl border border-amber-600 bg-amber-100 text-amber-950">
          <summary className="flex min-h-11 cursor-pointer items-center px-4 font-semibold">
            {t('calendar.unseen', { count: unseen.length })}
          </summary>
          <ul className="divide-y divide-amber-600/40 border-t border-amber-600/40">
            {unseen.map((appointment) => (
              <li key={appointment.id}>
                <button
                  type="button"
                  className="flex min-h-11 w-full flex-wrap items-center gap-x-4 px-4 py-2 text-left hover:bg-amber-200/60"
                  onClick={() => {
                    change({ day: dayOf(appointment.startsAt) })
                    setOpenId(appointment.id)
                  }}
                >
                  <span>
                    {formatShortDay(dayOf(appointment.startsAt))} {formatTime(appointment.startsAt)}
                  </span>
                  <span className="font-semibold">{appointment.clientName}</span>
                  <span>{appointment.treatmentName}</span>
                </button>
              </li>
            ))}
          </ul>
        </details>
      )}
      {content()}
      {booking && <BookingDialog {...booking} onClose={() => setBooking(undefined)} />}
      {open && <AppointmentDialog key={open.id} appointment={open} me={me} onClose={() => setOpenId(undefined)} />}
    </div>
  )
}
