import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import type { Analytics } from '../api/schema'
import { Choice, Select } from '../components/ui'
import { formatLongDay, formatShortDay } from '../time'
import { byDay, scaleFor, SOURCES, STEPS, totalOf, type DayTotal, type Source, type Step } from './data'

/** One number per day, for all visits or for those from one source. */
export function VisitsChart({ analytics }: { analytics: Analytics }) {
  const { t } = useTranslation()
  const [step, setStep] = useState<Step>('VISIT')
  const [source, setSource] = useState<Source | 'ALL'>('ALL')
  const only = source === 'ALL' ? undefined : source
  const total = totalOf(analytics.visits, step, only)
  const days = byDay(analytics, step, only)

  return (
    <div className="space-y-5">
      <Choice
        label={t('analytics.source')}
        value={source}
        onChange={setSource}
        options={(['ALL', ...SOURCES] as const).map((value) => ({ value, label: t(`analytics.sources.${value}`) }))}
      />
      <div className="flex flex-wrap items-end justify-between gap-4">
        <p>
          <span className="block text-muted">{t(`analytics.step.${step}`)}</span>
          <span className="text-4xl font-semibold">{total}</span>
        </p>
        <Select label={t('analytics.number')} value={step} onChange={(event) => setStep(event.target.value as Step)}>
          {STEPS.map((value) => (
            <option key={value} value={value}>
              {t(`analytics.step.${value}`)}
            </option>
          ))}
        </Select>
      </div>
      {total === 0 ? (
        <p>{t('analytics.nothing')}</p>
      ) : (
        <>
          <Columns days={days} />
          <Table days={days} name={t(`analytics.step.${step}`)} />
        </>
      )}
    </div>
  )
}

/** The exact number of a day appears on hover, touch or focus. */
function Columns({ days }: { days: DayTotal[] }) {
  const [shownDay, setShownDay] = useState<string>()
  const shown = days.find((each) => each.day === shownDay)
  const top = scaleFor(days)
  const labelled = [0, Math.floor((days.length - 1) / 2), days.length - 1]
  const describe = (each: DayTotal) => `${formatLongDay(each.day)}: ${each.count}`

  return (
    <div>
      <p className="mb-3 min-h-6 text-right text-sm font-medium">{shown && describe(shown)}</p>
      <div className="flex gap-3">
        <div aria-hidden className="flex h-52 w-8 flex-col justify-between text-right text-xs text-muted tabular-nums">
          {[top, top / 2, 0].map((value) => (
            <span key={value} className="-my-2">
              {value}
            </span>
          ))}
        </div>
        <div className="min-w-0 flex-1">
          <div className="relative h-52">
            <div aria-hidden className="absolute inset-0 flex flex-col justify-between">
              <div className="border-t border-blush" />
              <div className="border-t border-blush" />
              <div className="border-t border-muted/40" />
            </div>
            <div className="absolute inset-0 flex" onMouseLeave={() => setShownDay(undefined)}>
              {days.map((each) => (
                <button
                  key={each.day}
                  type="button"
                  aria-label={describe(each)}
                  className="flex h-full min-w-0 flex-1 items-end justify-center px-px hover:bg-blush/50 focus-visible:bg-blush/50"
                  onMouseEnter={() => setShownDay(each.day)}
                  onFocus={() => setShownDay(each.day)}
                  onClick={() => setShownDay(each.day)}
                >
                  <span className="w-full max-w-6 rounded-t bg-chart" style={{ height: `${(each.count / top) * 100}%` }} />
                </button>
              ))}
            </div>
          </div>
          <div aria-hidden className="mt-2 flex justify-between text-xs text-muted">
            {labelled.map((index) => (
              <span key={index}>{formatShortDay(days[index]!.day)}</span>
            ))}
          </div>
        </div>
      </div>
    </div>
  )
}

function Table({ days, name }: { days: DayTotal[]; name: string }) {
  const { t } = useTranslation()
  return (
    <details>
      <summary className="flex min-h-11 cursor-pointer items-center font-medium text-primary underline">
        {t('analytics.table')}
      </summary>
      <div className="max-h-80 overflow-auto">
        <table className="w-full text-left">
          <thead className="border-b border-blush text-sm text-muted">
            <tr>
              <th className="px-4 py-2 font-medium">{t('analytics.day')}</th>
              <th className="px-4 py-2 text-right font-medium">{name}</th>
            </tr>
          </thead>
          <tbody>
            {[...days].reverse().map((each) => (
              <tr key={each.day} className="border-b border-blush last:border-0">
                <td className="px-4 py-2">{formatLongDay(each.day)}</td>
                <td className="px-4 py-2 text-right tabular-nums">{each.count}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </details>
  )
}
