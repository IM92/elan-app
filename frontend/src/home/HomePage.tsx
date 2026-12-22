import { useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, useLocation, type LinkProps } from 'react-router'
import type { WebsiteInfo } from '../api/schema'
import deviceTreatment from './images/device-treatment.jpg'
import doctor from './images/doctor.jpg'
import entrance from './images/entrance.jpg'
import skinAnalysis from './images/skin-analysis.jpg'
import treatmentCloseup from './images/treatment-closeup.jpg'
import { treatmentName, useHome } from './language'
import { container, ghostButton, gutter, linkButton, onDark, note, outlineButton, Problem, SectionTitle, whiteButton, wineButton } from './parts'
import { NavLinks, SiteFrame, useSiteChat } from './SiteFrame'
import { useVisit } from './visits'
import { WaitlistForm } from './WaitlistForm'

/** A stethoscope, a price tag, a calendar and a speech bubble, in the order of the reasons. */
const REASON_ICONS = [
  'M9 5v7a6 6 0 0 0 12 0V5M15 18v3a6 6 0 0 0 11 3v-5M23.4 16a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0-5.2 0',
  'M5 6h11l11 11-10 10L5 16ZM9.2 12a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0-3.6 0',
  'M9 7h14a4 4 0 0 1 4 4v12a4 4 0 0 1-4 4H9a4 4 0 0 1-4-4V11a4 4 0 0 1 4-4ZM5 13h22M11 4v5M21 4v5M12 20l3 3 6-6',
  'M6 7h20a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H15l-6 5v-5H6a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2Z',
]

const section = `scroll-mt-20 pb-[clamp(56px,8vw,104px)] ${gutter}`

/**
 * The clinic's home page, open to everyone. Texts in square brackets wait for the clinic. The server's
 * ELAN_BOOKING_OPEN setting decides where its buttons lead: to the waitlist on this page (before the opening) or to
 * the booking page (after it).
 */
