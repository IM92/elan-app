import { useQuery } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { Link, Navigate, useLocation } from 'react-router'
import type { FreeSlot, TreatmentInfo, WebsiteBooked, WebsiteInfo } from '../api/schema'
import { formatTime, today } from '../time'
import { BookingDetails, NOBODY, Summary } from './BookingDetails'
import { treatmentName, useHome } from './language'
import { container, gutter, note, onDark, outlineButton, pickButton, Problem, TreatmentSelect, whiteButton, wineButton } from './parts'
import { NavLinks, SiteFrame, useSiteChat } from './SiteFrame'
import { addMonths, calendarDays, firstVisitFor, lastDayOf, monthOf, slotsByDay, type DaySlots } from './slots'
import { useVisit } from './visits'

/** This month and the next two. */
const MONTHS_AHEAD = 2
/** What the page's fixed header covers. */
const HEADER_PX = 80

/** The clinic's calendar for visitors. Until the clinic opens only a demo has it; everybody else gets the waitlist. */
export function BookingPage() {
  const { t, api, homeLink } = useHome()
  const chat = useSiteChat()
  const site = useQuery({
    queryKey: ['website', 'info'],
    queryFn: () => api.get<WebsiteInfo>('/api/public/website'),
  })

  useVisit()
  // Coming from the middle of the home page, the browser would stay as far down.
  useEffect(() => {
    window.scrollTo(0, 0)
  }, [])

  if (site.data && !site.data.bookingOpen && !site.data.bookingPreview) return <Navigate {...homeLink('zakazi')} replace />
  return (
    <SiteFrame
      chat={chat}
      contactTitle={t.after.contactTitle}
      action={
        <Link {...homeLink(site.data?.bookingPreview ? 'zakazi' : 'cene')} className={`${whiteButton} whitespace-nowrap`}>
          {site.data?.bookingPreview ? t.preview.waitlist : t.nav.prices}
        </Link>
      }
    >
      <section aria-label={t.booking.title} className={`bg-wine text-white ${gutter} ${onDark}`}>
        <nav aria-label={t.nav.main} className="flex flex-wrap justify-center gap-x-3.5 lg:hidden">
          <NavLinks />
        </nav>
        <div className={`${container} space-y-3 pt-4 pb-8 md:pt-8`}>
          <h1 className="font-home text-[clamp(38px,5vw,60px)] leading-[1.08]">{t.booking.title}</h1>
          <p className="text-xl">{t.after.intro}</p>
        </div>
      </section>
      <div aria-hidden className="home-awning" />

      <div className={`${gutter} pt-8 pb-[clamp(56px,8vw,104px)] md:pt-10`}>
        <div className={container}>
          {site.isPending && <p role="status">{t.loading}</p>}
          {site.isError && (
            <div className="space-y-4">
              <Problem error={site.error} />
              <button type="button" className={outlineButton} onClick={() => void site.refetch()}>
                {t.retry}
              </button>
            </div>
          )}
          {site.data && <Booking treatments={site.data.treatments} onChat={chat.show} />}
        </div>
      </div>
    </SiteFrame>
  )
}

function Booking({ treatments, onChat }: { treatments: TreatmentInfo[]; onChat: () => void }) {
  const { t } = useHome()
  const wanted = (useLocation().state as { treatmentId?: number } | null)?.treatmentId
  const [chosenId, setChosenId] = useState(wanted)
  const [returning, setReturning] = useState(false)
  const chosen =
    treatments.find((treatment) => treatment.id === chosenId) ??
    treatments.find((treatment) => treatment.consultation) ??
    treatments[0]
  if (!chosen) return <p className={note}>{t.noTreatments}</p>
  const visit = firstVisitFor(chosen, treatments)

  return (
    <div className="space-y-6">
      <div className="grid gap-x-10 gap-y-4 md:grid-cols-2">
        <TreatmentSelect label={t.booking.treatment} treatments={treatments} value={chosen.id} onChange={setChosenId} />
        <div role="group" aria-label={t.booking.visited}>
          <p className="mb-1.5 font-semibold">{t.booking.visited}</p>
          <div className="grid grid-cols-2 gap-2">
            <button type="button" className={`${pickButton} min-h-13`} aria-pressed={!returning} onClick={() => setReturning(false)}>
              {t.booking.first}
            </button>
            <button type="button" className={`${pickButton} min-h-13`} aria-pressed={returning} onClick={() => setReturning(true)}>
              {t.booking.returning}
            </button>
          </div>
        </div>
      </div>
      {returning || !visit ? (
        <div className="max-w-xl space-y-4">
          <p className={note}>{t.booking.returningNote}</p>
          <button type="button" className={wineButton} onClick={onChat}>
            {t.intro.question}
          </button>
        </div>
      ) : (
        <>
          {visit !== chosen && <p className={note}>{t.booking.consultFirst}</p>}
          <SlotCalendar key={visit.id} treatment={visit} />
        </>
      )}
    </div>
  )
}

