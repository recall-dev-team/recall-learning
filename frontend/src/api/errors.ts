import { isAxiosError } from 'axios'

/**
 * 서버 오류 응답 `{ code, message, details }`를 화면에서 한 형식으로 다룹니다 (docs/API_SPEC.md "오류 응답").
 *
 * - 화면은 기본으로 `message`를 보여 줍니다. 서버가 사용자에게 보여 줄 문장으로 보냅니다.
 * - 화면 동작이 달라질 때만 `code`로 분기합니다. 코드 목록의 정본은 백엔드의 `GlobalErrorCode`와 도메인별 `*ErrorCode`입니다.
 * - `status`가 0이면 서버에 닿지 못한 경우(네트워크 오류, 백엔드가 꺼짐)입니다.
 */
export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly details: unknown[]

  constructor(status: number, code: string, message: string, details: unknown[] = []) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.details = details
  }
}

/** 프론트에서만 쓰는 코드입니다. 서버 응답에 `code`가 없을 때 붙입니다. */
export const CLIENT_ERROR_CODE = {
  NETWORK_ERROR: 'NETWORK_ERROR',
  UNKNOWN_ERROR: 'UNKNOWN_ERROR',
} as const

interface ErrorBody {
  code?: unknown
  message?: unknown
  details?: unknown
}

export function toApiError(error: unknown): ApiError {
  if (error instanceof ApiError) {
    return error
  }
  if (isAxiosError(error)) {
    if (!error.response) {
      return new ApiError(0, CLIENT_ERROR_CODE.NETWORK_ERROR, '서버에 연결할 수 없습니다. 잠시 후 다시 시도해 주세요.')
    }
    const body = (error.response.data ?? {}) as ErrorBody
    if (typeof body.code === 'string') {
      return new ApiError(
        error.response.status,
        body.code,
        typeof body.message === 'string' ? body.message : '요청을 처리하지 못했습니다.',
        Array.isArray(body.details) ? body.details : [],
      )
    }
    return new ApiError(error.response.status, CLIENT_ERROR_CODE.UNKNOWN_ERROR, '요청을 처리하지 못했습니다.')
  }
  return new ApiError(0, CLIENT_ERROR_CODE.UNKNOWN_ERROR, '알 수 없는 오류가 발생했습니다.')
}
