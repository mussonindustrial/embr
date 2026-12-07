import { setIn } from '@embr-js/utils'
import type { PropertyTree } from '@inductiveautomation/perspective-client'
import { describe, expect, it, vi } from 'vitest'

import createPropertyTreeSource from './createPropertyTreeSource'

type UnknownObject = Record<string, unknown>

function createTree(initial: UnknownObject) {
  const listeners = new Set<() => void>()
  let props = initial

  const tree = {
    read: vi.fn(() => props),
    write: vi.fn((path: string, value: unknown) => {
      props = setIn(props, path.split('.'), value) as UnknownObject
    }),
    subscribe: vi.fn((listener: () => void) => {
      listeners.add(listener)
      return () => listeners.delete(listener)
    }),
  }

  return {
    tree: tree as unknown as PropertyTree,
    read: tree.read,
    listeners,
    change(next: UnknownObject) {
      props = next
    },
    notify() {
      listeners.forEach((listener) => listener())
    },
  }
}

function createSource(initial: UnknownObject) {
  const host = createTree(initial)
  const source = createPropertyTreeSource(host.tree, (tree) => tree.read())
  return { ...host, source }
}

describe('createPropertyTreeSource', () => {
  it('reads the tree', () => {
    const { source } = createSource({ count: 1 })

    expect(source.read()).toEqual({ count: 1 })
  })

  it('reads the tree once while it is subscribed and nothing changes', () => {
    const { source, read } = createSource({ count: 1 })
    source.subscribe(() => {})

    source.read()
    source.read()

    expect(read).toHaveBeenCalledTimes(1)
  })

  it('reads the tree every time while nothing is subscribed', () => {
    const { source, change } = createSource({ count: 1 })

    source.read()
    change({ count: 2 })

    expect(source.read()).toEqual({ count: 2 })
  })

  it('keeps the same object when the tree reads equal', () => {
    const { source, change, notify } = createSource({ config: { count: 1 } })
    source.subscribe(() => {})
    const before = source.read()

    change({ config: { count: 1 } })
    notify()

    expect(source.read()).toBe(before)
  })

  it('reads again and tells its subscribers when the tree changes', () => {
    const { source, change, notify } = createSource({ count: 1 })
    const listener = vi.fn()
    source.subscribe(listener)
    source.read()

    change({ count: 2 })
    notify()

    expect(listener).toHaveBeenCalledTimes(1)
    expect(source.read()).toEqual({ count: 2 })
  })

  it('shows a write before the tree tells anyone', () => {
    const { source } = createSource({ text: 'hel' })
    const listener = vi.fn()
    source.subscribe(listener)
    source.read()

    source.write('text', 'hell')

    expect(source.read()).toEqual({ text: 'hell' })
    expect(listener).toHaveBeenCalledTimes(1)
  })

  it('reads a change made before it was subscribed', () => {
    const { source, change } = createSource({ count: 1 })
    source.read()

    change({ count: 2 })
    source.subscribe(() => {})

    expect(source.read()).toEqual({ count: 2 })
  })

  it('leaves the tree when its last subscriber leaves', () => {
    const { source, listeners } = createSource({ count: 1 })
    const first = source.subscribe(() => {})
    const second = source.subscribe(() => {})

    first()
    expect(listeners.size).toBe(1)

    second()
    expect(listeners.size).toBe(0)
  })
})