/**
 * The month stays in place through the whole booking. Only what is beside it (on a phone, below it) changes: the times
 * of the chosen day, then the visitor's details, then the confirmation.
 */
function SlotCalendar({ treatment }: { treatment: TreatmentInfo }) {
  const { language, t, api } = useHome()
  const from = today()
  const [month, setMonth] = useState(monthOf(from))
  const [day, setDay] = useState<string>()
  const [picked, setPicked] = useState<FreeSlot>()
  const [booked, setBooked] = useState<WebsiteBooked>()
  const [contact, setContact] = useState(NOBODY)
  const panel = useRef<HTMLDivElement>(null)

  const first = month === monthOf(from) ? from : `${month}-01`
  const slots = useQuery({
    queryKey: ['website', 'slots', treatment.id, first],
    queryFn: () =>
      api.get<FreeSlot[]>(
        `/api/public/website/slots?treatmentId=${treatment.id}&from=${first}&to=${lastDayOf(month)}`,
      ),
  })
  const days = slotsByDay(slots.data ?? [])
  const shown = days.find((each) => each.day === day) ?? days[0]

  const step = booked ? 'done' : picked ? 'details' : 'slots'
  const shownStep = useRef(step)
  useEffect(() => {
    if (shownStep.current === step) return
    shownStep.current = step
    bringIntoView(panel.current, 'start')
  }, [step])

  function backToSlots() {
    setPicked(undefined)
    setBooked(undefined)
  }

  function showMonth(next: string) {
    setMonth(next)
    setDay(undefined)
    backToSlots()
  }

  function showDay(next: string) {
    setDay(next)
    backToSlots()
    bringIntoView(panel.current, 'nearest')
  }

  return (
    <div className="grid items-start gap-x-10 gap-y-6 md:grid-cols-[1.25fr_1fr]">
      <Month
        month={month}
        days={days}
        chosen={shown?.day}
        previous={month > monthOf(from) ? () => showMonth(addMonths(month, -1)) : undefined}
        next={month < addMonths(monthOf(from), MONTHS_AHEAD) ? () => showMonth(addMonths(month, 1)) : undefined}
        onDay={showDay}
      />
      <div ref={panel} className="min-w-0 scroll-mt-24 scroll-mb-4 rounded-[32px] border-[1.5px] border-black p-5 md:min-h-[500px] lg:p-8">
        {booked ? (
          <div role="status" className="space-y-4">
            <h2 className="font-home text-[30px] leading-tight">{t.booking.doneTitle}</h2>
            <Summary name={treatmentName(treatment, language)} staffName={booked.staffName} startsAt={booked.startsAt} />
            <p>{t.booking.done}</p>
            <button type="button" className={`${outlineButton} w-full`} onClick={backToSlots}>
              {t.booking.another}
            </button>
          </div>
        ) : picked ? (
          <BookingDetails
            treatment={treatment}
            slot={picked}
            contact={contact}
            onContact={setContact}
            onBack={backToSlots}
            onBooked={(done) => {
              setBooked(done)
              // The code is used up.
              setContact({ ...contact, code: '', sent: undefined })
            }}
          />
        ) : slots.isPending ? (
          <p role="status">{t.loading}</p>
        ) : slots.isError ? (
          <div className="space-y-4">
            <Problem error={slots.error} />
            <button type="button" className={outlineButton} onClick={() => void slots.refetch()}>
              {t.retry}
            </button>
          </div>
        ) : shown ? (
          <Times day={shown} onPick={setPicked} />
        ) : (
          <p role="status">{t.booking.none}</p>
        )}
      </div>
    </div>
  )
}

