import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, Navigate, useNavigate, useParams } from 'react-router'
import { api } from '../api/client'
import type { CreateStaffRequest, ResetPasswordRequest, StaffResponse, UpdateStaffRequest } from '../api/schema'
import { ROLES, type Role } from '../auth'
import {
  Field,
  fieldError,
  FormError,
  LoadError,
  Loading,
  Note,
  PageTitle,
  primaryButton,
  secondaryButton,
} from '../components/ui'
import { useStaff } from '../staff'

export function NewStaffPage() {
  const { t } = useTranslation()
  return (
    <div className="max-w-lg space-y-6">
      <PageTitle>{t('staff.newTitle')}</PageTitle>
      <StaffForm />
    </div>
  )
}

export function EditStaffPage() {
  const { id } = useParams()
  const staff = useStaff()

  if (staff.isPending) return <Loading />
  if (staff.isError) return <LoadError error={staff.error} retry={() => void staff.refetch()} />

  const person = staff.data.find((candidate) => String(candidate.id) === id)
  if (!person) return <Navigate to="/staff" replace />
  return (
    <div className="max-w-lg space-y-10">
      <PageTitle>
        {person.firstName} {person.lastName}
      </PageTitle>
      <StaffForm key={person.id} person={person} />
      <ResetPasswordForm key={`password-${person.id}`} id={person.id} />
    </div>
  )
}

function StaffForm({ person }: { person?: StaffResponse }) {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  // Taken once, when the form opens: a background refresh must not hide that someone else saved meanwhile.
  const [version] = useState(person?.version)
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [firstName, setFirstName] = useState(person?.firstName ?? '')
  const [lastName, setLastName] = useState(person?.lastName ?? '')
  const [roles, setRoles] = useState<Role[]>(person?.roles ?? [])
  const [active, setActive] = useState(person?.active ?? true)

  const save = useMutation({
    mutationFn: () => {
      if (person && version !== undefined) {
        const body: UpdateStaffRequest = { firstName, lastName, roles, active, version }
        return api.put<StaffResponse>(`/api/staff/${person.id}`, body)
      }
      const body: CreateStaffRequest = { username, firstName, lastName, roles, password }
      return api.post<StaffResponse>('/api/staff', body)
    },
    onSuccess: async () => {
      // "me" as well, because people can edit their own record and roles.
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['staff'] }),
        queryClient.invalidateQueries({ queryKey: ['me'] }),
      ])
      await navigate('/staff')
    },
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    save.mutate()
  }

  return (
    <form onSubmit={submit} className="space-y-5">
      <Field
        label={t('staff.firstName')}
        required
        maxLength={100}
        value={firstName}
        onChange={(event) => setFirstName(event.target.value)}
        error={fieldError(save.error, 'firstName')}
      />
      <Field
        label={t('staff.lastName')}
        required
        maxLength={100}
        value={lastName}
        onChange={(event) => setLastName(event.target.value)}
        error={fieldError(save.error, 'lastName')}
      />
      <fieldset>
        <legend className="mb-1 font-medium">{t('staff.roles')}</legend>
        {ROLES.map((role) => (
          <Checkbox
            key={role}
            label={t(`roles.${role}`)}
            checked={roles.includes(role)}
            onChange={(checked) => setRoles(checked ? [...roles, role] : roles.filter((other) => other !== role))}
          />
        ))}
        <Note hint={t('staff.rolesHint')} error={fieldError(save.error, 'roles')} />
      </fieldset>
      {person ? (
        <Checkbox label={t('staff.active')} checked={active} onChange={setActive} />
      ) : (
        <>
          <Field
            label={t('staff.username')}
            required
            autoComplete="off"
            autoCapitalize="none"
            hint={t('staff.usernameHint')}
            value={username}
            onChange={(event) => setUsername(event.target.value)}
            error={fieldError(save.error, 'username')}
          />
          <Field
            label={t('staff.initialPassword')}
            type="password"
            autoComplete="new-password"
            required
            hint={t('password.hint')}
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            error={fieldError(save.error, 'password')}
          />
        </>
      )}
      <FormError error={save.error} />
      <div className="flex gap-3">
        <button type="submit" className={primaryButton} disabled={save.isPending}>
          {t('common.save')}
        </button>
        <Link to="/staff" className={secondaryButton}>
          {t('common.cancel')}
        </Link>
      </div>
    </form>
  )
}

function ResetPasswordForm({ id }: { id: number }) {
  const { t } = useTranslation()
  const [password, setPassword] = useState('')

  const reset = useMutation({
    mutationFn: (body: ResetPasswordRequest) => api.post(`/api/staff/${id}/password`, body),
    onSuccess: () => setPassword(''),
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    reset.mutate({ password })
  }

  return (
    <form onSubmit={submit} className="space-y-5 border-t border-blush pt-8">
      <h2 className="text-lg font-semibold">{t('staff.resetTitle')}</h2>
      <Field
        label={t('password.new')}
        type="password"
        autoComplete="new-password"
        required
        hint={`${t('password.hint')} ${t('staff.resetHint')}`}
        value={password}
        onChange={(event) => setPassword(event.target.value)}
        error={fieldError(reset.error, 'password')}
      />
      <FormError error={reset.error} />
      {reset.isSuccess && <p role="status">{t('staff.resetDone')}</p>}
      <button type="submit" className={secondaryButton} disabled={reset.isPending}>
        {t('staff.resetSubmit')}
      </button>
    </form>
  )
}

function Checkbox(props: { label: string; checked: boolean; onChange: (checked: boolean) => void }) {
  return (
    <label className="flex min-h-11 cursor-pointer items-center gap-3">
      <input
        type="checkbox"
        className="size-5 accent-primary"
        checked={props.checked}
        onChange={(event) => props.onChange(event.target.checked)}
      />
      {props.label}
    </label>
  )
}
