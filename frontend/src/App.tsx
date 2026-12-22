import { Navigate, Route, Routes } from 'react-router'
import type { StaffResponse } from './api/schema'
import { useMe } from './auth'
import { CalendarPage } from './calendar/CalendarPage'
import { ClientsPage, EditClientPage, NewClientPage } from './clients/ClientsPage'
import { Shell } from './components/Shell'
import { LoadError, Loading } from './components/ui'
import { sectionsFor, type Section } from './nav'
import { AuditPage } from './pages/AuditPage'
import { ComingSoonPage } from './pages/ComingSoonPage'
import { LoginPage } from './pages/LoginPage'
import { PasswordPage } from './pages/PasswordPage'
import { EditStaffPage, NewStaffPage } from './pages/StaffFormPage'
import { StaffPage } from './pages/StaffPage'
import { Closures } from './settings/Closures'
import { Devices, Rooms } from './settings/RoomsAndDevices'
import { SettingsPage } from './settings/SettingsPage'
import { Treatments } from './settings/Treatments'

export function App() {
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
    case 'calendar':
      return <Route index element={<CalendarPage me={me} />} />
    case 'clients':
      return (
        <>
          <Route index element={<ClientsPage />} />
          <Route path="new" element={<NewClientPage />} />
          <Route path=":id" element={<EditClientPage />} />
        </>
      )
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
    default:
      return <Route index element={<ComingSoonPage section={section} />} />
  }
}
