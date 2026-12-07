import type { PropertyTree } from '@inductiveautomation/perspective-client'
import { describe, expect, it, vi } from 'vitest'
import type { DefinedComponent, UnknownObject } from '../../../../src/api'
import { setIn } from '../../../../src/api/useProp'
import {
  createComponentPropSource,
  createTreePropSource,
} from '../../../../src/components/embedding/react-component/prop-source'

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
  const source = createTreePropSource(host.tree, (tree) => tree.read())
  return { ...host, source }
}

function createComponent(defaults: UnknownObject) {
  return { periscope: { defaults } } as unknown as DefinedComponent
}

describe('createTreePropSource', () => {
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

describe('createComponentPropSource', () => {
  it('reads the defaults under the given props and the events over them', () => {
    const { source } = createSource({ count: 2 })
    const onClick = () => {}
    const props = createComponentPropSource(
      createComponent({ count: 1, step: 1 }),
      source,
      { onClick }
    )

    expect(props.read()).toEqual({ count: 2, step: 1, onClick })
  })

  it('leaves out events and style', () => {
    const { source } = createSource({ count: 1, events: {}, style: {} })
    const props = createComponentPropSource(createComponent({}), source, {})

    expect(props.read()).toEqual({ count: 1 })
  })

  it('reads the same object until the tree changes', () => {
    const { source, change, notify } = createSource({ count: 1 })
    const props = createComponentPropSource(createComponent({}), source, {})
    props.subscribe(() => {})
    const before = props.read()

    expect(props.read()).toBe(before)

    change({ count: 2 })
    notify()

    expect(props.read()).not.toBe(before)
  })

  it('writes a path the tree already has', () => {
    const { source, tree } = createSource({ config: { count: 1 } })
    const props = createComponentPropSource(
      createComponent({ config: { count: 0, step: 1 } }),
      source,
      {}
    )

    props.write('config.count', 2)

    expect(tree.write).toHaveBeenCalledWith('config.count', 2)
    expect(props.read()).toEqual({ config: { count: 2 } })
  })

  it('writes a prop the tree does not have whole, from its default', () => {
    const { source, tree } = createSource({})
    const props = createComponentPropSource(
      createComponent({ config: { count: 0, step: 1 } }),
      source,
      {}
    )

    props.write('config.count', 2)

    expect(tree.write).toHaveBeenCalledWith('config', { count: 2, step: 1 })
    expect(props.read()).toEqual({ config: { count: 2, step: 1 } })
  })
})
