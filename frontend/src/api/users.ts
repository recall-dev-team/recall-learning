import { api } from './client'

export interface MyStudy {
  id: number
  name: string
  role: 'LEADER' | 'MEMBER'
}

export interface Me {
  id: number
  nickname: string
  provider: string
  study: MyStudy | null
}

export async function fetchMe(): Promise<Me> {
  const response = await api.get<Me>('/api/users/me')
  return response.data
}
