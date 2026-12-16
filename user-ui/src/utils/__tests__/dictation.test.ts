import { test } from 'node:test'
import assert from 'node:assert/strict'
import {
  dictationError, elapsedSec, extForType, formatClock, isFinished, normalizeDuration, pickRecordType, pollDecision,
  prepareDictationUpload, reachedLimit
} from '../dictation.ts'

test('区分未开通和模拟转写失败，并提示可以手工填写', () => {
  const unavailable = '口述转写服务未开通，请手工填写'
  assert.equal(dictationError(unavailable, '口述上传失败'), unavailable)
  assert.equal(dictationError(unavailable, '转写失败'), unavailable)
  assert.equal(dictationError('模拟转写失败', '转写失败'), '转写失败：模拟转写失败，可手工填写')
})

test('先等待作答同步，再按同步后的跳转结果决定能否上传', async () => {
  let synced = false
  let writable = true
  const readState = () => ({ unsynced: !synced, writable })
  const failed = await prepareDictationUpload(async () => {}, readState)
  assert.match(failed ?? '', /尚未同步/)

  const skipped = await prepareDictationUpload(async () => {
    synced = true
    writable = false
  }, readState)
  assert.equal(skipped, '当前题目不可作答')

  const restored = await prepareDictationUpload(async () => { writable = true }, readState)
  assert.equal(restored, null)
})

test('录音类型按优先级选择', () => {
  assert.equal(pickRecordType(() => true), 'audio/webm;codecs=opus')
  assert.equal(pickRecordType(t => t === 'audio/mp4'), 'audio/mp4')
  assert.equal(pickRecordType(t => t === 'audio/webm' || t === 'audio/ogg'), 'audio/webm')
  assert.equal(pickRecordType(() => false), '')
  assert.equal(pickRecordType(() => { throw new Error('x') }), '')
})

test('扩展名映射', () => {
  assert.equal(extForType('audio/webm;codecs=opus'), 'webm')
  assert.equal(extForType('audio/ogg'), 'ogg')
  assert.equal(extForType('audio/mp4'), 'm4a')
  assert.equal(extForType('audio/x-m4a'), 'm4a')
  assert.equal(extForType('audio/mpeg'), 'mp3')
  assert.equal(extForType('audio/x-wav'), 'wav')
  assert.equal(extForType(''), 'webm')
})

test('时长上限与取整', () => {
  assert.equal(reachedLimit(599), false)
  assert.equal(reachedLimit(600), true)
  assert.equal(normalizeDuration(NaN), 1)
  assert.equal(normalizeDuration(Infinity), 1)
  assert.equal(normalizeDuration(0.2), 1)
  assert.equal(normalizeDuration(12.6), 13)
})

test('轮询判断', () => {
  assert.equal(isFinished('transcribing'), false)
  assert.equal(pollDecision('done', 0), 'done')
  assert.equal(pollDecision('failed', 100000), 'done')
  assert.equal(pollDecision('transcribing', 59999), 'continue')
  assert.equal(pollDecision('transcribing', 60000), 'timeout')
})

test('计时显示', () => {
  assert.equal(formatClock(0), '00:00')
  assert.equal(formatClock(65), '01:05')
  assert.equal(formatClock(600), '10:00')
})

test('真实时长扣除暂停', () => {
  assert.equal(elapsedSec(1000, 11000, 0), 10)
  assert.equal(elapsedSec(1000, 11000, 4000), 6)
  assert.equal(elapsedSec(1000, 11000, 2000, 9000), 6)
  assert.equal(reachedLimit(elapsedSec(0, 600500, 0)), true)
  assert.equal(elapsedSec(5000, 1000, 0), 0)
})
