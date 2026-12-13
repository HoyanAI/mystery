#!/usr/bin/env node
// 检查 .vue 样式是否遵守设计令牌：node scripts/check-ui-tokens.mjs [文件...]，不传文件时检查整个 src。
// 确实不适用的行在行尾加注释 ui-token-ok，并写明原因。
import { readdirSync, readFileSync, statSync } from 'node:fs'
import { join, relative } from 'node:path'

const root = join(import.meta.dirname, '..')

function vueFiles(dir) {
  return readdirSync(dir).flatMap((name) => {
    const path = join(dir, name)
    if (statSync(path).isDirectory()) return vueFiles(path)
    return name.endsWith('.vue') ? [path] : []
  })
}

// 黑白半透明只用于阴影和深色底上的叠加，纯黑用于视频底，都不算主题色。
const allowedColor = /^(#000|#000000|rgba\(\s*(0\s*,\s*0\s*,\s*0|255\s*,\s*255\s*,\s*255|10\s*,\s*14\s*,\s*24)\s*,[^)]*\))$/i
const colorPattern = /#[0-9a-fA-F]{3,8}\b|rgba?\([^)]*\)/g

function checkFile(file) {
  const problems = []
  const lines = readFileSync(file, 'utf8').split('\n')
  let inStyle = false
  let depth = 0
  let hoverMediaDepth = null

  lines.forEach((line, index) => {
    const report = (message) => problems.push(`${relative(root, file)}:${index + 1} ${message}`)
    if (/^<style/.test(line)) inStyle = true
    const ok = line.includes('ui-token-ok')

    if (!ok) {
      for (const color of line.match(colorPattern) || []) {
        if (/^#/.test(color) && !inStyle && !/(style|color|fill|stroke)/i.test(line)) continue
        if (!allowedColor.test(color.trim())) report(`写死颜色 ${color}`)
      }
      const size = line.match(/font-size:\s*([0-9.]+)px/)
      if (size) report(`写死字号 ${size[1]}px`)
    }

    if (inStyle) {
      const code = line.replace(/\/\*.*?\*\//g, '')
      if (/@media[^{]*\(hover:\s*hover\)/.test(code)) hoverMediaDepth = depth
      if (!ok && /:hover/.test(code) && hoverMediaDepth === null) report(':hover 未放在 @media (hover: hover) 内')
      depth += (code.match(/{/g) || []).length - (code.match(/}/g) || []).length
      if (hoverMediaDepth !== null && depth <= hoverMediaDepth) hoverMediaDepth = null
    }
    if (/^<\/style>/.test(line)) inStyle = false
  })
  return problems
}

const args = process.argv.slice(2)
const files = args.length ? args : vueFiles(join(root, 'src'))
const problems = files.flatMap(checkFile)
problems.forEach((problem) => console.log(problem))
console.log(`${files.length} 个文件，${problems.length} 个问题`)
process.exit(problems.length ? 1 : 0)
