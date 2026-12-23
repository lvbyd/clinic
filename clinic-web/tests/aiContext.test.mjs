import test from 'node:test'
import assert from 'node:assert/strict'
import { aiChatPath, resolvePatientId } from '../src/utils/aiContext.js'

test('AI requests keep the patient context captured at submit time', () => {
  assert.equal(resolvePatientId('7'), 7)
  assert.equal(resolvePatientId('bad'), null)
  assert.equal(aiChatPath(7), '/api/ai/chat?patientId=7')
  assert.equal(aiChatPath(null), '/api/ai/chat')
})
