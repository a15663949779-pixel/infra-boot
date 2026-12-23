import { ElMessageBox } from 'element-plus'

export async function confirmAction(message, title = '删除确认') {
  try {
    await ElMessageBox.confirm(message, title, { type: 'warning' })
    return true
  } catch {
    return false
  }
}
