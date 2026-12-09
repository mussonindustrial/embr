import { describe, expect, it, vi } from 'vitest'
import type { ComponentStore } from '@inductiveautomation/perspective-client'
import { observable, runInAction } from 'mobx'

const { perspectiveClientMock } = vi.hoisted(() => {
  const placeholder: unknown = new Proxy(class {}, {
    get: (target, key) =>
      key in target ? Reflect.get(target, key) : placeholder,
  })

  const perspectiveClientMock = () =>
    new Proxy(
      {},
      {
        has: () => true,
        get: (_target, key) => (key === 'then' ? undefined : placeholder),
      }
    )

  return { perspectiveClientMock }
})

vi.mock('@inductiveautomation/perspective-client', perspectiveClientMock)
vi.mock('@inductiveautomation/perspective-designer', () => ({}))

const { createChildrenSource } = await import(
  '../../../src/components/react-component/children'
)
const { setPreviewPosition } = await import(
  '../../../src/components/react-component/position-previews'
)

type Listener = () => void

function createTree(values: Record<string, unknown>) {
  const listeners = new Set<Listener>()

  return {
    values,
    read: (name?: string) => (name == null ? values : values[name]),
    write(name: string, value: unknown) {
      values[name] = value
      listeners.forEach((listener) => listener())
    },
    subscribe(listener: Listener) {
      listeners.add(listener)
      return () => listeners.delete(listener)
    },
    listeners,
  }
}

function createChildStore(name: string, position: Record<string, unknown>) {
  return {
    addressPathString: `0:${name}`,
    def: { type: 'ia.display.label' },
    meta: createTree({ name }),
    position: createTree(position),
  }
}

function createContainer(children: ReturnType<typeof createChildStore>[]) {
  const childList = observable.array(children, { deep: false })

  return {
    childList,
    store: {
      get children() {
        return childList.slice()
      },
      subscribe: () => () => {},
    } as unknown as ComponentStore,
  }
}

const defaults = { slot: 'content' }

describe('createChildrenSource', () => {
  it('returns the same children while nothing changes', () => {
    const { store } = createContainer([
      createChildStore('A', { x: 1 }),
      createChildStore('B', { x: 2 }),
    ])
    const source = createChildrenSource(store)

    const first = source.read(defaults)

    expect(source.read(defaults)).toBe(first)
    expect(first.items.map((child) => child.position)).toEqual([
      { slot: 'content', x: 1 },
      { slot: 'content', x: 2 },
    ])
  })

  it('replaces only the child whose position changed', () => {
    const a = createChildStore('A', { x: 1 })
    const b = createChildStore('B', { x: 2 })
    const { store } = createContainer([a, b])
    const source = createChildrenSource(store)

    const before = source.read(defaults)
    b.position.write('x', 5)
    const after = source.read(defaults)

    expect(after).not.toBe(before)
    expect(after.items[0]).toBe(before.items[0])
    expect(after.items[1]).not.toBe(before.items[1])
    expect(after.items[1].position).toEqual({ slot: 'content', x: 5 })
  })

  it('keeps a child whose position is rewritten with equal values', () => {
    const a = createChildStore('A', { x: 1 })
    const { store } = createContainer([a])
    const source = createChildrenSource(store)

    const before = source.read(defaults)
    a.position.write('x', 1)

    expect(source.read(defaults)).toBe(before)
  })

  it('shows a preview position over the stored one', () => {
    const a = createChildStore('A', { x: 1 })
    const { store } = createContainer([a])
    const source = createChildrenSource(store)

    setPreviewPosition(a, { x: 9 })
    const previewed = source.read(defaults)
    setPreviewPosition(a)

    expect(previewed.items[0].position).toEqual({ slot: 'content', x: 9 })
    expect(source.read(defaults).items[0].position).toEqual({
      slot: 'content',
      x: 1,
    })
  })

  it('notifies on position, name, preview and order changes', () => {
    const a = createChildStore('A', { x: 1 })
    const b = createChildStore('B', { x: 2 })
    const { store, childList } = createContainer([a, b])
    const source = createChildrenSource(store)
    const onChange = vi.fn()

    const unsubscribe = source.subscribe(onChange)

    a.position.write('x', 3)
    b.meta.write('name', 'Renamed')
    setPreviewPosition(a, { x: 4 })
    setPreviewPosition(a)
    runInAction(() => childList.replace([b, a]))

    expect(onChange).toHaveBeenCalledTimes(5)

    unsubscribe()
    a.position.write('x', 6)

    expect(onChange).toHaveBeenCalledTimes(5)
    expect(a.position.listeners.size).toBe(0)
    expect(b.meta.listeners.size).toBe(0)
  })

  it('subscribes to a child added after it subscribed', () => {
    const a = createChildStore('A', { x: 1 })
    const b = createChildStore('B', { x: 2 })
    const { store, childList } = createContainer([a])
    const source = createChildrenSource(store)
    const onChange = vi.fn()

    const unsubscribe = source.subscribe(onChange)
    runInAction(() => childList.push(b))
    b.position.write('x', 7)
    unsubscribe()

    expect(onChange).toHaveBeenCalledTimes(2)
    expect(b.position.listeners.size).toBe(0)
  })
})
