import { useQuery } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../api/client'
import type { AssigneeResponse, StaffResponse, TaskRequest, TaskResponse, UpdateTaskRequest } from '../api/schema'
import {
  AttentionLabel,
  Choice,
  dangerButton,
  Dialog,
  Field,
  fieldError,
  FormError,
  LoadError,
  Loading,
  PageTitle,
  primaryButton,
  secondaryButton,
  Select,
  TextArea,
} from '../components/ui'
import { formatDateTime, formatLongDay, today } from '../time'
import { isDue, useOpenTasks, useTaskChange } from './data'

const ROLES: StaffResponse['roles'] = ['RECEPTION', 'DOCTOR', 'NURSE', 'ADMIN']

export function TasksPage({ me }: { me: StaffResponse }) {
  const { t } = useTranslation()
  const [view, setView] = useState<'open' | 'done'>('open')
  const [editing, setEditing] = useState<TaskResponse | 'new'>()
  const open = useOpenTasks()
  const done = useQuery({
    queryKey: ['tasks', 'done'],
    queryFn: () => api.get<TaskResponse[]>('/api/tasks?done=true'),
    enabled: view === 'done',
  })
  const move = useTaskChange((task: TaskResponse) =>
    api.post(`/api/tasks/${task.id}/${task.doneAt ? 'reopen' : 'done'}`),
  )
  const tasks = view === 'open' ? open : done

  return (
    <div className="max-w-3xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <PageTitle>{t('nav.tasks')}</PageTitle>
        <button type="button" className={primaryButton} onClick={() => setEditing('new')}>
          {t('tasks.add')}
        </button>
      </div>
      <Choice
        label={t('tasks.view')}
        value={view}
        onChange={setView}
        options={[
          { value: 'open', label: t('tasks.open') },
          { value: 'done', label: t('tasks.done') },
        ]}
      />
      <FormError error={move.error} />
      {tasks.isPending ? (
        <Loading />
      ) : tasks.isError ? (
        <LoadError error={tasks.error} retry={() => void tasks.refetch()} />
      ) : tasks.data.length === 0 ? (
        <p className="text-muted">{t(view === 'open' ? 'tasks.nothingOpen' : 'tasks.nothingDone')}</p>
      ) : (
        <ul className="divide-y divide-blush rounded-xl border border-blush bg-white">
          {tasks.data.map((task) => (
            <li key={task.id} className="flex flex-wrap items-center justify-between gap-4 px-4 py-3">
              <div className="min-w-0 flex-1 basis-64 space-y-1">
                <p className="font-semibold break-words">{task.title}</p>
                {task.note && <p className="break-words whitespace-pre-wrap">{task.note}</p>}
                <p className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-muted">
                  <span>
                    {t('tasks.for')}:{' '}
                    {task.assignedToName ?? (task.assignedRole ? t(`roles.${task.assignedRole}`) : t('tasks.everyone'))}
                  </span>
                  <span>
                    {t('tasks.from')}: {task.createdByName ?? t('tasks.fromApp')}
                  </span>
                  {isDue(task) ? (
                    <AttentionLabel>
                      {task.dueOn === today() ? t('tasks.dueToday') : t('tasks.overdue', { day: formatLongDay(task.dueOn!) })}
                    </AttentionLabel>
                  ) : (
                    task.dueOn && !task.doneAt && <span>{t('tasks.dueOn', { day: formatLongDay(task.dueOn) })}</span>
                  )}
                  {task.doneAt && (
                    <span>{t('tasks.doneBy', { name: task.doneByName, when: formatDateTime(task.doneAt) })}</span>
                  )}
                </p>
              </div>
              <div className="flex flex-wrap gap-3">
                {!task.doneAt && (task.createdBy === me.id || me.roles.includes('ADMIN')) && (
                  <button type="button" className={secondaryButton} onClick={() => setEditing(task)}>
                    {t('tasks.edit')}
                  </button>
                )}
                <button
                  type="button"
                  className={task.doneAt ? secondaryButton : primaryButton}
                  disabled={move.isPending}
                  onClick={() => move.mutate(task)}
                >
                  {t(task.doneAt ? 'tasks.reopen' : 'tasks.finish')}
                </button>
              </div>
            </li>
          ))}
        </ul>
      )}
      {editing && <TaskForm task={editing === 'new' ? undefined : editing} onClose={() => setEditing(undefined)} />}
    </div>
  )
}

