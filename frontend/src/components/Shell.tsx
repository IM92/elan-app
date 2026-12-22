import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, NavLink, Outlet } from 'react-router'
import { api } from '../api/client'
import type { StaffResponse } from '../api/schema'
import { useUnseenAppointments } from '../calendar/data'
import { useConversations, waitingFor } from '../inbox/data'
import { sectionsFor, type Section } from '../nav'
import { alertsOf, useStock } from '../stock/data'
import { isDue, useOpenTasks } from '../tasks/data'
import { useWaitlist } from '../waitlist/data'
import { FormError } from './ui'

const itemClass = 'flex min-h-11 w-full items-center rounded-lg px-4 text-left text-white hover:bg-white/10'

export function Shell({ me }: { me: StaffResponse }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [menuOpen, setMenuOpen] = useState(false)
  const waiting = waitingFor(me, useConversations(me).data ?? []).length
  const counts: Partial<Record<Section, number>> = {
    calendar: useUnseenAppointments(me).data?.length,
    inbox: waiting,
    waitlist: useWaitlist(me).data?.filter((entry) => entry.status === 'NEW').length,
    tasks: useOpenTasks().data?.filter(isDue).length,
    stock: useStock(me).data?.filter((item) => item.active && alertsOf(item).length > 0).length,
  }
  const closeMenu = () => setMenuOpen(false)

  const logout = useMutation({
    mutationFn: () => api.post('/api/auth/logout'),
    onSuccess: () => {
      // The next person on a shared tablet must not see anything left in memory.
      // "me" stays, because the app is watching it to know when to show the login screen.
      queryClient.setQueryData(['me'], null)
      queryClient.removeQueries({ predicate: (query) => query.queryKey[0] !== 'me' })
    },
  })

  return (
    <div className="lg:flex">
      <header className="flex items-center justify-between bg-burgundy px-4 py-2 text-white lg:hidden">
        <Logo />
        <button
          type="button"
          className="min-h-11 rounded-lg px-4 font-semibold hover:bg-white/10"
          aria-expanded={menuOpen}
          aria-controls="sidebar"
          onClick={() => setMenuOpen(!menuOpen)}
        >
          {menuOpen ? t('app.closeMenu') : t('app.menu')}
          {!menuOpen && <Count section="inbox" count={waiting} />}
        </button>
      </header>

      <aside
        id="sidebar"
        className={`${menuOpen ? 'flex' : 'hidden'} flex-col bg-burgundy p-4 text-white lg:sticky lg:top-0 lg:flex lg:h-screen lg:w-64 lg:shrink-0 lg:overflow-y-auto`}
      >
        <div className="hidden px-4 pt-2 pb-8 lg:block">
          <Logo />
        </div>
        <nav className="flex-1 space-y-1">
          {sectionsFor(me.roles).map((section) => (
            <NavLink
              key={section}
              to={`/${section}`}
              onClick={closeMenu}
              className={({ isActive }) => `${itemClass} ${isActive ? 'bg-white/15 font-semibold' : ''}`}
            >
              {t(`nav.${section}`)}
              <Count section={section} count={counts[section] ?? 0} />
            </NavLink>
          ))}
        </nav>
        <div className="mt-6 space-y-1 border-t border-white/20 pt-4">
          <div className="px-4 pb-2">
            <p className="font-semibold">
              {me.firstName} {me.lastName}
            </p>
            <p className="text-sm text-blush">{me.roles.map((role) => t(`roles.${role}`)).join(', ')}</p>
          </div>
          <Link to="/password" onClick={closeMenu} className={itemClass}>
            {t('password.title')}
          </Link>
          <button type="button" className={itemClass} disabled={logout.isPending} onClick={() => logout.mutate()}>
            {t('login.logout')}
          </button>
          <FormError error={logout.error} />
        </div>
      </aside>

      <main className="min-w-0 flex-1 p-4 md:p-8">
        <Outlet />
      </main>
    </div>
  )
}

/** How many things in a section need somebody. */
function Count({ section, count }: { section: Section; count: number }) {
  const { t } = useTranslation()
  if (count === 0) return null
  return (
    <span className="ml-2 inline-flex min-w-6 justify-center rounded-full bg-amber-100 px-2 text-sm font-semibold text-amber-950">
      <span aria-hidden>{count}</span>
      <span className="sr-only">{t(`attention.${section}`, { count })}</span>
    </span>
  )
}

function Logo() {
  return (
    <span className="font-display text-2xl font-semibold tracking-widest">
      ÉLAN <span className="text-base font-medium tracking-wide text-blush">Institute</span>
    </span>
  )
}
