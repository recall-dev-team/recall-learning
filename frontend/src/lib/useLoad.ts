import { useEffect, useState } from 'react'

export type LoadState<T> = { kind: 'loading' } | { kind: 'error'; error: unknown } | { kind: 'loaded'; data: T }

/**
 * 화면을 열 때 한 번 불러옵니다. `load`는 useCallback으로 고정하거나 컴포넌트 밖 함수를 넘깁니다.
 * `load`가 바뀌면 다시 불러오고, 늦게 온 이전 응답은 버립니다.
 */
export function useLoad<T>(load: () => Promise<T>) {
  const [result, setResult] = useState<{ load: () => Promise<T>; state: LoadState<T> } | null>(null)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let cancelled = false
    load().then(
      (data) => !cancelled && setResult({ load, state: { kind: 'loaded', data } }),
      (error: unknown) => !cancelled && setResult({ load, state: { kind: 'error', error } }),
    )
    return () => {
      cancelled = true
    }
  }, [load, attempt])

  const state: LoadState<T> = result?.load === load ? result.state : { kind: 'loading' }
  const retry = () => {
    setResult(null)
    setAttempt((count) => count + 1)
  }
  return { state, retry }
}
