export function ChatIllustration({ className, complete = false }: { className: string; complete?: boolean }) {
  return (
    <svg aria-hidden="true" viewBox={complete ? '56 -3 266 137' : '56 -3 266 113'} fill="none" strokeLinecap="round" className={className}>
      <g transform="translate(4 4)">
        <g transform="rotate(-9 145 48)">
          <path className="fill-chat-indigo" d="M105 42a40 40 0 0 1 40-40h25a40 40 0 0 1 0 80h-41l-21 9 4-24z" />
          <g className="fill-chat-ink">
            <circle cx="143" cy="33" r="4" />
            <circle cx="171" cy="33" r="4" />
          </g>
          <path d="M149 47q9 9 18 0" className="stroke-chat-ink" strokeWidth="4" />
        </g>
        <g transform="rotate(8 235 56)">
          <path className="fill-chat-mint" d="M187 56a34 34 0 0 1 34-34h20a34 34 0 0 1 34 34l-3 19 5 14-20-3h-38q-32 0-32-30" />
          <path d="M214 51q5-9 10 0m15 0q5-9 10 0m-24 12q6 6 12 0" className="stroke-correct" strokeWidth="3.5" />
        </g>
        <path d="M78 24l-11-6M76 40H59m227-30 6-9m7 23 13-5" className="stroke-chat-spark" strokeWidth="5" />
      </g>
      {complete && (
        <g className="origin-center motion-safe:animate-verdict">
          <circle cx="189" cy="102" r="26" className="fill-correct stroke-correct-soft" strokeWidth="5" />
          <path d="m178 102 8 8 15-17" className="stroke-card" strokeWidth="6" strokeLinejoin="round" />
        </g>
      )}
    </svg>
  )
}
