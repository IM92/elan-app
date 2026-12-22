import { useEffect, useState, type ReactNode } from 'react'
import { Link, useLocation } from 'react-router'
import { Chat } from '../chat/ChatPage'
import { LANGUAGES } from '../languages'
import { pathIn, useHome } from './language'
import { container, gutter, onDark, wineButton } from './parts'
import { countStep } from './visits'

const INSTAGRAM = 'https://www.instagram.com/elaninstitute/'

/** The parts of the home page that the menu leads to. */
function useNav() {
  const { t } = useHome()
  return [
    { part: 'tretmani', label: t.nav.prices },
    { part: 'lekari', label: t.nav.doctors },
    { part: 'klinika', label: t.nav.clinic },
    { part: 'pitanja', label: t.nav.questions },
    { part: 'kontakt', label: t.nav.contact },
  ]
}

interface SiteChat {
  open: boolean
  show: () => void
  hide: () => void
}

/** The chat window belongs to the frame, but a page can open it too. */
export function useSiteChat(): SiteChat {
  const [open, setOpen] = useState(false)
  return {
    open,
    show: () => {
      setOpen(true)
      countStep('CHAT')
    },
    hide: () => setOpen(false),
  }
}

/** What the pages for visitors share: the header with one main action, the footer and the chat. */
export function SiteFrame(props: { action: ReactNode; contactTitle: string; chat: SiteChat; children: ReactNode }) {
  const { chat } = props
  const { language, t, homeLink } = useHome()
  const nav = useNav()

  // For screen readers and for browsers that offer to translate.
  useEffect(() => {
    const before = document.documentElement.lang
    document.documentElement.lang = language === 'sr' ? 'sr-Latn' : language
    return () => {
      document.documentElement.lang = before
    }
  }, [language])

  return (
    <div id="vrh" className="bg-white text-[17px] text-black">
      <div className={`bg-black text-[15px] text-white ${gutter} ${onDark}`}>
        <div className={`${container} flex flex-col items-center justify-between gap-x-7 pt-2 md:flex-row md:pt-0`}>
          <p className="text-center">{t.trial}</p>
          <LanguageLinks />
        </div>
      </div>

      <header className={`sticky top-0 z-10 bg-wine py-2 text-white ${gutter} ${onDark}`}>
        <div className={`${container} flex items-center justify-between gap-4 md:gap-7`}>
          <Link {...homeLink('vrh')} aria-label="ÉLAN Institute" className="py-0.5">
            <Logo />
          </Link>
          <nav aria-label={t.nav.main} className="mx-auto hidden gap-7 lg:flex">
            <NavLinks />
          </nav>
          {props.action}
        </div>
      </header>

      <main>{props.children}</main>

      <footer id="kontakt" className={`scroll-mt-20 bg-black pt-16 pb-28 text-white ${gutter} ${onDark}`}>
        <div className={`${container} grid grid-cols-2 gap-x-12 gap-y-9 md:grid-cols-4`}>
          <div className="col-span-2 md:col-span-1">
            <Logo />
          </div>
          <FooterColumn title={t.nav.clinic}>
            {nav.slice(0, 4).map(({ part, label }) => (
              <Link key={part} {...homeLink(part)} className={footerLink}>
                {label}
              </Link>
            ))}
          </FooterColumn>
          <FooterColumn title={props.contactTitle}>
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
        {chat.open ? (
          <section aria-label={t.intro.question}>
            <Chat
              className="h-[min(560px,calc(100dvh-7rem))] w-[380px] max-w-full overflow-hidden rounded-3xl border-[1.5px] border-black"
              pageLanguage={language}
              onClose={chat.hide}
              onBooked={() => countStep('BOOKING')}
            />
          </section>
        ) : (
          <button type="button" className={chatButton} onClick={chat.show}>
            {t.intro.question}
          </button>
        )}
      </div>
    </div>
  )
}

/** The same page in the other languages. What is chosen or typed on it stays. */
function LanguageLinks() {
  const { language: current, t } = useHome()
  const { pathname, search, state } = useLocation()
  return (
    <nav aria-label={t.language} className="flex gap-1">
      {LANGUAGES.map(({ language, name }) => (
        <Link
          key={language}
          to={{ pathname: pathIn(language, pathname), search }}
          state={state as unknown}
          lang={language}
          hrefLang={language}
          aria-current={language === current ? 'true' : undefined}
          className="flex min-h-11 items-center px-2 underline-offset-4 hover:underline aria-[current=true]:font-semibold aria-[current=true]:underline"
        >
          {name}
        </Link>
      ))}
    </nav>
  )
}

export function NavLinks() {
  const { homeLink } = useHome()
  return useNav().map(({ part, label }) => (
    <Link key={part} {...homeLink(part)} className="py-3 whitespace-nowrap underline-offset-4 hover:underline">
      {label}
    </Link>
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
