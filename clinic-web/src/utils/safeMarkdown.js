export function escapeHtml(value) {
  return String(value ?? '')
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;')
}

function renderInline(value) {
  return value
    .replace(/`([^`\n]+)`/g, '<code>$1</code>')
    .replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
}

export function renderSafeMarkdown(value) {
  const withoutMarkers = String(value ?? '').replace(/\[\[BOOK:[^\]]+\]\]/g, '')
  const lines = escapeHtml(withoutMarkers).replace(/\r\n?/g, '\n').split('\n')
  const html = []
  let listType = ''
  let inCode = false
  let codeLines = []

  function closeList() {
    if (listType) {
      html.push(`</${listType}>`)
      listType = ''
    }
  }

  for (const line of lines) {
    if (/^\s*```/.test(line)) {
      closeList()
      if (inCode) {
        html.push(`<pre><code>${codeLines.join('\n')}</code></pre>`)
        codeLines = []
        inCode = false
      } else {
        inCode = true
      }
      continue
    }
    if (inCode) {
      codeLines.push(line)
      continue
    }

    const unordered = line.match(/^\s*[-*]\s+(.+)$/)
    const ordered = line.match(/^\s*\d+\.\s+(.+)$/)
    if (unordered) {
      if (listType !== 'ul') {
        closeList()
        html.push('<ul>')
        listType = 'ul'
      }
      html.push(`<li>${renderInline(unordered[1])}</li>`)
      continue
    }
    if (ordered) {
      if (listType !== 'ol') {
        closeList()
        html.push('<ol>')
        listType = 'ol'
      }
      html.push(`<li>${renderInline(ordered[1])}</li>`)
      continue
    }
    closeList()
    if (!line.trim()) {
      continue
    }
    html.push(`<p>${renderInline(line)}</p>`)
  }
  closeList()
  if (inCode) {
    html.push(`<pre><code>${codeLines.join('\n')}</code></pre>`)
  }
  return html.join('')
}

export function extractDepartmentRecommendations(value) {
  const names = []
  const seen = new Set()
  const pattern = /\[\[BOOK:([^\]]{1,40})\]\]/g
  let match
  while ((match = pattern.exec(String(value ?? '')))) {
    const name = match[1].trim()
    if (/^[\u4e00-\u9fa5A-Za-z0-9·（）()\s-]{2,30}$/.test(name) && !seen.has(name)) {
      seen.add(name)
      names.push(name)
    }
  }
  return names
}
