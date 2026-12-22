export function formatDateTime(value?: string | null, full = false): string {
  if (!value) return '—'
  const normalized = value.replace('T', ' ').replace(/\.\d+$/, '').slice(0, 19)
  const [datePart, timePart = '00:00:00'] = normalized.split(' ')
  const [year, month, day] = (datePart || '').split('-')
  const [hour, minute, second] = timePart.split(':')
  if (!year || !month || !day) return value
  const date = full ? `${year}-${month}-${day}` : `${month}-${day}`
  return `${date} ${hour}:${minute}${full ? `:${second}` : ''}`
}

export function formatDate(value?: string | null): string {
  if (!value) return '—'
  return value.replace('T', ' ').slice(0, 10)
}

export function formatDuration(ms: number): string {
  if (!Number.isFinite(ms) || ms < 0) return '—'
  if (ms < 1000) return `${Math.round(ms)} ms`
  if (ms < 60_000) return `${(ms / 1000).toFixed(1)} s`
  return `${Math.floor(ms / 60_000)} min ${Math.round((ms % 60_000) / 1000)} s`
}

export function formatNumber(value: number): string {
  return new Intl.NumberFormat('zh-CN').format(value)
}

export function maskTarget(target: string): string {
  if (!target) return '—'
  if (target.includes('@')) {
    const [name, domain] = target.split('@')
    const visible = name.slice(0, 2)
    return `${visible}${'*'.repeat(Math.max(2, name.length - 2))}@${domain}`
  }
  if (/^https?:\/\//i.test(target)) {
    try {
      const url = new URL(target)
      return `${url.host}/•••`
    } catch {
      return '•••'
    }
  }
  return target.length > 8 ? `${target.slice(0, 4)}•••${target.slice(-2)}` : '•••'
}

export function relativeTime(value?: string | null): string {
  if (!value) return '—'
  const time = new Date(value.replace(' ', 'T')).getTime()
  if (Number.isNaN(time)) return formatDateTime(value)
  const minutes = Math.round((Date.now() - time) / 60_000)
  if (minutes < 1) return '刚刚'
  if (minutes < 60) return `${minutes} 分钟前`
  const hours = Math.round(minutes / 60)
  if (hours < 24) return `${hours} 小时前`
  return `${Math.round(hours / 24)} 天前`
}

export function channelTargetPlaceholder(channel: string): string {
  if (channel === 'EMAIL') return 'radar@example.com'
  if (channel === 'WEBHOOK') return 'https://hooks.example.com/radar'
  return 'https://open.feishu.cn/open-apis/bot/v2/hook/...'
}
