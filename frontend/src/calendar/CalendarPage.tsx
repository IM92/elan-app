import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useSearchParams } from 'react-router'
import type { AppointmentResponse, StaffResponse } from '../api/schema'
import { canBook } from '../auth'
import { useRooms } from '../catalog'
import { Choice, LoadError, Loading, PageTitle, primaryButton, secondaryButton } from '../components/ui'
import { addDays, dayOf, formatLongDay, formatShortDay, formatTime, mondayOf, today } from '../time'
import { AppointmentDialog } from './AppointmentDialog'
import { Attention } from './Attention'
import { BookingDialog } from './BookingDialog'
import { useAppointments, useWorkingTimes } from './data'
import { DayLists } from './DayLists'
import { Grid, type Column } from './Grid'
import { blocksOf, isInCalendar, listOf, workingSpans, type Grouping } from './layout'
import { StatusLabel } from './StatusLabel'

type View = 'day' | 'week'
/** The signed-in person's own appointments, or everybody's by person or by room. */
type Shown = 'mine' | Grouping

export function CalendarPage({ me }: { me: StaffResponse }) {
  const { t } = useTranslation()
  // Kept in the address, so that a reload or "back" returns to the same place. It holds no personal data.
  const [params, setParams] = useSearchParams()
  const [booking, setBooking] = useState<{ day: string; staffId?: number }>()
  const [opened, setOpened] = useState<AppointmentResponse>()

  const view: View = params.get('view') === 'week' ? 'week' : 'day'
  const treats = me.roles.includes('DOCTOR') || me.roles.includes('NURSE')
  const shown = (['mine', 'staff', 'room'] as const).find((value) => value === params.get('by')) ?? (canBook(me) ? 'staff' : 'mine')
  const grouping: Grouping = shown === 'room' ? 'room' : 'staff'
  const day = /^\d{4}-\d{2}-\d{2}$/.test(params.get('day') ?? '') ? params.get('day')! : today()
  const from = view === 'day' ? day : mondayOf(day)
  const to = view === 'day' ? day : addDays(from, 6)

  const appointments = useAppointments(from, to)
  const workingTimes = useWorkingTimes(from, to)
  const rooms = useRooms()

  const change = (changed: Record<string, string>) =>
    setParams({ ...Object.fromEntries(params), ...changed }, { replace: true })
  const step = view === 'day' ? 1 : 7

  function content() {
    if (appointments.isPending || workingTimes.isPending || rooms.isPending) return <Loading />
    for (const query of [appointments, workingTimes, rooms]) {
      if (query.isError) return <LoadError error={query.error} retry={() => void query.refetch()} />
    }
    const isShown = ({ staffId }: { staffId: number }) => shown !== 'mine' || staffId === me.id
    const booked = (appointments.data ?? []).filter(isShown)
    const times = (workingTimes.data ?? []).filter(isShown)

    // People and rooms that are no longer active still show while they have appointments.
    const lanes = new Map<number, string>()
    if (shown === 'mine') lanes.set(me.id, `${me.firstName} ${me.lastName}`)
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
    // In a week everybody is shown together until one person or room is chosen.
    const chosen = shown === 'mine' ? me.id : lanes.has(wanted) ? wanted : undefined
    const days = Array.from({ length: view === 'day' ? 1 : 7 }, (_, index) => addDays(from, index))
    const columns =
      view === 'day'
        ? [...lanes].map(([id, name]) => column(id, day, name))
        : chosen === undefined
          ? []
          : days.map((d) => column(chosen, d, formatShortDay(d)))
    const lists = (
      <DayLists
        days={days.map((d) => listOf(booked, times, d))}
        own={shown === 'mine'}
        onOpen={setOpened}
        onDay={view === 'week' ? (d) => change({ view: 'day', day: d }) : undefined}
      />
    )

    const ended = booked.filter((appointment) => !isInCalendar(appointment))
    return (
      <div className="space-y-4">
        {view === 'week' && shown !== 'mine' && (
          <select
            aria-label={t(grouping === 'staff' ? 'calendar.person' : 'calendar.room')}
            className="min-h-11 rounded-lg border border-muted/60 bg-white px-3"
            value={chosen ?? ''}
            onChange={(event) => change({ id: event.target.value })}
          >
            <option value="">{t('calendar.everyone')}</option>
            {[...lanes].map(([id, name]) => (
              <option key={id} value={id}>
                {name}
              </option>
            ))}
          </select>
        )}
        {/* On a phone one's own appointments are a plain list, which needs no scrolling sideways. */}
        {(shown === 'mine' || columns.length === 0) && (
          <div className={columns.length > 0 ? 'md:hidden' : undefined}>{lists}</div>
        )}
        {columns.length > 0 && (
          <div className={shown === 'mine' ? 'max-md:hidden' : undefined}>
            <Grid
              columns={columns}
              openingTimes={columns.flatMap(({ day }) => times.flatMap((time) => workingSpans(times, day, time.staffId)))}
              grouping={grouping}
              onOpen={setOpened}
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
          </div>
        )}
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

  // It stays open after a move to a day that is not shown.
  const open = opened && (appointments.data?.find((appointment) => appointment.id === opened.id) ?? opened)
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
      <div className="flex flex-wrap items-center gap-2 md:gap-3">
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
        <Choice<Shown>
          label={t('calendar.grouping')}
          value={shown}
          onChange={(value) => change({ by: value, id: '' })}
          options={[
            ...(treats ? [{ value: 'mine' as const, label: t('calendar.mine') }] : []),
            { value: 'staff', label: t('calendar.byStaff') },
            { value: 'room', label: t('calendar.byRoom') },
          ]}
        />
      </div>
      <Attention
        me={me}
        onOpen={(appointment) => {
          change({ day: dayOf(appointment.startsAt) })
          setOpened(appointment)
        }}
      />
      {content()}
      {booking && <BookingDialog {...booking} onClose={() => setBooking(undefined)} />}
      {open && <AppointmentDialog key={open.id} appointment={open} me={me} onClose={() => setOpened(undefined)} />}
    </div>
  )
}
