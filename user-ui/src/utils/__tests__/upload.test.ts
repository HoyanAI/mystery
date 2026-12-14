import { test } from 'node:test'
import assert from 'node:assert/strict'
import { splitParts, missingParts, fingerprint, fitWithin, matchesAccept, shouldCompress, acceptAttr, backoffMs, guessContentType, resumeAction, recordUsable } from '../upload.ts'

test('分片切分：整除与有余数', () => {
  assert.deepEqual(splitParts(10, 5), [
    { partNumber: 1, start: 0, end: 5 },
    { partNumber: 2, start: 5, end: 10 }
  ])
  const p = splitParts(11, 5)
  assert.equal(p.length, 3)
  assert.deepEqual(p[2], { partNumber: 3, start: 10, end: 11 })
})

test('分片切分：小文件一片、空文件与非法参数无分片', () => {
  assert.equal(splitParts(1, 5 * 1024 * 1024).length, 1)
  assert.deepEqual(splitParts(0, 5), [])
  assert.deepEqual(splitParts(5, 0), [])
})

test('分片切分：覆盖整个文件且不重叠（500MB）', () => {
  const size = 500 * 1024 * 1024 + 123
  const parts = splitParts(size, 8 * 1024 * 1024)
  assert.equal(parts[0].start, 0)
  assert.equal(parts.at(-1)!.end, size)
  for (let i = 1; i < parts.length; i++) assert.equal(parts[i].start, parts[i - 1].end)
})

test('未传分片', () => {
  assert.deepEqual(missingParts(5, [1, 3]), [2, 4, 5])
  assert.deepEqual(missingParts(2, [1, 2]), [])
  assert.deepEqual(missingParts(2, []), [1, 2])
})

test('指纹含文件名、大小、修改时间、题目', () => {
  const f = { name: 'a.mp3', size: 9, lastModified: 7 }
  assert.equal(fingerprint(f, 'q_1'), 'a.mp3|9|7|q_1')
  assert.notEqual(fingerprint(f, 'q_1'), fingerprint(f, 'q_2'))
  assert.notEqual(fingerprint(f, 'q_1'), fingerprint({ ...f, size: 10 }, 'q_1'))
})

test('720P 缩放：横图竖图与不放大', () => {
  assert.deepEqual(fitWithin(4000, 3000), { width: 960, height: 720, scale: 0.24 })
  assert.deepEqual(fitWithin(3000, 4000), { width: 720, height: 960, scale: 0.24 })
  assert.deepEqual(fitWithin(6000, 1000), { width: 1280, height: 213, scale: 1280 / 6000 })
  assert.deepEqual(fitWithin(800, 600), { width: 800, height: 600, scale: 1 })
})

test('格式校验', () => {
  assert.ok(matchesAccept({ name: 'a.JPG' }, ['jpg', 'png']))
  assert.ok(!matchesAccept({ name: 'a.mp3' }, ['jpg', 'png']))
  assert.ok(matchesAccept({ name: 'A.pdf' }, ['pdf']))
  assert.ok(!matchesAccept({ name: 'noext' }, ['pdf']))
  assert.ok(!matchesAccept({ name: 'a.jpg' }, []))
})

test('压缩条件与 accept 属性', () => {
  assert.ok(shouldCompress('image', ['jpg', 'png']))
  assert.ok(!shouldCompress('image', ['png']))
  assert.ok(!shouldCompress('video', ['jpg']))
  assert.equal(acceptAttr(['jpg', 'png']), '.jpg,.png')
})

test('退避封顶', () => {
  assert.equal(backoffMs(0), 500)
  assert.equal(backoffMs(10), 8000)
})

test('扩展名映射类型', () => {
  assert.equal(guessContentType({ name: 'a.JPG', type: '' }), 'image/jpeg')
  assert.equal(guessContentType({ name: 'a.jpeg' }), 'image/jpeg')
  assert.equal(guessContentType({ name: 'a.png', type: '' }), 'image/png')
  assert.equal(guessContentType({ name: 'a.mp3', type: '' }), 'audio/mpeg')
  assert.equal(guessContentType({ name: 'a.wav', type: '' }), 'audio/wav')
  assert.equal(guessContentType({ name: 'a.aac', type: '' }), 'audio/aac')
  assert.equal(guessContentType({ name: 'a.mp4', type: '' }), 'video/mp4')
  assert.equal(guessContentType({ name: 'a.pdf', type: '' }), 'application/pdf')
  assert.equal(guessContentType({ name: 'a.xyz', type: '' }), 'application/octet-stream')
  assert.equal(guessContentType({ name: 'a.mp3', type: 'audio/x-mp3' }), 'audio/x-mp3')
})

test('续传记录失效判断', () => {
  assert.equal(resumeAction('uploading'), 'resume')
  assert.equal(resumeAction('merging'), 'complete')
  assert.equal(resumeAction('saved'), 'done')
  assert.equal(resumeAction('cleared'), 'restart')
  assert.equal(resumeAction(undefined), 'restart')
  assert.ok(recordUsable({ fileSize: 5 }, 5))
  assert.ok(!recordUsable({ fileSize: 5 }, 6))
  assert.ok(!recordUsable(null, 5))
})