function TaskForm({ task, onClose }: { task?: TaskResponse; onClose: () => void }) {
  const { t } = useTranslation()
  const [title, setTitle] = useState(task?.title ?? '')
  const [note, setNote] = useState(task?.note ?? '')
  const [dueOn, setDueOn] = useState(task?.dueOn ?? '')
  // One select for both: "" is everyone, a role name is that role, a number is one person.
  const [assignee, setAssignee] = useState(String(task?.assignedTo ?? task?.assignedRole ?? ''))
  const [deleting, setDeleting] = useState(false)
  const people = useQuery({
    queryKey: ['tasks', 'assignees'],
    queryFn: () => api.get<AssigneeResponse[]>('/api/tasks/assignees'),
  })
  const save = useTaskChange((body: TaskRequest) => {
    if (!task) return api.post<TaskResponse>('/api/tasks', body)
    const update: UpdateTaskRequest = { task: body, version: task.version }
    return api.put<TaskResponse>(`/api/tasks/${task.id}`, update)
  })
  const remove = useTaskChange(() => api.delete(`/api/tasks/${task?.id}`))
  const errorOf = (field: string) => fieldError(save.error, field) ?? fieldError(save.error, `task.${field}`)

  function submit(event: FormEvent) {
    event.preventDefault()
    const role = ROLES.find((option) => option === assignee)
    save.mutate(
      {
        title,
        note,
        dueOn: dueOn || undefined,
        assignedRole: role,
        assignedTo: assignee && !role ? Number(assignee) : undefined,
      },
      { onSuccess: onClose },
    )
  }

  return (
    <Dialog title={t(task ? 'tasks.editTitle' : 'tasks.newTitle')} onClose={onClose}>
      <form onSubmit={submit} className="space-y-5">
        <Field
          label={t('tasks.title')}
          required
          maxLength={200}
          value={title}
          onChange={(event) => setTitle(event.target.value)}
          error={errorOf('title')}
        />
        <TextArea
          label={t('tasks.note')}
          maxLength={1000}
          hint={t('common.noHealthData')}
          value={note}
          onChange={(event) => setNote(event.target.value)}
          error={errorOf('note')}
        />
        <div className="grid gap-5 sm:grid-cols-2">
          <Select
            label={t('tasks.for')}
            value={assignee}
            onChange={(event) => setAssignee(event.target.value)}
            error={people.error?.message}
          >
            <option value="">{t('tasks.everyone')}</option>
            <optgroup label={t('staff.roles')}>
              {ROLES.map((role) => (
                <option key={role} value={role}>
                  {t(`roles.${role}`)}
                </option>
              ))}
            </optgroup>
            <optgroup label={t('tasks.people')}>
              {task?.assignedTo && !people.data?.some((person) => person.id === task.assignedTo) && (
                <option value={task.assignedTo}>{task.assignedToName}</option>
              )}
              {people.data?.map((person) => (
                <option key={person.id} value={person.id}>
                  {person.name}
                </option>
              ))}
            </optgroup>
          </Select>
          <Field
            label={t('tasks.due')}
            type="date"
            value={dueOn}
            onChange={(event) => setDueOn(event.target.value)}
            error={errorOf('dueOn')}
          />
        </div>
        <FormError error={save.error ?? remove.error} />
        <div className="flex flex-wrap gap-3">
          <button type="submit" className={primaryButton} disabled={save.isPending}>
            {t('common.save')}
          </button>
          {task && (
            <button
              type="button"
              className={dangerButton}
              disabled={remove.isPending}
              onClick={() => (deleting ? remove.mutate(undefined, { onSuccess: onClose }) : setDeleting(true))}
            >
              {t(deleting ? 'tasks.deleteYes' : 'tasks.delete')}
            </button>
          )}
        </div>
      </form>
    </Dialog>
  )
}
