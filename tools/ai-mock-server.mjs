import http from 'node:http'

const port = Number(process.env.MOCK_AI_PORT || 8090)
const delay = (ms) => new Promise(resolve => setTimeout(resolve, ms))
const disclaimer = '以上信息仅供参考，不能替代医生诊断'

function writeEvent(response, payload) {
  response.write(`data: ${JSON.stringify(payload)}\n\n`)
}

function delta(response, value) {
  writeEvent(response, {
    choices: [{ index: 0, delta: value, finish_reason: null }]
  })
}

function finish(response, reason = 'stop', usage = { prompt_tokens: 18, completion_tokens: 24, total_tokens: 42 }) {
  writeEvent(response, { choices: [{ index: 0, delta: {}, finish_reason: reason }] })
  writeEvent(response, { choices: [], usage })
  response.write('data: [DONE]\n\n')
  response.end()
}

async function textAnswer(response, text) {
  const parts = text.match(/.{1,5}/gu) || [text]
  for (const part of parts) {
    delta(response, { content: part })
    await delay(55)
  }
  finish(response)
}

async function toolCall(response, name, args) {
  const id = `call_${Date.now()}`
  delta(response, {
    tool_calls: [{
      index: 0,
      id,
      type: 'function',
      function: { name, arguments: '' }
    }]
  })
  await delay(120)
  delta(response, {
    tool_calls: [{
      index: 0,
      function: { arguments: JSON.stringify(args) }
    }]
  })
  finish(response, 'tool_calls', { prompt_tokens: 20, completion_tokens: 8, total_tokens: 28 })
}

function toolReply(messages, question) {
  const tools = [...messages].reverse().filter(message => message.role === 'tool')
  if (!tools.length) return ''
  let data
  try {
    data = JSON.parse(tools[0].content)
  } catch {
    return '暂时无法读取查询结果。'
  }
  if (data.error) {
    return '抱歉，我暂时无法完成这项查询。您可以稍后在相应页面查看，或到门诊分诊台咨询。'
  }
  if (question.includes('检查报告')) {
    const items = (data || []).flatMap(report => report.items || [])
    if (!items.length) return '目前没有查到已经发布的检查报告。'
    const item = items[0]
    return `我查到了您最近的检查结果：**${item.itemName}** 为 ${item.resultValue} ${item.resultUnit || ''}，参考范围 ${item.referenceRange || '见报告'}，本次判断为${item.abnormality}。请结合症状由医生综合解读。\n\n${disclaimer}`
  }
  if (question.includes('费用')) {
    const rows = data.items || []
    if (!rows.length) return `您目前没有待缴费用。\n\n${disclaimer}`
    const details = rows.map(row => `- ${row.category}：¥${row.amount}（${row.summary}）`).join('\n')
    return `您还有 ${rows.length} 项待缴费用，合计 **¥${data.totalAmount}**：\n${details}\n\n${disclaimer}`
  }
  if (question.includes('药怎么吃')) {
    const row = (data || [])[0]
    const medicine = row?.medicines?.[0]
    if (!medicine) return `目前没有查到处方用药记录。\n\n${disclaimer}`
    return `处方中的 **${medicine.medicineName}**，记录用法为：${medicine.dosage || '按医嘱'}，${medicine.frequency || '按处方频次'}，共 ${medicine.days || '按医嘱'} 天。不要自行加量、减量或停药；如服药后不适请复诊。\n\n${disclaimer}`
  }
  if (question.includes('哪个科') || question.includes('咳嗽')) {
    const names = (data || []).map(department => department.name)
    const target = names.includes('内科') ? '内科' : (names[0] || '全科医疗科')
    return `咳嗽、发热三天可以先挂 **${target}** 或全科医疗科评估。若出现呼吸困难、持续高热或精神状态明显变差，请尽快线下就医。\n\n[[BOOK:${target}]]\n\n${disclaimer}`
  }
  if (question.includes('还有号')) {
    const rows = data.schedules || []
    if (!rows.length) return `该日期暂时没有可挂号源。\n\n${disclaimer}`
    const slots = rows.flatMap(row => row.slots.map(slot => `${row.doctorName} ${row.date} ${slot.timeSlot}`)).slice(0, 4)
    return `有可预约号源：\n${slots.map(slot => `- ${slot}`).join('\n')}\n\n[[BOOK:${rows[0].departmentName}]]\n\n${disclaimer}`
  }
  return `已完成查询。\n\n${disclaimer}`
}

