import { useQuery } from '@tanstack/react-query'
import { useState, type ReactNode } from 'react'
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
import { ghostButton, outlineButton, pickButton, Problem, SectionTitle, whiteButton, wineButton } from './parts'
import { countStep, useVisit } from './visits'
import { WaitlistForm } from './WaitlistForm'

const INSTAGRAM = 'https://www.instagram.com/elaninstitute/'

const NAV = [
  ['#tretmani', t.nav.prices],
  ['#lekari', t.nav.doctors],
  ['#klinika', t.nav.clinic],
  ['#pitanja', t.nav.questions],
  ['#kontakt', t.nav.contact],
]

/** A stethoscope, a price tag, a calendar and a speech bubble, in the order of the reasons. */
const REASON_ICONS = [
  'M9 5v7a6 6 0 0 0 12 0V5M15 18v3a6 6 0 0 0 11 3v-5M23.4 16a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0-5.2 0',
  'M5 6h11l11 11-10 10L5 16ZM9.2 12a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0-3.6 0',
  'M9 7h14a4 4 0 0 1 4 4v12a4 4 0 0 1-4 4H9a4 4 0 0 1-4-4V11a4 4 0 0 1 4-4ZM5 13h22M11 4v5M21 4v5M12 20l3 3 6-6',
  'M6 7h20a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H15l-6 5v-5H6a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2Z',
]

const container = 'mx-auto max-w-[1180px]'
const gutter = 'px-5 md:px-12'
const section = `scroll-mt-20 pb-[clamp(56px,8vw,104px)] ${gutter}`
/** On burgundy, the usual dark focus ring would not be seen. */
const onDark = '[&_:focus-visible]:outline-white'

/**
 * The clinic's home page, open to everyone. Texts in square brackets wait for the clinic. The server's
 * ELAN_BOOKING_OPEN setting decides between the waitlist (before the opening) and booking (after it).
 */
