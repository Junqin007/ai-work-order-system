const escapeHtml = (value = '') => String(value)
  .replace(/&/g, '&amp;')
  .replace(/</g, '&lt;')
  .replace(/>/g, '&gt;')
  .replace(/"/g, '&quot;')
  .replace(/'/g, '&#39;')

const inline = (value = '') => escapeHtml(value)
  .replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>')
  .replace(/`([^`]+)`/g, '<code>$1</code>')

const isTableDivider = (line = '') => /^\s*\|?\s*:?-{3,}:?\s*(\|\s*:?-{3,}:?\s*)+\|?\s*$/.test(line)
const isTableRow = (line = '') => line.includes('|') && line.split('|').length >= 3

const splitTableCells = (line = '') => {
  const normalized = line.trim().replace(/^\|/, '').replace(/\|$/, '')
  return normalized.split('|').map(cell => cell.trim())
}

const renderTable = (lines) => {
  const header = splitTableCells(lines[0])
  const rows = lines.slice(2).map(splitTableCells)
  return `<table><thead><tr>${header.map(cell => `<th>${inline(cell)}</th>`).join('')}</tr></thead><tbody>${rows.map(row => `<tr>${row.map(cell => `<td>${inline(cell)}</td>`).join('')}</tr>`).join('')}</tbody></table>`
}

export const renderMarkdown = (source = '') => {
  const lines = String(source || '').replace(/\r\n/g, '\n').split('\n')
  const html = []
  let index = 0
  let inCode = false
  let codeLines = []
  let listLines = []

  const flushList = () => {
    if (!listLines.length) return
    html.push(`<ul>${listLines.map(item => `<li>${inline(item)}</li>`).join('')}</ul>`)
    listLines = []
  }

  while (index < lines.length) {
    const line = lines[index]

    if (line.trim().startsWith('```')) {
      if (inCode) {
        html.push(`<pre><code>${escapeHtml(codeLines.join('\n'))}</code></pre>`)
        codeLines = []
        inCode = false
      } else {
        flushList()
        inCode = true
      }
      index++
      continue
    }

    if (inCode) {
      codeLines.push(line)
      index++
      continue
    }

    if (isTableRow(line) && index + 1 < lines.length && isTableDivider(lines[index + 1])) {
      flushList()
      const tableLines = [line, lines[index + 1]]
      index += 2
      while (index < lines.length && isTableRow(lines[index])) {
        tableLines.push(lines[index])
        index++
      }
      html.push(renderTable(tableLines))
      continue
    }

    const listMatch = line.match(/^\s*[-*]\s+(.+)$/)
    if (listMatch) {
      listLines.push(listMatch[1])
      index++
      continue
    }

    flushList()
    if (!line.trim()) {
      index++
      continue
    }

    const heading = line.match(/^(#{1,4})\s+(.+)$/)
    if (heading) {
      const level = heading[1].length
      html.push(`<h${level}>${inline(heading[2])}</h${level}>`)
    } else {
      html.push(`<p>${inline(line)}</p>`)
    }
    index++
  }

  flushList()
  if (inCode) html.push(`<pre><code>${escapeHtml(codeLines.join('\n'))}</code></pre>`)
  return html.join('')
}
