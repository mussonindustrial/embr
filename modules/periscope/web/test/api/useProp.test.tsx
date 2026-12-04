import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, it, vi } from 'vitest'
import {
  createPropStore,
  PropContext,
  PropSetter,
  useProp,
} from '../../src/api/useProp'

function renderWithStore(
  props: Record<string, unknown>,
  path: string,
  write = vi.fn()
) {
  const store = createPropStore(write)
  store.props = props
  let setValue: PropSetter<unknown> = () => {}

  function Reader() {
    const [value, setter] = useProp(path)
    setValue = setter
    return <span>{String(value)}</span>
  }

  const markup = renderToStaticMarkup(
    <PropContext.Provider value={store}>
      <Reader />
    </PropContext.Provider>
  )

  return { markup, setValue: (value: unknown) => setValue(value), write, store }
}

describe('useProp', () => {
  it('reads the value at its path', () => {
    const { markup } = renderWithStore({ config: { count: 3 } }, 'config.count')

    expect(markup).toBe('<span>3</span>')
  })

  it('writes to its path through the store', () => {
    const { setValue, write } = renderWithStore({ count: 1 }, 'count')

    setValue(2)

    expect(write).toHaveBeenCalledWith('count', 2)
  })

  it('writes every value it is given, including the stored one', () => {
    const { setValue, write } = renderWithStore({ count: 1 }, 'count')

    setValue(2)
    setValue(1)

    expect(write.mock.calls).toEqual([
      ['count', 2],
      ['count', 1],
    ])
  })

  it('holds its own write before the host delivers it', () => {
    const { setValue, store } = renderWithStore(
      { config: { count: 1 } },
      'config.count'
    )
    const listener = vi.fn()
    store.subscribe(listener)

    setValue(2)

    expect(store.props).toEqual({ config: { count: 2 } })
    expect(listener).toHaveBeenCalledTimes(1)
  })

  it('takes the props of the host over its own write', () => {
    const { setValue, store } = renderWithStore({ count: 1 }, 'count')

    setValue(2)
    store.props = { count: 5 }

    expect(store.props).toEqual({ count: 5 })
  })

  it('notifies subscribers when the store is told its props changed', () => {
    const { store } = renderWithStore({ count: 1 }, 'count')
    const listener = vi.fn()
    const unsubscribe = store.subscribe(listener)

    store.notify()
    unsubscribe()
    store.notify()

    expect(listener).toHaveBeenCalledTimes(1)
  })

  it('throws outside a React Component', () => {
    function Reader() {
      useProp('count')
      return null
    }

    expect(() => renderToStaticMarkup(<Reader />)).toThrow(
      'useProp must be used inside a React Component.'
    )
  })
})
