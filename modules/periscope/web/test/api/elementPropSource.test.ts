import { describe, expect, it, vi } from 'vitest'
import { createElementPropSource } from '../../src/api/elementPropSource'

function createSource(given: Record<string, unknown>) {
  const source = createElementPropSource()
  source.setGivenProps(given)
  return source
}

describe('createElementPropSource', () => {
  it('reads the props it was given', () => {
    const source = createSource({ count: 1 })

    expect(source.read()).toEqual({ count: 1 })
  })

  it('reads the same object until something changes', () => {
    const source = createSource({ count: 1 })

    expect(source.read()).toBe(source.read())
  })

  it('shows a write at once and tells its subscribers', () => {
    const source = createSource({ count: 1 })
    const listener = vi.fn()
    source.subscribe(listener)

    source.write('count', 2)

    expect(source.read()).toEqual({ count: 2 })
    expect(listener).toHaveBeenCalledTimes(1)
  })

  it('builds each write on the one before it', () => {
    const source = createSource({ text: '' })

    source.write('text', 'h')
    source.write('text', 'he')

    expect(source.read()).toEqual({ text: 'he' })
  })

  it('writes a nested prop on a copy', () => {
    const given = { config: { count: 1, step: 1 } }
    const source = createSource(given)

    source.write('config.count', 2)

    expect(source.read()).toEqual({ config: { count: 2, step: 1 } })
    expect(given.config.count).toBe(1)
  })

  it('keeps a write while the given value stays the same', () => {
    const source = createSource({ count: 1, label: 'a' })

    source.write('count', 2)
    source.setGivenProps({ count: 1, label: 'b' })

    expect(source.read()).toEqual({ count: 2, label: 'b' })
  })

  it('drops a write when the given value changes', () => {
    const source = createSource({ count: 1 })

    source.write('count', 2)
    source.setGivenProps({ count: 5 })

    expect(source.read()).toEqual({ count: 5 })
  })

  it('tells its subscribers when it is asked to', () => {
    const source = createSource({ count: 1 })
    const listener = vi.fn()
    source.subscribe(listener)

    source.notifyListeners()

    expect(listener).toHaveBeenCalledTimes(1)
  })

  it('stops telling a subscriber that has left', () => {
    const source = createSource({ count: 1 })
    const listener = vi.fn()
    const unsubscribe = source.subscribe(listener)

    unsubscribe()
    source.write('count', 2)

    expect(listener).not.toHaveBeenCalled()
  })
})
