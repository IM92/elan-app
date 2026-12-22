import { useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { publicApi } from '../api/client'
import type { WebsiteInfo } from '../api/schema'
import { Chat } from '../chat/ChatPage'
import t from '../locales/home.json'
import { BookingForm } from './BookingForm'
import deviceTreatment from './images/device-treatment.jpg'
import doctor from './images/doctor.jpg'
import entrance from './images/entrance.jpg'
import skinAnalysis from './images/skin-analysis.jpg'
import treatmentCloseup from './images/treatment-closeup.jpg'
import { linkButton, outlineButton, pickButton, PictureSlot, Problem, SectionTitle, wineButton } from './parts'
import { WaitlistForm } from './WaitlistForm'

const INSTAGRAM = 'https://www.instagram.com/elaninstitute/'
const CHAT_OPENS_AFTER_MS = 10_000

const NAV = [
  ['#cene', t.nav.prices],
  ['#lekari', t.nav.doctors],
  ['#klinika', t.nav.clinic],
  ['#pitanja', t.nav.questions],
  ['#kontakt', t.nav.contact],
]

const container = 'mx-auto max-w-[1160px]'
const section = 'scroll-mt-20 px-6 py-18'

/**
 * The clinic's home page, open to everyone. Texts in square brackets wait for the clinic. The server's
 * ELAN_BOOKING_OPEN setting decides between the waitlist (before the opening) and booking (after it).
 */
export function HomePage() {
  const [chatOpen, setChatOpen] = useState(false)
  // The chat opens once by itself, but not over somebody who is already filling in the form or chatting,
  // and not on a phone, where it would cover the page.
  const [touched, setTouched] = useState(false)
  // In a demo before the opening, the whole page can be shown as it will be afterwards.
  const [previewing, setPreviewing] = useState(false)
  const [chosenId, setChosenId] = useState<number>()
  const site = useQuery({
    queryKey: ['website', 'info'],
    queryFn: () => publicApi.get<WebsiteInfo>('/api/public/website'),
  })

  useEffect(() => {
    if (touched || !window.matchMedia('(min-width: 768px)').matches) return
    const timer = setTimeout(() => setChatOpen(true), CHAT_OPENS_AFTER_MS)
    return () => clearTimeout(timer)
  }, [touched])

  function showChat(open: boolean) {
    setTouched(true)
    setChatOpen(open)
  }

  const preview = site.data?.bookingPreview ?? false
  const open = site.data?.bookingOpen || (preview && previewing)
  const phase = open ? t.after : t.before
  const treatments = site.data?.treatments ?? []
  const consultation = treatments.find((treatment) => treatment.consultation)
  const chosen = treatments.find((treatment) => treatment.id === chosenId) ?? consultation ?? treatments[0]

  return (
    <div id="vrh" className="bg-paper text-[17px] text-ink">
      <header className="sticky top-0 z-10 bg-wine-dark px-6 py-2">
        <div className={`${container} flex items-center justify-between gap-7`}>
          <a href="#vrh" aria-label="ÉLAN Institute" className="py-0.5">
            <Logo />
          </a>
          <nav aria-label={t.nav.main} className="ml-auto hidden gap-6 md:flex">
            <NavLinks />
          </nav>
          <a href="#zakazi" className="inline-flex min-h-11 items-center bg-white px-4 font-semibold whitespace-nowrap text-wine-dark">
            {phase.cta}
          </a>
        </div>
      </header>

      <p className="border-b border-amber-600 bg-amber-100 px-6 py-2 text-center text-[15px] font-medium text-amber-950">{t.trial}</p>

      <main>
        <section aria-label={t.intro.label} className="relative overflow-hidden bg-wine">
          <div aria-hidden className="absolute inset-5 flex gap-5">
            <div className="home-frame-dark hidden w-[90px] md:block" />
            <div className="home-frame-dark flex-1" />
            <div className="home-frame-dark hidden w-[90px] md:block" />
          </div>
          <div className="relative mx-auto flex min-h-[min(calc(100vh-80px),760px)] max-w-[1120px] flex-wrap items-center justify-center gap-x-14 gap-y-12 px-[clamp(44px,8vw,100px)] py-16">
            <div className="flex min-w-0 flex-[1_1_280px] flex-col items-start gap-8">
              {!open && <p className="text-lg text-cream">{t.intro.soon}</p>}
              <h1 className="font-home text-[clamp(38px,4.4vw,56px)] leading-[1.08] text-balance text-cream">{phase.headline}</h1>
              <a href="#zakazi" className="inline-flex min-h-[54px] items-center bg-white px-7 text-[19px] font-semibold text-wine-dark">
                {phase.cta}
              </a>
            </div>
            <figure className="flex min-w-0 flex-[0_1_400px] flex-col gap-3">
              <div className="border border-ink bg-white p-2.5">
                <img src={treatmentCloseup} alt={t.intro.picture} className="aspect-3/4 w-full border border-ink object-cover" />
              </div>
              <figcaption className="text-center text-[15px] text-cream">{t.intro.videoSlot}</figcaption>
            </figure>
          </div>
        </section>

        <nav aria-label={t.nav.main} className="flex flex-wrap gap-x-5 bg-wine-dark px-6 py-1 md:hidden">
          <NavLinks />
        </nav>

        <section className="px-6 py-18">
          <div className={`${container} flex flex-wrap items-start gap-12`}>
            <div className="flex min-w-0 flex-[1_1_320px] flex-col gap-5">
              <SectionTitle>{phase.title}</SectionTitle>
              <p className="max-w-[34em] text-[19px]">{phase.intro}</p>
              <div className="flex flex-wrap gap-3">
                <a href="#cene" className={outlineButton}>
                  {t.intro.seePrices}
                </a>
                <button type="button" className={linkButton} onClick={() => showChat(true)}>
                  {t.intro.question}
                </button>
              </div>
              <img src={entrance} alt={t.intro.entrance} className="hidden w-full max-w-[400px] brightness-[1.04] mix-blend-multiply md:block" />
            </div>
            <div
              id="zakazi"
              className="home-frame-light min-w-0 flex-[1_1_340px] scroll-mt-24 bg-white p-8"
              onFocusCapture={() => setTouched(true)}
            >
              {preview && (
                <div role="group" aria-label={t.preview.label} className="mb-6 grid grid-cols-2">
                  <button type="button" className={pickButton} aria-pressed={!previewing} onClick={() => setPreviewing(false)}>
                    {t.preview.waitlist}
                  </button>
                  <button type="button" className={pickButton} aria-pressed={previewing} onClick={() => setPreviewing(true)}>
                    {t.preview.calendar}
                  </button>
                </div>
              )}
              {site.isPending && <p role="status">{t.loading}</p>}
              {site.isError && (
                <div className="space-y-4">
                  <Problem error={site.error} />
                  <button type="button" className={outlineButton} onClick={() => void site.refetch()}>
                    {t.retry}
                  </button>
                </div>
              )}
              {chosen && open && (
                <BookingForm treatments={treatments} chosen={chosen} onChoose={setChosenId} onChat={() => showChat(true)} />
              )}
              {chosen && !open && <WaitlistForm treatments={treatments} chosen={chosen} onChoose={setChosenId} />}
            </div>
          </div>
        </section>

        <section id="cene" className={section}>
          <div className={`${container} space-y-6`}>
            <SectionTitle>{t.prices.title}</SectionTitle>
            <p className="max-w-[40em]">{t.prices.intro}</p>
            <ul className="grid gap-x-12 md:grid-cols-2">
              {treatments.map((treatment) => (
                <li key={treatment.id} className="flex items-center justify-between gap-4 border-b border-[#d9d0d0] py-3.5">
                  <div className="min-w-0">
                    <p className="font-semibold">{treatment.name}</p>
                    <p className="text-base text-ink-muted">
                      {treatment.durationMin} {t.prices.line}
                    </p>
                  </div>
                  <a
                    href="#zakazi"
                    aria-label={`${phase.ctaTreatment}: ${treatment.name}`}
                    className={`${outlineButton} whitespace-nowrap`}
                    onClick={() => setChosenId(treatment.id)}
                  >
                    {phase.ctaTreatment}
                  </a>
                </li>
              ))}
            </ul>
          </div>
        </section>

        <section id="lekari" className={section}>
          <div className={`${container} space-y-8`}>
            <SectionTitle>{t.doctors.title}</SectionTitle>
            <div className="flex flex-wrap items-center gap-x-14 gap-y-8">
              <img src={doctor} alt={t.doctors.name} loading="lazy" className="max-w-[420px] min-w-0 flex-[1_1_300px] border border-ink" />
              <div className="flex min-w-0 flex-[1_1_340px] flex-col items-start gap-4">
                <div>
                  <h3 className="font-home text-[34px] leading-tight">{t.doctors.name}</h3>
                  <p className="mt-1 text-ink-muted">{t.doctors.speciality}</p>
                </div>
                {t.doctors.bio.map((paragraph) => (
                  <p key={paragraph} className="max-w-[36em]">
                    {paragraph}
                  </p>
                ))}
                <a href="#zakazi" className={wineButton} onClick={() => setChosenId(consultation?.id)}>
                  {phase.ctaDoctor}
                </a>
                <p className="text-ink-muted">{t.doctors.others}</p>
              </div>
            </div>
          </div>
        </section>

        <section id="klinika" className="scroll-mt-20 px-6 pb-18">
          <div className={`${container} flex flex-wrap items-center gap-x-12 gap-y-8`}>
            <img src={skinAnalysis} alt={t.clinic.picture} loading="lazy" className="max-w-[460px] min-w-0 flex-[1_1_340px] border border-ink" />
            <div className="flex min-w-0 flex-[1_1_340px] flex-col gap-3.5">
              <SectionTitle>{t.clinic.title}</SectionTitle>
              <p>{t.clinic.about}</p>
              <ul>
                {[...t.clinic.facts, ...(open ? [] : [t.clinic.opening])].map(([name, value]) => (
                  <li key={name}>
                    <strong>{name}</strong> {value}
                  </li>
                ))}
              </ul>
            </div>
          </div>
        </section>

        <section aria-label={t.founder.title} className="px-6 pb-18">
          <div className={`${container} flex flex-wrap items-center gap-x-12 gap-y-8`}>
            <div className="flex min-w-0 flex-[1_1_340px] flex-col gap-4">
              <SectionTitle>{t.founder.title}</SectionTitle>
              <div>
                <h3 className="font-home text-[34px] leading-tight">{t.founder.name}</h3>
                <p className="mt-1 text-ink-muted">{t.founder.role}</p>
              </div>
              <p className="max-w-[36em]">{t.founder.bio}</p>
            </div>
            <PictureSlot className="aspect-4/5 max-w-[320px] min-w-0 flex-[1_1_260px]">{t.founder.photo}</PictureSlot>
          </div>
        </section>

        <section className="bg-sand py-18">
          <div className="mx-auto max-w-[1208px] space-y-6">
            <div className="flex flex-wrap items-end justify-between gap-x-6 gap-y-2 px-6">
              <SectionTitle>{t.instagram.title}</SectionTitle>
              <a href={INSTAGRAM} className="inline-flex min-h-11 items-center font-semibold text-wine underline">
                @elaninstitute
              </a>
            </div>
            <div tabIndex={0} role="region" aria-label={t.instagram.title} className="flex snap-x gap-4 overflow-x-auto px-6 pb-3">
              <img
                src={deviceTreatment}
                alt={t.instagram.post}
                loading="lazy"
                className="aspect-9/16 w-[210px] shrink-0 snap-start border border-ink bg-white object-cover"
              />
              {t.instagram.clips.map((clip) => (
                <PictureSlot key={clip} className="aspect-9/16 w-[210px] shrink-0 snap-start">
                  {clip}
                </PictureSlot>
              ))}
            </div>
          </div>
        </section>

        <section className="bg-wine p-5 text-white">
          <div className="home-frame-dark mx-auto max-w-[1240px] space-y-8 px-[clamp(32px,5vw,60px)] py-15">
            <SectionTitle light>{t.promises.title}</SectionTitle>
            <div className="grid gap-8 md:grid-cols-3">
              {t.promises.items.map(([title, text]) => (
                <div key={title}>
                  <h3 className="mb-2 text-[21px] font-semibold">{title}</h3>
                  <p className="text-sand">{text}</p>
                </div>
              ))}
            </div>
          </div>
        </section>

        <section id="pitanja" className={section}>
          <div className={container}>
            <SectionTitle>{t.questions.title}</SectionTitle>
            <div className="mt-5">
              {[...t.questions.items, ...(open ? [t.questions.cancel] : [])].map(([question, answer], index) => (
                <details key={question} open={index === 0} className="border-b border-[#d9d0d0]">
                  <summary className="cursor-pointer py-3.5 font-semibold">{question}</summary>
                  <p className="max-w-[42em] pb-3.5">{answer}</p>
                </details>
              ))}
            </div>
          </div>
        </section>
      </main>

      <footer id="kontakt" className="scroll-mt-20 bg-sand px-6 pt-18 pb-24">
        <div className={`${container} flex flex-wrap justify-between gap-x-16 gap-y-8`}>
          <div className="flex-[1_1_300px] space-y-3">
            <SectionTitle>{phase.contactTitle}</SectionTitle>
            <ul>
              {t.contact.lines.map((line) => (
                <li key={line}>{line}</li>
              ))}
            </ul>
          </div>
          <div className="grid flex-[1_1_320px] grid-cols-2 content-start gap-3">
            <a href={INSTAGRAM} className={wineButton}>
              Instagram
            </a>
            {t.contact.missing.map((channel) => (
              <span key={channel} className="flex min-h-12 items-center justify-center border border-ink-line px-2 text-center text-ink-muted">
                {channel}
              </span>
            ))}
          </div>
        </div>
        <div className={`${container} mt-8`}>
          <Link to="/login" className="inline-flex min-h-11 items-center text-ink-muted underline">
            {t.contact.staff}
          </Link>
        </div>
      </footer>

      <div className="fixed right-4 bottom-4 z-20 max-w-[calc(100%-2rem)]">
        {chatOpen ? (
          <section aria-label={t.intro.question}>
            <Chat className="h-[min(560px,calc(100dvh-7rem))] w-[380px] max-w-full border border-ink-line" onClose={() => showChat(false)} />
          </section>
        ) : (
          <button type="button" className={`${wineButton} border border-sand`} onClick={() => showChat(true)}>
            {t.intro.question}
          </button>
        )}
      </div>
    </div>
  )
}

function NavLinks() {
  return NAV.map(([href, label]) => (
    <a key={href} href={href} className="py-3 whitespace-nowrap text-sand hover:underline">
      {label}
    </a>
  ))
}

function Logo() {
  return (
    <svg aria-hidden viewBox="60 40 912 712" width="78" height="61" className="fill-[#fbefea]">
      <path
        fillRule="evenodd"
        d="M68 120H234V132H92V228H216V240H92V350H234V362H68Z M134 98L186 48H202L147 98Z M305 120H330V350H455V362H305Z M598 120H610L718 362H692L660 272H545L507 362H494Z M601 142L550 262H655Z M768 120H785L952 334V120H964V362H946L780 146V362H768Z M400 530H615V544H400Z"
      />
      <text x="70" y="742" fontSize="100" fontWeight="500" textLength="880" lengthAdjust="spacing">
        INSTITUTE
      </text>
    </svg>
  )
}
