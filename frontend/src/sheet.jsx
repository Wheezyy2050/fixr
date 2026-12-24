import { useEffect, useId, useRef } from 'react'
import { X } from 'lucide-react'
import { IconButton } from './ui'

/* Slide-over panel from the right edge. Full height on phones. */
export default function Sheet({ open, onClose, title, children }) {
  const ref = useRef(null)
  const titleId = useId()

  useEffect(() => {
    const dialog = ref.current
    if (!dialog) return
    if (open && !dialog.open) dialog.showModal()
    if (!open && dialog.open) dialog.close()
  }, [open])

  return (
    <dialog
      ref={ref}
      onClose={onClose}
      aria-labelledby={titleId}
      className="m-0 ml-auto h-dvh max-h-none w-full max-w-md border-l border-line bg-surface p-0 text-ink backdrop:bg-ink/60"
    >
      {open && (
        <div className="flex h-full flex-col slide-up-fade">
          <div className="flex items-center justify-between gap-3 border-b border-line bg-surface px-4 py-2.5 md:px-6">
            <h2 id={titleId} className="min-w-0 truncate text-lg font-bold tracking-tight">
              {title}
            </h2>
            <IconButton label="Close" onClick={onClose}>
              <X className="size-5" aria-hidden="true" />
            </IconButton>
          </div>
          <div className="flex-1 overflow-y-auto px-4 py-4 pb-[max(1rem,env(safe-area-inset-bottom))] md:px-6 md:py-6">
            {children}
          </div>
        </div>
      )}
    </dialog>
  )
}