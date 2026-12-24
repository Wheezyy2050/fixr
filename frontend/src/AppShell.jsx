import { LogOut } from 'lucide-react'
import BrandMark from './BrandMark'
import { MobilePillNav } from './components/navigation/MobilePillNav'
import NotificationBell from './NotificationBell'
import { IconButton } from './ui'

const ROLE_LABEL = { ADMIN: 'Admin', CUSTOMER: 'Customer', PROVIDER: 'Provider' }

function initialsOf(me) {
  const source = me.fullName?.trim() || me.email || 'Fixr'
  const parts = source.split(/[\s@._-]+/).filter(Boolean)
  const first = parts[0]?.[0] ?? 'F'
  const second = parts[1]?.[0] ?? ''
  return (first + second).toUpperCase()
}

/* Tiny single count in the nav bar. Green dot only for trade-matching actions. */
function NavBadge({ item }) {
  const actionCount = item.actionCount > 0 ? item.actionCount : 0
  const count = item.count > 0 ? item.count : item.unreadCount > 0 ? item.unreadCount : 0
  const show = actionCount || count
  if (!show) return null
  const label = actionCount || count
  return (
    <span
      aria-hidden="true"
      className={`inline-flex shrink-0 items-center gap-1 rounded-sm px-1.5 py-0.5 text-[10px] font-semibold tabular-nums leading-none ${
        actionCount
          ? 'bg-signal-soft text-signal ring-1 ring-signal/25'
          : 'bg-surface-soft text-ink-muted ring-1 ring-line'
      }`}
    >
      {actionCount > 0 && <span className="size-1.5 rounded-full bg-signal" />}
      {label > 99 ? '99+' : label}
    </span>
  )
}

export default function AppShell({
  me,
  onLogout,
  nav,
  mobileNav,
  active,
  onChange,
  hideMobileNav = false,
  children,
}) {
  /* Mobile can show a shorter subset than the desktop sidebar. */
  const bottomNav = mobileNav ?? nav
  const showMobileNav = Boolean(bottomNav) && !hideMobileNav
  const role = ROLE_LABEL[me.role] ?? me.role
  /* Single identity: real name, falling back to email. Never conflicting strings. */
  const identity = me.fullName?.trim() || me.email || 'Fixr'

  return (
    <div className="min-h-dvh bg-canvas text-ink">
      <header className="sticky top-0 z-30 border-b border-line bg-surface pt-[env(safe-area-inset-top)]">
        <div className="flex h-16 items-center justify-between gap-3 px-4 md:px-6">
          <div className="flex min-w-0 items-center gap-2.5">
            <span className="grid size-9 shrink-0 place-items-center rounded-md bg-ink text-white">
              <BrandMark className="size-6" />
            </span>
            <span className="font-semibold text-base tracking-tight">Fixr</span>
          </div>

          <div className="flex min-w-0 items-center gap-2">
            <div className="hidden min-w-0 items-center gap-2.5 sm:flex">
              <span
                aria-hidden="true"
                className="grid size-9 shrink-0 place-items-center rounded-md bg-ink text-white font-semibold text-xs"
              >
                {initialsOf(me)}
              </span>
              <p className="min-w-0 max-w-32 truncate text-sm font-medium leading-tight">
                {identity}
              </p>
              <span className="hidden text-[11px] text-ink-muted sm:inline">
                {role}
              </span>
            </div>

            {me.role !== 'ADMIN' && <NotificationBell key={me.id ?? me.email} role={me.role} />}
            <IconButton label="Log out" onClick={onLogout}>
              <LogOut className="size-5" aria-hidden="true" />
            </IconButton>
          </div>
        </div>
      </header>

      <div className="md:flex">
        {nav && (
          <aside className="hidden border-r border-line bg-surface md:sticky md:top-16 md:block md:h-[calc(100dvh-4rem)] md:w-[220px] md:shrink-0">
            <nav aria-label="Main" className="space-y-1 p-3">
              <p className="px-3 pb-2 pt-2 text-[11px] font-medium tracking-[0.08em] text-ink-muted">
                Workspace
              </p>
              {nav.map((item) => {
                const isActive = active === item.id
                return (
                  <button
                    key={item.id}
                    type="button"
                    onClick={() => onChange(item.id)}
                    aria-current={isActive ? 'page' : undefined}
                    className={`group relative flex min-h-12 w-full items-center gap-3 rounded-sm px-3 text-left text-sm transition-[background-color,color,transform] duration-200 ${isActive ? 'bg-surface-soft font-semibold text-ink' : 'font-medium text-ink-muted hover:translate-x-0.5 hover:bg-surface-soft hover:text-ink'}`}
                  >
                    <span
                      aria-hidden="true"
                      className={`absolute inset-y-2 start-0 w-[2px] origin-center rounded-full bg-accent transition-[opacity,transform] duration-200 ${isActive ? 'scale-y-100 opacity-100' : 'scale-y-0 opacity-0'}`}
                    />
                    <span className={`grid size-8 shrink-0 place-items-center rounded-sm transition-colors duration-200 ${isActive ? 'bg-ink text-white' : 'bg-surface text-ink-muted group-hover:text-ink'}`}>
                      <item.Icon className="size-[18px]" aria-hidden="true" />
                    </span>
                    <span className="min-w-0 flex-1 truncate">{item.label}</span>
                    <NavBadge item={item} />
                  </button>
                )
              })}
            </nav>
          </aside>
        )}

        <main
          className={`min-w-0 flex-1 px-4 pt-4 md:px-6 md:pt-6 ${
            showMobileNav
              ? 'pb-[calc(var(--bottom-nav-height)+env(safe-area-inset-bottom)+1.5rem)] md:pb-6'
              : 'pb-6'
          }`}
        >
          <div className="mx-auto max-w-[960px]">{children}</div>
        </main>
      </div>

      {showMobileNav && (
        <MobilePillNav
          items={bottomNav.map((item) => ({
            id: item.id,
            label: item.label,
            shortLabel: item.shortLabel,
            icon: item.Icon,
            actionCount: item.actionCount,
            unreadCount: item.unreadCount,
          }))}
          activeId={active}
          onSelect={onChange}
        />
      )}
    </div>
  )
}
