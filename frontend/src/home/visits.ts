import { useEffect } from 'react'
import type { OpenPageRequest, VisitStepRequest } from '../api/schema'

/*
 * Tells the server that somebody visited, for the owner's analytics. Nothing is kept in the browser (no cookies or
 * other storage) and nothing about the visitor is sent, only where the visit came from and what happened in it.
 */

type Step = VisitStepRequest['step']
type Source = VisitStepRequest['source']

/** The server forgets a page that has not reported for 75 seconds. */
const REPORT_MS = 30_000

/** Kept from the start, because the pages that follow have addresses of their own, without the tags of the link. */
const ARRIVED_AT = location.href

/** Lives as long as the open page, so each step counts once per visit. */
const counted = new Set<Step>()

/** Browsers offer random ids only over HTTPS and on localhost. */
const page = window.isSecureContext ? crypto.randomUUID() : undefined

/** AI assistants are asked like search engines are. */
const SEARCH = /(^|\.)(google|bing|duckduckgo|yahoo|yandex|ecosia|chatgpt|openai|perplexity|claude|copilot)\./
const SOCIAL =
  /(^|\.)(facebook\.com|fb\.com|tiktok\.com|threads\.(net|com)|youtube\.com|linkedin\.com|pinterest\.\w+|x\.com|t\.co|twitter\.com|whatsapp\.com|viber\.com)$/
const SOCIAL_TAG = /^(facebook|fb|tiktok|threads|youtube|linkedin|pinterest|x|twitter|whatsapp|viber)$/
const AD_MEDIUM = /^(cpc|ppc|paid.*|ads?)$/

/**
 * What a link says about itself (utm_source, utm_medium) comes before what the browser knows. A visit without either,
 * such as a typed address, is direct.
 */
export function sourceOf(address: string, referrer: string, browser: string): Source {
  const tags = new URL(address).searchParams
  if (tags.has('gclid') || AD_MEDIUM.test(tags.get('utm_medium')?.toLowerCase() ?? '')) return 'ADS'
  const tag = tags.get('utm_source')?.toLowerCase()
  if (tag === 'instagram' || tag === 'ig') return 'INSTAGRAM'
  if (tag) return SOCIAL_TAG.test(tag) ? 'SOCIAL' : 'REFERRAL'

  const from = hostOf(referrer)
  // Links opened inside the Instagram app often arrive without a referrer.
  if (/\bInstagram\b/.test(browser) || /(^|\.)instagram\.com$/.test(from)) return 'INSTAGRAM'
  if (SEARCH.test(from)) return 'SEARCH'
  if (SOCIAL.test(from)) return 'SOCIAL'
  return from && from !== new URL(address).hostname ? 'REFERRAL' : 'DIRECT'
}

function hostOf(referrer: string): string {
  if (!URL.canParse(referrer)) return ''
  const { protocol, hostname } = new URL(referrer)
  // Android apps send their package name, such as com.instagram.android, which is a host name backwards.
  return protocol === 'android-app:' ? hostname.split('.').slice(0, 2).reverse().join('.') : hostname
}

/** Reloading the page, going back to it or coming from another page of the site continues an earlier visit. */
export function isNewVisit(navigation: string | undefined, address: string, referrer: string): boolean {
  if (navigation === 'reload' || navigation === 'back_forward') return false
  return !URL.canParse(referrer) || new URL(referrer).origin !== new URL(address).origin
}

export function countStep(step: Step) {
  if (counted.has(step)) return
  counted.add(step)
  const body: VisitStepRequest = { step, source: sourceOf(ARRIVED_AT, document.referrer, navigator.userAgent) }
  report('/api/public/visits', body)
}

export function useVisit() {
  useEffect(() => {
    const [navigation] = performance.getEntriesByType('navigation') as PerformanceNavigationTiming[]
    if (isNewVisit(navigation?.type, ARRIVED_AT, document.referrer)) countStep('VISIT')

    // Closing the page counts as a change to hidden as well.
    const reportNow = () => reportOpen(document.visibilityState === 'visible')
    const stillOpen = () => {
      if (document.visibilityState === 'visible') reportOpen(true)
    }
    stillOpen()
    const timer = setInterval(stillOpen, REPORT_MS)
    document.addEventListener('visibilitychange', reportNow)
    return () => {
      clearInterval(timer)
      document.removeEventListener('visibilitychange', reportNow)
    }
  }, [])
}

function reportOpen(open: boolean) {
  if (page) report('/api/public/visits/open', { page, open } satisfies OpenPageRequest)
}

/** Also gets through while the page is closing. The visitor must never notice when counting fails. */
function report(path: string, body: unknown) {
  fetch(path, {
    method: 'POST',
    credentials: 'omit',
    keepalive: true,
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  }).catch(() => {})
}
