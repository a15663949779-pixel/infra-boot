import { onScopeDispose, ref } from 'vue'
import { createLatestTask } from '../utils/latestTask'

export function useLatestTask() {
  const pending = ref(false)
  const task = createLatestTask((value) => { pending.value = value })
  onScopeDispose(task.dispose)
  return { ...task, pending }
}
