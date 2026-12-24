/*
 * Flat bottom tab bar for phones. A short teal indicator marks the active
 * section; green is reserved for the action-needed dot.
 */
export const MobilePillNav = ({ items, activeId, onSelect, className = '' }) => {
  return (
    <nav
      aria-label="Mobile navigation"
      className={`fixed inset-x-0 bottom-0 z-50 border-t border-line bg-surface pb-[env(safe-area-inset-bottom)] md:hidden ${className}`}
    >
      <div
        role="tablist"
        aria-orientation="horizontal"
        className="mx-auto flex h-14 w-full max-w-lg items-stretch"
      >
        {items.map((item) => {
          const isActive = item.id === activeId
          const Icon = item.icon
          const actionCount =
            typeof item.actionCount === 'number' && item.actionCount > 0
              ? item.actionCount
              : 0
          const unreadCount =
            typeof item.unreadCount === 'number' && item.unreadCount > 0
              ? item.unreadCount
              : 0
          const badge = actionCount || unreadCount
          const badgeLabel = badge > 99 ? '99+' : badge
          const label = item.shortLabel ?? item.label

          return (
            <button
              key={item.id}
              type="button"
              role="tab"
              aria-selected={isActive}
              aria-current={isActive ? 'page' : undefined}
              aria-label={
                actionCount
                  ? `${item.label}, ${actionCount} needing action`
                  : unreadCount
                    ? `${item.label}, ${unreadCount} unread`
                    : item.label
              }
              onClick={() => onSelect(item.id)}
              className={`relative flex min-h-12 min-w-0 flex-1 flex-col items-center justify-center gap-0.5 px-1 transition-colors duration-200 ${
                isActive ? 'text-ink' : 'text-ink-muted hover:text-ink'
              }`}
            >
              <span
                aria-hidden="true"
                className={`absolute inset-x-3 top-0 h-[2px] rounded-full bg-accent transition-opacity duration-200 ${
                  isActive ? 'opacity-100' : 'opacity-0'
                }`}
              />

              <span className="relative flex items-center justify-center">
                <Icon
                  className="size-5 shrink-0"
                  strokeWidth={isActive ? 2.25 : 1.75}
                  aria-hidden="true"
                />
                {actionCount > 0 ? (
                  <span
                    aria-hidden="true"
                    className="absolute -right-1.5 -top-0.5 size-2 rounded-full bg-signal ring-2 ring-surface"
                  />
                ) : badge > 0 ? (
                  <span
                    aria-hidden="true"
                    className="absolute -right-3 -top-1.5 flex h-3.5 min-w-3.5 items-center justify-center rounded-[4px] bg-ink px-1 text-[9px] font-bold leading-none text-white ring-2 ring-surface"
                  >
                    {badgeLabel}
                  </span>
                ) : null}
              </span>

              <span className="max-w-full truncate text-[10px] font-semibold leading-none tracking-tight">
                {label}
              </span>
            </button>
          )
        })}
      </div>
    </nav>
  )
}
