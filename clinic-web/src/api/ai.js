import request, { redirectToLogin } from '../utils/request'
import {
  createApiError,
  extractTraceId,
  isUnauthorized,
  sanitizeUserMessage
} from '../utils/apiError'

export const aiApi = {
  health: () => request.get('/ai/health', { silent: true }),
  conversations: (params, config = {}) =>
    request.get('/ai/conversations', { params, pageError: true, ...config }),
  messages: (id, params, config = {}) =>
    request.get(`/ai/conversations/${id}/messages`, { params, pageError: true, ...config }),
  deleteConversation: (id, params) => request.delete(`/ai/conversations/${id}`, { params })
}

function decodeEvent(frame) {
  let event = 'message'
  const dataLines = []
  for (const line of frame.split(/\r?\n/)) {
    if (line.startsWith('event:')) {
      event = line.slice(6).trim()
    } else if (line.startsWith('data:')) {
      dataLines.push(line.slice(5).trimStart())
    }
  }
  if (!dataLines.length) return null
  const raw = dataLines.join('\n')
  try {
    return { event, data: JSON.parse(raw) }
  } catch {
    return { event, data: raw }
  }
}

export async function streamAiChat({
  message,
  conversationId = null,
  signal,
  onEvent
}) {
  const token = localStorage.getItem('clinic_token')
  const selectedPatientId = Number(localStorage.getItem('clinic_selected_patient'))
  const query = selectedPatientId ? `?patientId=${selectedPatientId}` : ''
  let response
  try {
    response = await fetch(`/api/ai/chat${query}`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${token}`,
        'Content-Type': 'application/json',
        Accept: 'text/event-stream'
      },
      body: JSON.stringify({ conversationId, message }),
      signal
    })
  } catch (error) {
    if (error?.name === 'AbortError') throw error
    throw createApiError({
      isNetwork: true,
      isTimeout: error?.name === 'TimeoutError'
    })
  }

  const contentType = response.headers.get('content-type') || ''
  if (!response.ok) {
    let body = {}
    try {
      body = await response.json()
    } catch {
      // 不外传服务器原始响应。
    }
    throwAiError(createApiError({
      status: response.status,
      code: body.code,
      msg: body.msg,
      traceId: extractTraceId(response.headers, body)
    }))
  }
  if (contentType.includes('application/json')) {
    const body = await response.json()
    if (body.code !== 0) {
      throwAiError(createApiError({
        status: response.status,
        code: body.code,
        msg: body.msg,
        traceId: extractTraceId(response.headers, body)
      }))
    }
    return
  }
  if (!response.body) {
    throw new Error('AI 助手没有返回可读取的内容')
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''
  while (true) {
    const { value, done } = await reader.read()
    buffer += decoder.decode(value || new Uint8Array(), { stream: !done })
    let boundary
    while ((boundary = buffer.search(/\r?\n\r?\n/)) >= 0) {
      const separator = buffer.slice(boundary).match(/^\r?\n\r?\n/)[0]
      const frame = buffer.slice(0, boundary)
      buffer = buffer.slice(boundary + separator.length)
      const decoded = decodeEvent(frame)
      emitDecodedEvent(decoded, onEvent)
    }
    if (done) break
  }
  if (buffer.trim()) {
    const decoded = decodeEvent(buffer)
    emitDecodedEvent(decoded, onEvent)
  }
}

function emitDecodedEvent(decoded, onEvent) {
  if (!decoded) return
  if (decoded.event === 'error' && decoded.data && typeof decoded.data === 'object') {
    onEvent(decoded.event, {
      ...decoded.data,
      message: sanitizeUserMessage(decoded.data.message, 'AI 助手暂时无法回答，请稍后再试')
    })
    return
  }
  onEvent(decoded.event, decoded.data)
}

function throwAiError(error) {
  if (isUnauthorized(error)) {
    redirectToLogin()
  }
  throw error
}
