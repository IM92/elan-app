import { Navigate, Route, Routes } from 'react-router'
import { AnalyticsPage } from './analytics/AnalyticsPage'
import type { StaffResponse } from './api/schema'
import { useMe } from './auth'
import { CalendarPage } from './calendar/CalendarPage'
import { ChatPage } from './chat/ChatPage'
import { ClientsPage, EditClientPage, NewClientPage } from './clients/ClientsPage'
import { Shell } from './components/Shell'
import { LoadError, Loading } from './components/ui'
import { BookingPage } from './home/BookingPage'
import { HomePage } from './home/HomePage'
import { pathIn } from './home/language'
import { InboxPage } from './inbox/InboxPage'
import { LANGUAGES } from './languages'
import { sectionsFor, type Section } from './nav'
import { OverviewPage } from './overview/OverviewPage'
import { AuditPage } from './pages/AuditPage'
import { LoginPage } from './pages/LoginPage'
import { PasswordPage } from './pages/PasswordPage'
import { EditStaffPage, NewStaffPage } from './pages/StaffFormPage'
import { StaffPage } from './pages/StaffPage'
import { Closures } from './settings/Closures'
import { Devices, Rooms } from './settings/RoomsAndDevices'
import { SettingsPage } from './settings/SettingsPage'
import { Treatments } from './settings/Treatments'
import { StockPage } from './stock/StockPage'
import { TasksPage } from './tasks/TasksPage'
import { WaitlistPage } from './waitlist/WaitlistPage'

/** The home page, booking and the chat are for visitors and must open without signing in. Staff start at /login. */
export function App() {
  return (
    <Routes>
      {LANGUAGES.map(({ language }) => (
        <Route key={language} path={pathIn(language, '/')}>
          <Route index element={<HomePage />} />
          <Route path="booking" element={<BookingPage />} />
        </Route>
      ))}
      <Route path="chat" element={<ChatPage />} />
      <Route path="*" element={<StaffApp />} />
    </Routes>
  )
}

function StaffApp() {
  const me = useMe()

  if (me.isPending) return <Loading />
  if (me.isError) return <LoadError error={me.error} retry={() => void me.refetch()} />
  if (me.data === null) return <LoginPage />

  const person = me.data
  const sections = sectionsFor(person.roles)
  return (
    <Routes>
      <Route element={<Shell me={person} />}>
        {sections.map((section) => (
          <Route key={section} path={section}>
            {routesOf(section, person)}
          </Route>
        ))}
        <Route path="password" element={<PasswordPage />} />
        <Route path="*" element={<Navigate to={`/${sections[0]}`} replace />} />
      </Route>
    </Routes>
  )
}

function routesOf(section: Section, me: StaffResponse) {
  switch (section) {
    case 'overview':
      return <Route index element={<OverviewPage me={me} />} />
    case 'analytics':
      return <Route index element={<AnalyticsPage />} />
    case 'calendar':
      return <Route index element={<CalendarPage me={me} />} />
    case 'clients':
      return (
        <>
          <Route index element={<ClientsPage />} />
          <Route path="new" element={<NewClientPage />} />
          <Route path=":id" element={<EditClientPage me={me} />} />
        </>
      )
    case 'inbox':
      return (
        <>
          <Route index element={<InboxPage me={me} />} />
          <Route path=":id" element={<InboxPage me={me} />} />
        </>
      )
    case 'waitlist':
      return <Route index element={<WaitlistPage me={me} />} />
    case 'tasks':
      return <Route index element={<TasksPage me={me} />} />
    case 'stock':
      return <Route index element={<StockPage me={me} />} />
    case 'settings':
      return (
        <Route element={<SettingsPage />}>
          <Route index element={<Navigate to="treatments" replace />} />
          <Route path="treatments" element={<Treatments />} />
          <Route path="rooms" element={<Rooms />} />
          <Route path="devices" element={<Devices />} />
          <Route path="closures" element={<Closures />} />
        </Route>
      )
    case 'staff':
      return (
        <>
          <Route index element={<StaffPage />} />
          <Route path="new" element={<NewStaffPage />} />
          <Route path=":id" element={<EditStaffPage />} />
        </>
      )
    case 'audit':
      return <Route index element={<AuditPage />} />
  }
}
