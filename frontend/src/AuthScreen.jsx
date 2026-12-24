import {
  ArrowRight,
  Eye,
  EyeOff,
  Home,
  Lock,
  Mail,
  RotateCcw,
  UserRound,
  Wrench,
} from 'lucide-react'
import BrandMark from './BrandMark'
import { Alert, Button, IconButton, Input, SegmentedControl, Spinner } from './ui'

const ROLES = [
  { value: 'CUSTOMER', label: 'Customer', hint: 'I need a job done', Icon: Home },
  { value: 'PROVIDER', label: 'Provider', hint: 'I offer a trade', Icon: Wrench },
]

function IconField({ id, Icon, label, trailing, hint, children }) {
  return (
    <div className="block">
      <label htmlFor={id} className="mb-1.5 block text-sm font-medium text-ink">
        {label}
      </label>
      <div className="relative block">
        <Icon
          className="pointer-events-none absolute start-3 top-1/2 size-5 -translate-y-1/2 text-ink-muted"
          aria-hidden="true"
        />
        {children}
        {trailing}
      </div>
      {hint && <p className="mt-1.5 block text-sm text-ink-muted">{hint}</p>}
    </div>
  )
}

export default function AuthScreen({
  mode,
  onModeChange,
  form,
  onChange,
  onRoleChange,
  onSubmit,
  loading,
  error,
  notice,
  expired,
  onDismissExpired,
  showPassword,
  onTogglePassword,
  onReplayIntro,
}) {
  const registering = mode === 'register'

  return (
    <div className="min-h-dvh bg-canvas">
      {/* Brand header */}
      <div className="px-4 py-8 sm:px-6 lg:px-8">
        <div className="flex items-center gap-2">
          <BrandMark className="size-8 text-ink" />
          <span className="font-bold text-xl tracking-tight">Fixr<span className="text-accent">.</span></span>
        </div>
        <p className="mt-3 text-sm text-ink-muted">
          Local trades. Booked in minutes.
        </p>
      </div>

      {/* Form panel */}
      <main className="px-4 py-6 sm:px-6 lg:py-10 lg:px-8">
        <div className="mx-auto w-full max-w-[440px]">
          <div className="rounded-md border border-line bg-surface p-6">
            <div className="space-y-1">
              <p className="text-sm font-medium text-ink-muted">
                {registering ? 'Join Fixr' : 'Welcome back'}
              </p>
              <h2 className="text-2xl font-bold tracking-tight">
                {registering ? 'Create your account' : 'Log in to your account'}
              </h2>
              <p className="mt-1 text-sm leading-6 text-ink-muted">
                {registering
                  ? 'One account for posting jobs or offering your trade.'
                  : 'Pick up where you left off.'}
              </p>
            </div>

            <SegmentedControl
              className="mt-6"
              label="Log in or sign up"
              value={mode}
              onChange={onModeChange}
              options={[
                { value: 'login', label: 'Log in' },
                { value: 'register', label: 'Sign up' },
              ]}
            />

            <form onSubmit={onSubmit} className="mt-6 space-y-5">
              {registering && (
                <>
                  <IconField id="full-name" Icon={UserRound} label="Full name">
                    <Input
                      id="full-name"
                      name="fullName"
                      className="ps-12"
                      autoComplete="name"
                      value={form.fullName}
                      onChange={onChange}
                      required
                    />
                  </IconField>

                  <fieldset className="space-y-2">
                    <legend className="mb-1.5 text-sm font-medium text-ink">
                      I'm signing up as
                    </legend>
                    <div className="grid grid-cols-2 gap-2">
                      {ROLES.map(({ value, label, hint, Icon }) => {
                        const active = form.role === value
                        return (
                          <button
                            key={value}
                            type="button"
                            aria-pressed={active}
                            onClick={() => onRoleChange(value)}
                            className={`flex min-h-12 flex-col items-start gap-1 rounded-sm border p-3 text-left transition-colors duration-200 ${
                              active
                                ? 'border-ink bg-surface-soft'
                                : 'border-control bg-surface hover:border-ink/40 hover:bg-surface-soft'
                            }`}
                          >
                            <span className="flex items-center gap-1.5 text-sm font-medium text-ink">
                              <Icon className="size-4" aria-hidden="true" />
                              {label}
                            </span>
                            <span className="text-xs leading-4 text-ink-muted">{hint}</span>
                          </button>
                        )
                      })}
                    </div>
                  </fieldset>
                </>
              )}

              <IconField id="email" Icon={Mail} label="Email">
                <Input
                  id="email"
                  name="email"
                  className="ps-12"
                  type="email"
                  inputMode="email"
                  autoComplete="email"
                  value={form.email}
                  onChange={onChange}
                  required
                />
              </IconField>

              <IconField
                id="password"
                Icon={Lock}
                label="Password"
                trailing={
                  <IconButton
                    ghost
                    wrapperClassName="absolute right-0 top-0"
                    label={showPassword ? 'Hide password' : 'Show password'}
                    aria-pressed={showPassword}
                    onClick={onTogglePassword}
                  >
                    {showPassword ? (
                      <EyeOff className="size-5" aria-hidden="true" />
                    ) : (
                      <Eye className="size-5" aria-hidden="true" />
                    )}
                  </IconButton>
                }
              >
                <Input
                  id="password"
                  name="password"
                  className="ps-12 pe-12"
                  type={showPassword ? 'text' : 'password'}
                  autoComplete={registering ? 'new-password' : 'current-password'}
                  value={form.password}
                  onChange={onChange}
                  minLength={registering ? 8 : undefined}
                  required
                />
              </IconField>

              {expired && (
                <Alert tone="info">
                  <span className="flex flex-wrap items-center justify-between gap-2">
                    Session expired. Please log in again.
                    <button
                      type="button"
                      onClick={onDismissExpired}
                      className="font-medium underline underline-offset-4"
                    >
                      Dismiss
                    </button>
                  </span>
                </Alert>
              )}
              {notice && <Alert tone="info">{notice}</Alert>}
              {error && <Alert>{error}</Alert>}

              <Button
                type="submit"
                variant="accent"
                className="w-full"
                aria-busy={loading}
                disabled={loading}
              >
                {loading ? (
                  <>
                    <Spinner />
                    One moment…
                  </>
                ) : (
                  <>
                    {registering ? 'Create account' : 'Log in'}
                    <ArrowRight className="size-4" aria-hidden="true" />
                  </>
                )}
              </Button>
            </form>
          </div>

          <div className="mt-6 flex flex-wrap items-center justify-center gap-x-4 gap-y-1 text-center">
            <button
              type="button"
              onClick={onReplayIntro}
              className="inline-flex min-h-12 items-center gap-1.5 text-sm font-medium text-ink-muted transition-colors duration-200 hover:text-ink"
            >
              <RotateCcw className="size-4" aria-hidden="true" />
              Replay intro
            </button>
            <span aria-hidden="true" className="hidden h-4 w-px bg-line sm:block" />
            <p className="text-xs text-ink-muted">Your session stays in this tab.</p>
          </div>
        </div>
      </main>
    </div>
  )
}
