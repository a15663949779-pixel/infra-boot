// Only the most recent request may update a view, including its loading state.
export function createLatestTask(onPending = () => {}) {
  let version = 0
  let disposed = false
  return {
    async run(request, apply) {
      if (disposed) return false
      const current = ++version
      onPending(true)
      try {
        const result = await request()
        if (disposed || current !== version) return false
        await apply(result)
        return true
      } catch {
        // API failures are reported by the shared request interceptor.
        return false
      } finally {
        if (!disposed && current === version) onPending(false)
      }
    },
    invalidate() {
      version++
      onPending(false)
    },
    dispose() {
      disposed = true
      version++
    }
  }
}
