import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../api/client'
import type { TaskResponse } from '../api/schema'
import { today } from '../time'

const REFRESH_MS = 60_000

/** Every member of staff has tasks, so this needs no check of roles. */
export function useOpenTasks() {
  return useQuery({
    queryKey: ['tasks'],
    queryFn: () => api.get<TaskResponse[]>('/api/tasks'),
    refetchInterval: REFRESH_MS,
  })
}

export function useTaskChange<Input>(change: (input: Input) => Promise<unknown>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: change,
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['tasks'] }),
  })
}

export function isDue(task: TaskResponse): boolean {
  return task.doneAt === null && task.dueOn !== null && task.dueOn <= today()
}
