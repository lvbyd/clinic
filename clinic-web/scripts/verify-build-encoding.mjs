import { access, readdir, readFile } from 'node:fs/promises'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const projectRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const distDir = path.join(projectRoot, 'dist')
const textExtensions = new Set(['.html', '.js', '.css', '.svg', '.json'])
const fontExtensions = /\.(?:woff2?|ttf|otf|eot)$/i
const decoder = new TextDecoder('utf-8', { fatal: true })

async function walk(directory) {
  const entries = await readdir(directory, { withFileTypes: true })
  const files = []
  for (const entry of entries) {
    const target = path.join(directory, entry.name)
    if (entry.isDirectory()) {
      files.push(...await walk(target))
    } else {
      files.push(target)
    }
  }
  return files
}

function decodeUtf8(bytes, filePath) {
  try {
    return decoder.decode(bytes)
  } catch (error) {
    throw new Error(`构建产物不是合法 UTF-8：${path.relative(projectRoot, filePath)}`, { cause: error })
  }
}

const files = await walk(distDir)
let verifiedTextFiles = 0
let verifiedFontReferences = 0
let combinedText = ''

for (const filePath of files) {
  const extension = path.extname(filePath).toLowerCase()
  if (!textExtensions.has(extension)) continue

  const text = decodeUtf8(await readFile(filePath), filePath)
  verifiedTextFiles += 1
  combinedText += `\n${text}`

  if (text.includes('\uFFFD') || text.includes('锟斤拷')
    || text.includes('Ã') || text.includes('â€') || text.includes('ï¿½')) {
    throw new Error(`构建产物疑似中文乱码：${path.relative(projectRoot, filePath)}`)
  }

  if (extension === '.css') {
    const fontUrlPattern = /url\(\s*(['"]?)([^)'"]+\.(?:woff2?|ttf|otf|eot))\1\s*\)/gi
    for (const match of text.matchAll(fontUrlPattern)) {
      const reference = match[2]
      if (/^(?:data:|https?:|\/\/)/i.test(reference)) continue
      const fontPath = reference.startsWith('/')
        ? path.join(distDir, reference.slice(1))
        : path.resolve(path.dirname(filePath), reference)
      await access(fontPath)
      verifiedFontReferences += 1
    }
  }
}

const indexPath = path.join(distDir, 'index.html')
const indexBytes = await readFile(indexPath)
const indexHead = decodeUtf8(indexBytes.subarray(0, 1024), indexPath)
const charsetMatch = /<meta\s+charset=["']?utf-8["']?\s*\/?>/i.exec(indexHead)
if (!charsetMatch) {
  throw new Error('dist/index.html 前 1024 字节内缺少 <meta charset="UTF-8">')
}
const metaByteOffset = Buffer.byteLength(indexHead.slice(0, charsetMatch.index), 'utf8')

const indexText = decodeUtf8(indexBytes, indexPath)
if (!indexText.includes('社区医院门诊诊疗与药房管理系统')) {
  throw new Error('dist/index.html 中文标题编码异常')
}
if (!combinedText.includes('社区医院') || !combinedText.includes('患者')) {
  throw new Error('构建产物未找到预期中文字符串，请检查源码或构建编码')
}

console.log(
  `UTF-8 build verification passed: ${verifiedTextFiles} text files, `
  + `meta charset at byte ${metaByteOffset}, ${verifiedFontReferences} local font references checked`
)