/** On a phone the panel is below the calendar. On a wide screen it is beside it, and the page must not move. */
function bringIntoView(panel: HTMLElement | null, block: 'start' | 'nearest') {
  const top = panel?.getBoundingClientRect().top ?? HEADER_PX
  if (top < HEADER_PX || top > window.innerHeight * 0.6) panel?.scrollIntoView({ block })
}

function Month(props: {
  month: string
  days: DaySlots[]
  chosen?: string
  previous?: () => void
  next?: () => void
  onDay: (day: string) => void
}) {
  const { t, dates } = useHome()
  const free = new Map(props.days.map(({ day, slots }) => [day, slots.length]))
  const shown = calendarDays(props.month)
  return (
    <div role="group" aria-label={t.booking.day} className="min-w-0">
      <div className="mb-3 flex items-center justify-between gap-3">
        <h2 aria-live="polite" className="font-home text-[30px] leading-tight first-letter:uppercase">
          {dates.month(`${props.month}-01`)}
        </h2>
        <div className="flex gap-2">
          <MonthButton label={t.booking.previousMonth} path="M15 5l-7 7 7 7" onClick={props.previous} />
          <MonthButton label={t.booking.nextMonth} path="M9 5l7 7-7 7" onClick={props.next} />
        </div>
      </div>
      <div className="grid grid-cols-7 gap-1 md:gap-1.5">
        {shown.slice(0, 7).map((day) => (
          <span key={day} aria-hidden className="py-1 text-center text-[15px]">
            {dates.weekday(day)}
          </span>
        ))}
        {shown.map((day) => {
          const count = free.get(day)
          const number = Number(day.slice(8))
          if (monthOf(day) !== props.month) return <span key={day} className="min-h-14" />
          if (!count) {
            return (
              <span key={day} className="flex min-h-14 items-start justify-center pt-2.5 text-lg leading-tight text-black/60">
                {number}
              </span>
            )
          }
          return (
            <button
              key={day}
              type="button"
              aria-pressed={day === props.chosen}
              aria-label={`${dates.longDay(day)} ${t.booking.freeTimes}: ${count}`}
              className={`${pickButton} flex min-h-14 flex-col items-center justify-center rounded-2xl! text-lg leading-tight font-semibold`}
              onClick={() => props.onDay(day)}
            >
              {number}
              <span className="text-[13px] font-normal">{count}</span>
            </button>
          )
        })}
      </div>
      <p className="mt-3 text-[15px]">{t.booking.legend}</p>
    </div>
  )
}

function MonthButton({ label, path, onClick }: { label: string; path: string; onClick?: () => void }) {
  return (
    <button
      type="button"
      aria-label={label}
      disabled={!onClick}
      onClick={onClick}
      className="flex size-12 items-center justify-center rounded-full border-[1.5px] border-black enabled:hover:bg-black enabled:hover:text-white disabled:opacity-30"
    >
      <svg aria-hidden viewBox="0 0 24 24" className="size-5 fill-none stroke-current stroke-2" strokeLinecap="round" strokeLinejoin="round">
        <path d={path} />
      </svg>
    </button>
  )
}

function Times({ day, onPick }: { day: DaySlots; onPick: (slot: FreeSlot) => void }) {
  const { dates } = useHome()
  return (
    <div role="group" aria-label={dates.longDay(day.day)}>
      <h2 className="mb-4 font-home text-[26px] leading-tight first-letter:uppercase">{dates.longDay(day.day)}</h2>
      <div className="grid grid-cols-3 gap-2 md:max-h-[380px] md:overflow-y-auto">
        {day.slots.map((slot) => (
          <button
            key={slot.startsAt}
            type="button"
            className="min-h-12 rounded-full border-[1.5px] border-wine bg-white font-semibold text-wine hover:bg-wine hover:text-white"
            onClick={() => onPick(slot)}
          >
            {formatTime(slot.startsAt)}
          </button>
        ))}
      </div>
    </div>
  )
}
