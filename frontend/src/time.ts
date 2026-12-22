/*
 * The clinic's clock, whatever the time zone of the device.
 * A day is a "YYYY-MM-DD" string; an instant is an ISO string in UTC, as the API sends it.
 */
const ZONE = 'Europe/Belgrade'
const LOCALE = 'sr-Latn-RS'

const partsFormat = new Intl.DateTimeFormat('en-CA', {
  timeZone: ZONE,
  hourCycle: 'h23',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
})

function parts(instant: Date) {
  const found: Record<string, string> = {}
  for (const { type, value } of partsFormat.formatToParts(instant)) found[type] = value
  return { day: `${found.year}-${found.month}-${found.day}`, minutes: Number(found.hour) * 60 + Number(found.minute) }
}

export function today(): string {
  return parts(new Date()).day
}

export function dayOf(instant: string): string {
  return parts(new Date(instant)).day
}

/** Minutes since midnight. */
export function minutesOf(instant: string): number {
  return parts(new Date(instant)).minutes
}

/** The instant at which the clinic's clock shows this day and "HH:MM" time. */
export function toInstant(day: string, time: string): string {
  const wanted = Date.parse(`${day}T${time}:00Z`)
  let instant = wanted
  // The first pass uses the offset of a slightly wrong moment; the second corrects that near clock changes.
  for (let pass = 0; pass < 2; pass++) {
    const shown = parts(new Date(instant))
    instant += wanted - (Date.parse(`${shown.day}T00:00:00Z`) + shown.minutes * 60_000)
  }
  return new Date(instant).toISOString()
}

export function addDays(day: string, count: number): string {
  const date = new Date(`${day}T00:00:00Z`)
  date.setUTCDate(date.getUTCDate() + count)
  return date.toISOString().slice(0, 10)
}

export function mondayOf(day: string): string {
  const weekday = new Date(`${day}T00:00:00Z`).getUTCDay()
  return addDays(day, -((weekday + 6) % 7))
}

const timeFormat = new Intl.DateTimeFormat(LOCALE, { timeZone: ZONE, hour: '2-digit', minute: '2-digit' })
const dateTimeFormat = new Intl.DateTimeFormat(LOCALE, { timeZone: ZONE, dateStyle: 'medium', timeStyle: 'short' })
const longDayFormat = new Intl.DateTimeFormat(LOCALE, { timeZone: 'UTC', weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' })
const shortDayFormat = new Intl.DateTimeFormat(LOCALE, { timeZone: 'UTC', weekday: 'short', day: 'numeric', month: 'numeric' })

export const formatTime = (instant: string) => timeFormat.format(new Date(instant))
export const formatDateTime = (instant: string) => dateTimeFormat.format(new Date(instant))
export const formatLongDay = (day: string) => longDayFormat.format(new Date(`${day}T00:00:00Z`))
export const formatShortDay = (day: string) => shortDayFormat.format(new Date(`${day}T00:00:00Z`))

/** Days as visitors read them, in one of the languages of the website. Each takes a day; a month, any day of it. */
export function dayFormats(locale: string) {
  const format = (options: Intl.DateTimeFormatOptions) => {
    const formatter = new Intl.DateTimeFormat(locale, { ...options, timeZone: 'UTC' })
    return (day: string) => formatter.format(new Date(`${day}T00:00:00Z`))
  }
  return {
    longDay: format({ weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' }),
    month: format({ month: 'long', year: 'numeric' }),
    weekday: format({ weekday: 'short' }),
  }
}
