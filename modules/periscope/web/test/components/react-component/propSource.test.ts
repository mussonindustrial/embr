import { setIn } from '@embr-js/utils'
import { describe, expect, it, vi } from 'vitest'
import type {
  DefinedComponent,
  PropSource,
  UnknownObject,
} from '../../../src/api'
import { createComponentPropSource } from '../../../src/components/react-component/prop-source'

function createSource(initial: UnknownObject) {
  let props = initial

  const source: PropSource = {
    read: () => props,
    write: vi.fn((path: string, value: unknown) => {
      props = setIn(props, path, value) as UnknownObject
    }),
    subscribe: () => () => {},
  }

  return {
    source,
    change(next: UnknownObject) {
      props = next
    },
  }
}

function createComponent(defaults: UnknownObject) {
  return { periscope: { defaults } } as unknown as DefinedComponent
}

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

  it('reads the same object until its source reads a new one', () => {
    const { source, change } = createSource({ count: 1 })
    const props = createComponentPropSource(createComponent({}), source, {})
    const before = props.read()

    expect(props.read()).toBe(before)

    change({ count: 2 })

    expect(props.read()).not.toBe(before)
  })

  it('writes a path its source already has', () => {
    const { source } = createSource({ config: { count: 1 } })
    const props = createComponentPropSource(
      createComponent({ config: { count: 0, step: 1 } }),
      source,
      {}
    )

    props.write('config.count', 2)

    expect(source.write).toHaveBeenCalledWith('config.count', 2)
    expect(props.read()).toEqual({ config: { count: 2, step: 1 } })
  })

  it('reads the defaults of an object prop under its given fields', () => {
    const { source } = createSource({ behaviors: { focus: false } })
    const props = createComponentPropSource(
      createComponent({ behaviors: { focus: true, select: true } }),
      source,
      {}
    )

    expect(props.read()).toEqual({ behaviors: { focus: false, select: true } })
  })

  it('writes a prop its source does not have whole, from its default', () => {
    const { source } = createSource({})
    const props = createComponentPropSource(
      createComponent({ config: { count: 0, step: 1 } }),
      source,
      {}
    )

    props.write('config.count', 2)

    expect(source.write).toHaveBeenCalledWith('config', { count: 2, step: 1 })
    expect(props.read()).toEqual({ config: { count: 2, step: 1 } })
  })
})
