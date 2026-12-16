export function QuestionBubble({ children }: { children: string }) {
  return (
    <span className="question-bubble">
      <svg aria-hidden="true" viewBox="0 0 24 24" className="size-6 shrink-0 sm:size-[30px]">
        <path d="M2 20v-7C2 8 6 4 11 3v4c-2.8.7-4 2.5-4 5h4v8zm12 0v-7c0-5 3-9 9-10v4c-3 .7-4 2.5-4 5h4v8z" />
      </svg>
      <span className="min-w-0 break-words whitespace-pre-wrap">{children}</span>
    </span>
  )
}