export function HomePage() {
  const [chatOpen, setChatOpen] = useState(false)
  // In a demo before the opening, the whole page can be shown as it will be afterwards.
  const [previewing, setPreviewing] = useState(false)
  const [chosenId, setChosenId] = useState<number>()
  const site = useQuery({
    queryKey: ['website', 'info'],
    queryFn: () => publicApi.get<WebsiteInfo>('/api/public/website'),
  })

  useVisit()

  const preview = site.data?.bookingPreview ?? false
  const open = site.data?.bookingOpen || (preview && previewing)
  const phase = open ? t.after : t.before
  const treatments = site.data?.treatments ?? []
  const consultation = treatments.find((treatment) => treatment.consultation)
  const chosen = treatments.find((treatment) => treatment.id === chosenId) ?? consultation ?? treatments[0]

  function openChat() {
    setChatOpen(true)
    countStep('CHAT')
  }

  return (
    <div id="vrh" className="bg-white text-[17px] text-black">
      <p className="bg-black px-5 py-2 text-center text-[15px] text-white">{t.trial}</p>

      <header className={`sticky top-0 z-10 bg-wine py-2 text-white ${gutter} ${onDark}`}>
        <div className={`${container} flex items-center justify-between gap-7`}>
          <a href="#vrh" aria-label="ÉLAN Institute" className="py-0.5">
            <Logo />
          </a>
          <nav aria-label={t.nav.main} className="mx-auto hidden gap-7 md:flex">
            <NavLinks />
          </nav>
          <a href="#zakazi" className={`${whiteButton} whitespace-nowrap`}>
            {phase.cta}
          </a>
        </div>
      </header>

      <main>
        <section aria-label={t.intro.label} className={`bg-wine text-white ${gutter} ${onDark}`}>
          <nav aria-label={t.nav.main} className="flex flex-wrap justify-center gap-x-3.5 md:hidden">
            <NavLinks />
          </nav>
          <div className={`${container} grid items-center gap-x-18 gap-y-12 pt-6 pb-12 md:grid-cols-[1.35fr_1fr] md:pt-10 md:pb-16`}>
            <div className="flex min-w-0 flex-col items-start gap-7">
              {!open && <p className="home-rise text-[19px]">{t.intro.soon}</p>}
              <h1 className="home-rise font-home text-[clamp(42px,5.8vw,76px)] leading-[1.04] text-balance">{phase.headline}</h1>
              <p className="home-rise max-w-[26em] text-xl [animation-delay:.2s]">{phase.lead}</p>
              <div className="home-rise flex flex-wrap gap-3 [animation-delay:.4s]">
                <a href="#zakazi" className={whiteButton}>
                  {phase.cta}
                </a>
                <a href="#tretmani" className={ghostButton}>
                  {t.intro.seePrices}
                </a>
              </div>
              <a
                href="#zakazi"
                className="flex max-w-[380px] items-center gap-4 rounded-full border-[1.5px] border-white p-3 pr-6 hover:bg-white hover:text-wine"
                onClick={() => setChosenId(consultation?.id)}
              >
                <img src={doctor} alt="" className="size-17 shrink-0 rounded-full object-cover object-[50%_12%]" />
                <span>
                  <strong className="block font-semibold">{t.doctors.name}</strong>
                  {t.intro.doctor}
                </span>
              </a>
            </div>
            <img
              src={treatmentCloseup}
              alt={t.intro.picture}
              className="home-open mx-auto aspect-3/4 w-full max-w-[480px] rounded-t-[240px] rounded-b-[32px] border-8 border-white object-cover"
            />
          </div>
        </section>
        <div aria-hidden className="home-awning" />

        <section aria-label={t.reasons.label} className={`${section} pt-[clamp(56px,8vw,104px)]`}>
          <div className={`${container} home-rise-on-scroll flex flex-col items-center gap-13 text-center`}>
            <SectionTitle>{t.reasons.title}</SectionTitle>
            <ul className="grid w-full grid-cols-2 gap-x-7 gap-y-10 lg:grid-cols-4">
              {t.reasons.items.map(([title, text], index) => (
                <li key={title} className="flex min-w-0 flex-col items-center gap-3">
                  <span className="flex size-18 items-center justify-center rounded-full bg-wine">
                    <svg aria-hidden viewBox="0 0 32 32" className="size-8 fill-none stroke-white stroke-[1.8]" strokeLinecap="round" strokeLinejoin="round">
                      <path d={REASON_ICONS[index]} />
                    </svg>
                  </span>
                  <h3 className="text-xl leading-snug font-semibold">{title}</h3>
                  <p className="max-w-[17em]">{text}</p>
                </li>
              ))}
            </ul>
          </div>
        </section>

        <section id="tretmani" className={section}>
          <div className={`${container} home-rise-on-scroll space-y-10`}>
            <div className="flex flex-wrap items-end justify-between gap-5">
              <SectionTitle>{t.start.title}</SectionTitle>
              <a href="#cene" className={outlineButton}>
                {t.start.all}
              </a>
            </div>
            <div className="grid gap-x-7 gap-y-11 md:grid-cols-3">
              <StartCard
                href="#zakazi"
                picture={skinAnalysis}
                alt={t.clinic.picture}
                position="object-[60%_60%]"
                text={t.start.consultation}
                action={phase.ctaDoctor}
                onClick={() => setChosenId(consultation?.id)}
              />
              <StartCard
                href="#cene"
                picture={treatmentCloseup}
                alt={t.start.carePicture}
                position="object-[40%_30%]"
                text={t.start.care}
                action={t.start.more}
              />
              <StartCard
                href="#cene"
                picture={deviceTreatment}
                alt={t.start.laserPicture}
                position="object-[45%_45%]"
                text={t.start.laser}
                action={t.start.more}
              />
            </div>
          </div>
        </section>

        <section aria-label={t.visit.title} className={section}>
          <div className={`${container} home-rise-on-scroll grid items-center gap-x-20 gap-y-12 md:grid-cols-[1fr_1.2fr]`}>
            <img
              src={entrance}
              alt={t.intro.entrance}
              loading="lazy"
              className="h-[clamp(400px,48vw,620px)] w-full rounded-[32px] border-[1.5px] border-black object-cover object-[50%_45%]"
            />
            <div className="flex min-w-0 flex-col items-start gap-8">
              <SectionTitle>{t.visit.title}</SectionTitle>
              <ol className="space-y-6">
                {phase.steps.map(([title, text], index) => (
                  <li key={title} className="flex gap-5">
                    <span aria-hidden className="flex size-12 shrink-0 items-center justify-center rounded-full bg-wine font-home text-2xl text-white">
                      {index + 1}
                    </span>
                    <div>
                      <h3 className="mt-2 mb-1 text-[21px] leading-snug font-semibold">{title}</h3>
                      <p className="max-w-[28em]">{text}</p>
                    </div>
                  </li>
                ))}
              </ol>
              <a href="#zakazi" className={wineButton}>
                {phase.cta}
              </a>
            </div>
          </div>
        </section>

        <section id="cene" className={`scroll-mt-19 bg-wine py-[clamp(56px,8vw,104px)] text-white ${gutter} ${onDark}`}>
          <div className={`${container} space-y-9`}>
            <div className="space-y-3.5">
              <SectionTitle>{t.prices.title}</SectionTitle>
              <p>{t.prices.intro}</p>
            </div>
            <ul className="grid gap-3.5 md:grid-cols-2">
              {treatments.map((treatment) => (
                <li key={treatment.id} className="flex min-h-18 items-center justify-between gap-4 rounded-[36px] bg-white px-7 py-2 text-black">
                  <div className="min-w-0">
                    <p className="leading-snug font-semibold">{treatment.name}</p>
                    <p className="text-[15px]">
                      {treatment.durationMin} {t.prices.line}
                    </p>
                  </div>
                  <a
                    href="#zakazi"
                    aria-label={`${phase.ctaTreatment}: ${treatment.name}`}
                    className="inline-flex min-h-11 items-center font-semibold whitespace-nowrap text-wine underline underline-offset-4 hover:text-black focus-visible:outline-wine!"
                    onClick={() => setChosenId(treatment.id)}
                  >
                    {phase.ctaTreatment}
                  </a>
                </li>
              ))}
            </ul>
          </div>
        </section>
        <div aria-hidden className="home-awning" />

        <section id="lekari" className={`${section} pt-[clamp(56px,8vw,104px)]`}>
          <div className={`${container} home-rise-on-scroll grid items-center gap-x-20 gap-y-12 md:grid-cols-[1fr_1.3fr]`}>
            <img
              src={doctor}
              alt={t.doctors.name}
              loading="lazy"
              className="aspect-4/5 w-full max-w-[460px] rounded-t-[230px] rounded-b-[32px] object-cover"
            />
            <div className="flex min-w-0 flex-col items-start gap-4.5">
              <SectionTitle>{t.doctors.name}</SectionTitle>
              <p className="font-semibold text-wine">{t.doctors.speciality}</p>
              {t.doctors.bio.map((paragraph) => (
                <p key={paragraph} className="max-w-[34em]">
                  {paragraph}
                </p>
              ))}
              <a href="#zakazi" className={wineButton} onClick={() => setChosenId(consultation?.id)}>
                {phase.ctaDoctor}
              </a>
              <p>{t.doctors.others}</p>
            </div>
          </div>
        </section>

        <section id="klinika" className={section}>
          <div className={`${container} home-rise-on-scroll grid gap-7 md:grid-cols-2`}>
            <div className="min-w-0 space-y-4 rounded-[32px] border-[1.5px] border-black p-7 lg:p-12">
              <SectionTitle>{t.clinic.title}</SectionTitle>
              <p>{t.clinic.about}</p>
              <ul>
                {[...t.clinic.facts, ...(open ? [] : [t.clinic.opening])].map(([name, value]) => (
                  <li key={name}>
                    <strong className="font-semibold">{name}</strong> {value}
                  </li>
                ))}
              </ul>
            </div>
            <div className="flex min-w-0 flex-wrap items-center gap-x-8 gap-y-6 rounded-[32px] border-[1.5px] border-black p-7 lg:p-12">
              <div className="flex h-50 w-40 shrink-0 items-center justify-center rounded-t-[80px] rounded-b-3xl border-[1.5px] border-dashed border-black p-2 text-center text-[15px]">
                {t.founder.photo}
              </div>
              <div className="min-w-0 flex-[1_1_200px]">
                <p className="mb-1.5 font-semibold text-wine">{t.founder.title}</p>
                <h3 className="mb-2.5 font-home text-[32px] leading-tight">{t.founder.name}</h3>
                <p>{t.founder.bio}</p>
              </div>
            </div>
          </div>
        </section>

        <section id="pitanja" className={section}>
          <div className={`${container} home-rise-on-scroll grid items-start gap-x-20 gap-y-9 md:grid-cols-[1fr_1.7fr]`}>
            <div className="space-y-6">
              <SectionTitle>{t.questions.title}</SectionTitle>
              <button type="button" className={outlineButton} onClick={openChat}>
                {t.intro.question}
              </button>
            </div>
            <div className="space-y-3.5">
              {[...t.questions.items, ...(open ? [t.questions.cancel] : [])].map(([question, answer], index) => (
                <details key={question} open={index === 0} className="rounded-[28px] border-[1.5px] border-black px-6 py-2">
                  <summary className="cursor-pointer py-2.5 text-[19px] leading-snug font-semibold">{question}</summary>
                  <p className="max-w-[40em] pb-3.5">{answer}</p>
                </details>
              ))}
            </div>
          </div>
        </section>

        <section aria-label={phase.title} className={`bg-wine py-[clamp(56px,8vw,104px)] ${gutter}`}>
          <div className={`${container} grid items-center gap-x-20 gap-y-11 md:grid-cols-[1fr_1.2fr]`}>
            <div className="space-y-4.5 text-white">
              <SectionTitle>{phase.title}</SectionTitle>
              <p className="max-w-[24em] text-xl">{phase.intro}</p>
            </div>
            <div id="zakazi" className="min-w-0 scroll-mt-24 rounded-[36px] bg-white p-6 md:p-10">
              {preview && (
                <div role="group" aria-label={t.preview.label} className="mb-6 grid grid-cols-2 gap-2">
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
                <BookingForm treatments={treatments} chosen={chosen} onChoose={setChosenId} onChat={openChat} />
              )}
              {chosen && !open && <WaitlistForm treatments={treatments} chosen={chosen} onChoose={setChosenId} />}
            </div>
          </div>
        </section>
      </main>

      <footer id="kontakt" className={`scroll-mt-20 bg-black pt-16 pb-28 text-white ${gutter} ${onDark}`}>
        <div className={`${container} grid grid-cols-2 gap-x-12 gap-y-9 md:grid-cols-4`}>
          <div className="col-span-2 md:col-span-1">
            <Logo />
          </div>
          <FooterColumn title={t.nav.clinic}>
            {NAV.slice(0, 4).map(([href, label]) => (
              <a key={href} href={href} className={footerLink}>
                {label}
              </a>
            ))}
          </FooterColumn>
          <FooterColumn title={phase.contactTitle}>
            <a href={INSTAGRAM} className={footerLink}>
              Instagram
            </a>
            {t.contact.missing.map((channel) => (
              <p key={channel} className="py-2">
                {channel}
              </p>
            ))}
          </FooterColumn>
          <FooterColumn title={t.contact.where}>
            {t.contact.lines.map((line) => (
              <p key={line} className="py-2">
                {line}
              </p>
            ))}
            <Link to="/login" className={`${footerLink} underline`}>
              {t.contact.staff}
            </Link>
          </FooterColumn>
        </div>
      </footer>

      <div className="fixed right-4 bottom-4 z-20 max-w-[calc(100%-2rem)]">
        {chatOpen ? (
          <section aria-label={t.intro.question}>
            <Chat
              className="h-[min(560px,calc(100dvh-7rem))] w-[380px] max-w-full overflow-hidden rounded-3xl border-[1.5px] border-black"
              onClose={() => setChatOpen(false)}
              onBooked={() => countStep('BOOKING')}
            />
          </section>
        ) : (
          <button type="button" className={chatButton} onClick={openChat}>
            {t.intro.question}
          </button>
        )}
      </div>
    </div>
  )
}

