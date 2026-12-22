import { Navigate, Route, Routes } from 'react-router'
import { useMe } from './auth'
import { Shell } from './components/Shell'
import { LoadError, Loading } from './components/ui'
import { sectionsFor, type Section } from './nav'
import { AuditPage } from './pages/AuditPage'
import { ComingSoonPage } from './pages/ComingSoonPage'
import { LoginPage } from './pages/LoginPage'
import { PasswordPage } from './pages/PasswordPage'
import { EditStaffPage, NewStaffPage } from './pages/StaffFormPage'
import { StaffPage } from './pages/StaffPage'

export function App() {
  const me = useMe()

  if (me.isPending) return <Loading />
  if (me.isError) return <LoadError error={me.error} retry={() => void me.refetch()} />
  if (me.data === null) return <LoginPage />

  const sections = sectionsFor(me.data.roles)
  return (
    <Routes>
      <Route element={<Shell me={me.data} />}>
        {sections.map((section) => (
          <Route key={section} path={section}>
            {routesOf(section)}
          </Route>
        ))}
        <Route path="password" element={<PasswordPage />} />
        <Route path="*" element={<Navigate to={`/${sections[0]}`} replace />} />
      </Route>
    </Routes>
  )
}

function routesOf(section: Section) {
  switch (section) {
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
