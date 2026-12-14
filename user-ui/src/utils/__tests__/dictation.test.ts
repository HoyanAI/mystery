import { test } from 'node:test'
import assert from 'node:assert/strict'
import {
  elapsedSec, extForType, formatClock, isFinished, normalizeDuration, pickRecordType, pollDecision, reachedLimit
} from '../dictation.ts'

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