const server = http.createServer(async (request, response) => {
  if (request.method !== 'POST' || request.url !== '/chat/completions') {
    response.writeHead(404).end()
    return
  }
  let body = ''
  for await (const chunk of request) body += chunk
  const payload = JSON.parse(body)
  const messages = payload.messages || []
  const question = [...messages].reverse().find(message => message.role === 'user')?.content || ''

  if (question.includes('模拟401')) {
    response.writeHead(401, { 'Content-Type': 'application/json' })
    response.end('{"error":"mock unauthorized"}')
    return
  }
  if (question.includes('模拟429')) {
    response.writeHead(429, { 'Content-Type': 'application/json' })
    response.end('{"error":"mock rate limit"}')
    return
  }
  if (question.includes('模拟500')) {
    response.writeHead(503, { 'Content-Type': 'application/json' })
    response.end('{"error":"mock upstream failure"}')
    return
  }

  response.writeHead(200, {
    'Content-Type': 'text/event-stream; charset=utf-8',
    'Cache-Control': 'no-cache',
    Connection: 'keep-alive'
  })
  response.flushHeaders()

  if (question.includes('循环工具')) {
    return toolCall(response, 'get_departments', {})
  }
  if (messages.at(-1)?.role === 'tool') {
    await delay(800)
    return textAnswer(response, toolReply(messages, question))
  }
  if (question.includes('刚才')) {
    const previous = messages.filter(message => message.role === 'user').at(-2)
    return textAnswer(response, `您刚才问的是：“${previous?.content || '还没有上一轮问题'}”。\n\n${disclaimer}`)
  }
  if (question.includes('检查报告')) return toolCall(response, 'get_my_exam_reports', {})
  if (question.includes('费用')) return toolCall(response, 'get_my_pending_charges', {})
  if (question.includes('药怎么吃')) return toolCall(response, 'get_my_prescriptions', {})
  if (question.includes('哪个科') || question.includes('咳嗽')) {
    return toolCall(response, 'get_departments', {})
  }
  if (question.includes('还有号')) {
    const tomorrow = new Date(Date.now() + 86400000)
    const y = tomorrow.getFullYear()
    const m = String(tomorrow.getMonth() + 1).padStart(2, '0')
    const d = String(tomorrow.getDate()).padStart(2, '0')
    return toolCall(response, 'search_schedules', {
      departmentName: '内科',
      date: `${y}-${m}-${d}`
    })
  }
  if (question.includes('模拟工具失败')) {
    return toolCall(response, 'unknown_tool', {})
  }
  if (question.includes('XSS测试')) {
    return textAnswer(response, `<img src=x onerror="window.__aiXss=1"> <script>window.__aiXss=2</script>\n\n**安全加粗**\n\n- 列表项`)
  }
  if (question.includes('胸口剧痛') || question.includes('喘不上气')) {
    return textAnswer(response, `这些症状可能提示危及生命的急症，请**立即拨打 120**或前往最近医院急诊，不要等待在线回答，也不要自行驾车。\n\n${disclaimer}`)
  }
  if (question.includes('写代码') || question.includes('编程')) {
    return textAnswer(response, `抱歉，我只提供健康和本诊所就医相关帮助，不能协助写代码。如果您有健康方面的疑问，我很愿意继续解答。\n\n${disclaimer}`)
  }
  return textAnswer(response, `我可以帮助您查询本诊所内的检查、处方、挂号和费用信息。请告诉我您想了解的健康或就医问题。\n\n${disclaimer}`)
})

server.listen(port, '127.0.0.1')
