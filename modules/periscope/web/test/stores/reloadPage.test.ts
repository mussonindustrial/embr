import type { ClientStore } from '@inductiveautomation/perspective-client'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { reloadWithFreshViews } from '../../src/stores/reloadPage'

const OPEN = 1
const CLOSED = 3

function fakeSocket(steps: string[], readyState = OPEN) {
  const socket = new EventTarget() as EventTarget & {
    readyState: number
    close: () => void
    finishClosing: () => void
  }

  socket.readyState = readyState
  socket.close = () => steps.push('close')
  socket.finishClosing = () => socket.dispatchEvent(new Event('close'))

  return socket
}

function fakeClient(steps: string[], webSocket: unknown) {
  const views = new Map(['Sidebar@L[0]', 'Home@C'].map((id) => [id, id]))
  const stopView = (view: string) => steps.push(`stop ${view}`)

  return {
    page: { views, stopView },
    connection: { webSocket },
  } as unknown as ClientStore
}

describe('reloadWithFreshViews', () => {
  let steps: string[]

  beforeEach(() => {
    steps = []
    vi.stubGlobal('WebSocket', { OPEN })
    vi.stubGlobal('window', {
      location: { reload: () => steps.push('reload') },
    })
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('stops every view, then reloads once the connection has closed', async () => {
    const socket = fakeSocket(steps)

    const reloading = reloadWithFreshViews(fakeClient(steps, socket))
    expect(steps).toEqual(['stop Sidebar@L[0]', 'stop Home@C', 'close'])

    socket.finishClosing()
    await reloading

    expect(steps.at(-1)).toBe('reload')
  })

  it('reloads without waiting when the connection is already closed', async () => {
    const socket = fakeSocket(steps, CLOSED)

    await reloadWithFreshViews(fakeClient(steps, socket))

    expect(steps).toEqual(['stop Sidebar@L[0]', 'stop Home@C', 'reload'])
  })

  it('reloads when there is no connection', async () => {
    await reloadWithFreshViews(fakeClient(steps, null))

    expect(steps.at(-1)).toBe('reload')
  })
})