function NavLinks() {
  return NAV.map(([href, label]) => (
    <a key={href} href={href} className="py-3 whitespace-nowrap underline-offset-4 hover:underline">
      {label}
    </a>
  ))
}

const chatButton = `${wineButton} shadow-[0_0_0_2px_white]`

const footerLink = 'flex min-h-11 items-center underline-offset-4 hover:underline'

function FooterColumn({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div className="min-w-0">
      <h2 className="mb-1.5 font-semibold">{title}</h2>
      {children}
    </div>
  )
}

/** One of the ways to start: a picture in an arch, with the whole card as the link. */
function StartCard(props: {
  href: string
  picture: string
  alt: string
  position: string
  text: string[]
  action: string
  onClick?: () => void
}) {
  const [title, text] = props.text
  return (
    <a href={props.href} className="group flex min-w-0 flex-col items-start" onClick={props.onClick}>
      <span className="block w-full overflow-hidden rounded-t-[200px] rounded-b-[28px] border-[1.5px] border-black">
        <img
          src={props.picture}
          alt={props.alt}
          loading="lazy"
          className={`aspect-14/15 w-full object-cover motion-safe:transition-transform motion-safe:duration-500 motion-safe:group-hover:scale-103 ${props.position}`}
        />
      </span>
      <h3 className="mt-5 mb-1.5 font-home text-[30px] leading-tight">{title}</h3>
      <p className="mb-2.5">{text}</p>
      <span className="font-semibold text-wine underline underline-offset-4">{props.action}</span>
    </a>
  )
}

function Logo() {
  return (
    <svg aria-hidden viewBox="60 40 912 712" width="78" height="61" className="fill-white">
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
