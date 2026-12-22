import { useEffect, useState, type MouseEvent } from 'react'
import { useTranslation } from 'react-i18next'
import type { AppointmentResponse } from '../api/schema'
import { dayOf, formatTime, minutesOf } from '../time'
import { hoursFor, type Block, type Grouping, type Span } from './layout'
import { STATUS_STYLE } from './StatusLabel'

/** 25 minutes make a 45 px touch target. */
const PX_PER_MINUTE = 1.8
const THREE_LINES_PX = 66

export interface Column {
  key: string
  title: string
  day: string
  id: number
  /** Null when the column has no working time of its own, as rooms do not. */
  working: Span[] | null
  blocks: Block[]
}

interface GridProps {
  columns: Column[]
  /** Hours to show even when no column needs them. */
  openingTimes: Span[]
  grouping: Grouping
  onOpen: (appointment: AppointmentResponse) => void
  /** Called for a click on free time; left out for people who cannot book. */
  onFree?: (column: Column) => void
}

export function Grid({ columns, openingTimes, grouping, onOpen, onFree }: GridProps) {
  const now = useNow()
  const hours = hoursFor([
    ...openingTimes,
    ...columns.flatMap((column) => column.blocks.map((block) => ({ start: block.start, end: block.blockedEnd }))),
  ])
  const height = (hours.end - hours.start) * PX_PER_MINUTE
  const top = (minutes: number) => (minutes - hours.start) * PX_PER_MINUTE
  const marks = Array.from({ length: (hours.end - hours.start) / 60 }, (_, index) => hours.start + index * 60)

  return (
    <div className="max-h-[calc(100dvh-13rem)] min-h-96 overflow-auto rounded-xl border border-blush bg-white">
      <div className="flex min-w-max">
        <div className="sticky left-0 z-20 w-14 shrink-0 bg-white">
          <div className="sticky top-0 z-10 h-12 border-b border-blush bg-white" />
          <div className="relative" style={{ height }}>
            {marks.map((mark) => (
              <span key={mark} className="absolute right-2 text-sm text-muted" style={{ top: top(mark) }}>
                {String(mark / 60).padStart(2, '0')}:00
              </span>
            ))}
          </div>
        </div>
        {columns.map((column) => (
          <section key={column.key} aria-label={column.title} className="min-w-44 flex-1 border-l border-blush">
            <h2 className="sticky top-0 z-10 flex h-12 items-center border-b border-blush bg-white px-3 font-semibold">
              <span className="truncate">{column.title}</span>
            </h2>
            <div
              className={`relative ${column.working ? 'bg-stone-100' : 'bg-white'} ${onFree ? 'cursor-pointer' : ''}`}
              style={{ height }}
              onClick={(event: MouseEvent) => {
                if (event.target === event.currentTarget || (event.target as HTMLElement).dataset.free) onFree?.(column)
              }}
            >
              {column.working?.map((span) => (
                <div
                  key={span.start}
                  data-free
                  className="absolute inset-x-0 bg-white"
                  style={{ top: top(span.start), height: (span.end - span.start) * PX_PER_MINUTE }}
                />
              ))}
              {marks.map((mark) => (
                <div
                  key={mark}
                  className="pointer-events-none absolute inset-x-0 border-t border-blush"
                  style={{ top: top(mark) }}
                />
              ))}
              {column.blocks.map((block) => (
                <AppointmentBlock
                  key={block.appointment.id}
                  block={block}
                  grouping={grouping}
                  top={top(block.start)}
                  onOpen={() => onOpen(block.appointment)}
                />
              ))}
              {column.day === dayOf(now) && minutesOf(now) >= hours.start && minutesOf(now) <= hours.end && (
                <div
                  className="pointer-events-none absolute inset-x-0 border-t-2 border-primary"
                  style={{ top: top(minutesOf(now)) }}
                />
              )}
            </div>
          </section>
        ))}
      </div>
    </div>
  )
}

function AppointmentBlock(props: { block: Block; grouping: Grouping; top: number; onOpen: () => void }) {
  const { t } = useTranslation()
  const { appointment, start, end, blockedEnd } = props.block
  const visitHeight = (end - start) * PX_PER_MINUTE
  return (
    <button
      type="button"
      onClick={props.onOpen}
      className="absolute inset-x-1 flex flex-col overflow-hidden rounded-md bg-[repeating-linear-gradient(135deg,var(--color-stone-300)_0_2px,var(--color-stone-100)_2px_7px)] text-left"
      style={{ top: props.top, height: Math.max(blockedEnd - start, 1) * PX_PER_MINUTE }}
    >
      <span
        className={`w-full shrink-0 overflow-hidden rounded-md border border-l-4 px-2 py-0.5 text-sm leading-5 ${STATUS_STYLE[appointment.status]}`}
        style={{ height: visitHeight }}
      >
        <span className="block truncate font-semibold">
          {formatTime(appointment.startsAt)} {appointment.clientName}
        </span>
        <span className="block truncate">
          {appointment.unseen && <strong>{t(`clientActions.${appointment.clientAction ?? 'BOOKED'}`)} · </strong>}
          {t(`appointmentStatus.${appointment.status}`)}, {appointment.treatmentName}
        </span>
        {visitHeight >= THREE_LINES_PX && (
          <span className="block truncate">
            {props.grouping === 'staff' ? appointment.roomName : appointment.staffName}
          </span>
        )}
      </span>
    </button>
  )
}

/** The current time as an instant, renewed every minute. */
function useNow(): string {
  const [now, setNow] = useState(() => new Date().toISOString())
  useEffect(() => {
    const timer = setInterval(() => setNow(new Date().toISOString()), 60_000)
    return () => clearInterval(timer)
  }, [])
  return now
}