export function HomePage() {
  const { language, t, api, bookingLink } = useHome()
  const chat = useSiteChat()
  const [chosenId, setChosenId] = useState<number>()
  const site = useQuery({
    queryKey: ['website', 'info'],
    queryFn: () => api.get<WebsiteInfo>('/api/public/website'),
  })

  useVisit()
  useScrollToHash(!site.isPending)

  const open = site.data?.bookingOpen ?? false
  const phase = open ? t.after : t.before
  const treatments = site.data?.treatments ?? []
  const consultation = treatments.find((treatment) => treatment.consultation)
  const chosen = treatments.find((treatment) => treatment.id === chosenId) ?? consultation ?? treatments[0]

  /** Where the page's main buttons lead, for this treatment if one is given. */
  const start = (treatmentId?: number): LinkProps =>
    open ? bookingLink(treatmentId ?? chosenId) : { to: '#zakazi', onClick: () => treatmentId && setChosenId(treatmentId) }

  return (
    <SiteFrame
      chat={chat}
      contactTitle={phase.contactTitle}
      action={
        <Link {...start()} className={`${whiteButton} whitespace-nowrap`}>
          {phase.cta}
        </Link>
      }
    >
      <section aria-label={t.intro.label} className={`bg-wine text-white ${gutter} ${onDark}`}>
        <nav aria-label={t.nav.main} className="flex flex-wrap justify-center gap-x-3.5 lg:hidden">
          <NavLinks />
        </nav>
        <div className={`${container} grid items-center gap-x-18 gap-y-12 pt-6 pb-12 md:grid-cols-[1.35fr_1fr] md:pt-10 md:pb-16`}>
          <div className="flex min-w-0 flex-col items-start gap-7">
            {!open && <p className="home-rise text-[19px]">{t.intro.soon}</p>}
            <h1 className="home-rise font-home text-[clamp(42px,5.8vw,76px)] leading-[1.04] text-balance">{phase.headline}</h1>
            <p className="home-rise max-w-[26em] text-xl [animation-delay:.2s]">{phase.lead}</p>
            <div className="home-rise flex flex-wrap gap-3 [animation-delay:.4s]">
              <Link {...start()} className={whiteButton}>
                {phase.cta}
              </Link>
              <Link to="#tretmani" className={ghostButton}>
                {t.intro.seePrices}
              </Link>
            </div>
            <Link
              {...start(consultation?.id)}
              className="flex max-w-[380px] items-center gap-4 rounded-full border-[1.5px] border-white p-3 pr-6 hover:bg-white hover:text-wine"
            >
              <img src={doctor} alt="" className="size-17 shrink-0 rounded-full object-cover object-[50%_12%]" />
              <span>
                <strong className="block font-semibold">{t.doctors.name}</strong>
                {t.intro.doctor}
              </span>
            </Link>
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
            <Link to="#cene" className={outlineButton}>
              {t.start.all}
            </Link>
          </div>
          <div className="grid gap-x-7 gap-y-11 md:grid-cols-3">
            <StartCard
              link={start(consultation?.id)}
              picture={skinAnalysis}
              alt={t.clinic.picture}
              position="object-[60%_60%]"
              text={t.start.consultation}
              action={phase.ctaDoctor}
            />
            <StartCard
              link={{ to: '#cene' }}
              picture={treatmentCloseup}
              alt={t.start.carePicture}
              position="object-[40%_30%]"
              text={t.start.care}
              action={t.start.more}
            />
            <StartCard
              link={{ to: '#cene' }}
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
            <Link {...start()} className={wineButton}>
              {phase.cta}
            </Link>
          </div>
        </div>
      </section>

      <section id="cene" className={`scroll-mt-19 bg-wine py-[clamp(56px,8vw,104px)] text-white ${gutter} ${onDark}`}>
        <div className={`${container} space-y-9`}>
          <div className="space-y-3.5">
            <SectionTitle>{t.prices.title}</SectionTitle>
            <p>{site.data && !chosen ? t.noTreatments : t.prices.intro}</p>
          </div>
          <ul className="grid grid-cols-1 gap-3.5 md:grid-cols-2">
            {treatments.map((treatment) => (
              <li key={treatment.id} className="flex min-h-18 items-center justify-between gap-3 rounded-[36px] bg-white px-5 md:gap-4 md:px-7 py-2 text-black">
                <div className="min-w-0">
                  <p className="leading-snug font-semibold">{treatmentName(treatment, language)}</p>
                  <p className="text-[15px]">
                    {treatment.durationMin} {t.prices.line}
                  </p>
                </div>
                <Link
                  {...start(treatment.id)}
                  aria-label={`${phase.ctaTreatment}: ${treatmentName(treatment, language)}`}
                  className="inline-flex min-h-11 items-center font-semibold whitespace-nowrap text-wine underline underline-offset-4 hover:text-black focus-visible:outline-wine!"
                >
                  {phase.ctaTreatment}
                </Link>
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
            <Link {...start(consultation?.id)} className={wineButton}>
              {phase.ctaDoctor}
            </Link>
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
            <button type="button" className={outlineButton} onClick={chat.show}>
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
          {open ? (
            <div id="zakazi" className="scroll-mt-24">
              <Link {...start()} className={whiteButton}>
                {phase.cta}
              </Link>
            </div>
          ) : (
            <div id="zakazi" className="min-w-0 scroll-mt-24 rounded-[36px] bg-white p-6 md:p-10">
              {site.isPending && <p role="status">{t.loading}</p>}
              {site.isError && (
                <div className="space-y-4">
                  <Problem error={site.error} />
                  <button type="button" className={outlineButton} onClick={() => void site.refetch()}>
                    {t.retry}
                  </button>
                </div>
              )}
              {chosen && <WaitlistForm treatments={treatments} chosen={chosen} onChoose={setChosenId} />}
              {site.data && !chosen && <p className={note}>{t.noTreatments}</p>}
              {site.data?.bookingPreview && (
                <p className="mt-4 text-center">
                  <Link {...bookingLink(chosenId)} className={`${linkButton} inline-flex items-center`}>
                    {t.preview.calendar}
                  </Link>
                </p>
              )}
            </div>
          )}
        </div>
      </section>
    </SiteFrame>
  )
}

/** Links to a part of the page, also from the booking page. What is above that part must have loaded first. */
function useScrollToHash(ready: boolean) {
  const { hash, key } = useLocation()
  useEffect(() => {
    if (ready && hash) document.getElementById(hash.slice(1))?.scrollIntoView()
  }, [ready, hash, key])
}

/** One of the ways to start: a picture in an arch, with the whole card as the link. */
function StartCard(props: {
  link: LinkProps
  picture: string
  alt: string
  position: string
  text: string[]
  action: string
}) {
  const [title, text] = props.text
  return (
    <Link {...props.link} className="group flex min-w-0 flex-col items-start">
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
    </Link>
  )
}
