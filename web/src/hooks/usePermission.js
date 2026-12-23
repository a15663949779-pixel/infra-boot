import { useUserStore } from '../stores/user'

export function usePermission() {
  const user = useUserStore()
  return (permission) => user.permissions.includes(permission)
}
