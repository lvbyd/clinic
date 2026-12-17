import request from '../utils/request'

export const aiApi = {
  health: () => request.get('/ai/health', { silent: true }),
  conversations: (params) => request.get('/ai/conversations', { params }),
  messages: (id, params) => request.get(`/ai/conversations/${id}/messages`, { params }),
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
  const response = await fetch(`/api/ai/chat${query}`, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': 'application/json',
      Accept: 'text/event-stream'
    },
    body: JSON.stringify({ conversationId, message }),
    signal
  })

  const contentType = response.headers.get('content-type') || ''
  if (!response.ok) {
    let messageText = 'AI 助手暂时无法连接，请稍后再试'
    try {
      const body = await response.json()
      messageText = body.msg || messageText
    } catch {
      // 不外传服务器原始响应。
    }
    throw new Error(messageText)
  }
  if (contentType.includes('application/json')) {
    const body = await response.json()
    if (body.code !== 0) {
      throw new Error(body.msg || 'AI 助手暂时不可用')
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
      if (decoded) onEvent(decoded.event, decoded.data)
    }
    if (done) break
  }
  if (buffer.trim()) {
    const decoded = decodeEvent(buffer)
    if (decoded) onEvent(decoded.event, decoded.data)
  }
}
