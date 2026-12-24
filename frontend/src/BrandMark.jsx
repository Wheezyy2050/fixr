/*
 * The Fixr mark: an F built from three tool-flat strokes inside a faceted
 * hexagon. Pure inline SVG so it stays crisp offline and at any size.
 */
export default function BrandMark({ className = '', animated = false, title = null }) {
  return (
    <svg
      viewBox="0 0 48 48"
      fill="none"
      className={className}
      role={title ? 'img' : undefined}
      aria-hidden={title ? undefined : 'true'}
    >
      {title && <title>{title}</title>}
      <g className={animated ? 'brand-draw' : undefined}>
        <path
          d="M24 3.5 41.5 13.6v20.8L24 44.5 6.5 34.4V13.6L24 3.5Z"
          stroke="currentColor"
          strokeWidth="2.4"
          strokeLinejoin="round"
        />
        <path
          d="M16.5 16.5h15"
          stroke="currentColor"
          strokeWidth="3.2"
          strokeLinecap="round"
        />
        <path
          d="M16.5 16.5v15"
          stroke="currentColor"
          strokeWidth="3.2"
          strokeLinecap="round"
        />
        <path
          d="M16.5 24h10"
          stroke="currentColor"
          strokeWidth="3.2"
          strokeLinecap="round"
        />
      </g>
    </svg>
  )
}
