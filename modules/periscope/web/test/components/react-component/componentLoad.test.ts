import { afterEach, describe, expect, it, vi } from 'vitest'
import type { DefinedComponent } from '../../../src/api'

const { waitForClientResourceStore } = vi.hoisted(() => ({
  waitForClientResourceStore: vi.fn(),
}))

vi.mock('@/util', () => ({ waitForClientResourceStore }))

import {
  findLoadedComponent,
  loadComponent,
} from '../../../src/components/react-component/component-load'

const component = (() => null) as unknown as DefinedComponent

function setLoadedComponents(components: Record<string, DefinedComponent>) {
  vi.stubGlobal('Embr', {
    clientResources: { findComponent: (id: string) => components[id] },
  })
}

afterEach(() => {
  vi.unstubAllGlobals()
  waitForClientResourceStore.mockReset()
})

describe('findLoadedComponent', () => {
  it('is loaded when the store already has the component', () => {
    setLoadedComponents({ card: component })

    expect(findLoadedComponent('card')).toEqual({
      status: 'loaded',
      component,
    })
  })

  it('is loading when the store does not have the component yet', () => {
    setLoadedComponents({})

    expect(findLoadedComponent('card')).toEqual({ status: 'loading' })
  })

  it('is loading when the store does not exist yet', () => {
    vi.stubGlobal('Embr', {})

    expect(findLoadedComponent('card')).toEqual({ status: 'loading' })
  })
})

describe('loadComponent', () => {
  it('is loaded when the store finds the component', async () => {
    waitForClientResourceStore.mockResolvedValue({
      getComponent: async () => component,
    })

    await expect(loadComponent('card')).resolves.toEqual({
      status: 'loaded',
      component,
    })
  })

  it('is missing when the store has no such component', async () => {
    waitForClientResourceStore.mockResolvedValue({
      getComponent: async () => null,
    })

    await expect(loadComponent('card')).resolves.toEqual({ status: 'missing' })
  })

  it('is failed when the store cannot load its components', async () => {
    const error = new Error('bundle failed')
    waitForClientResourceStore.mockResolvedValue({
      getComponent: async () => {
        throw error
      },
    })

    await expect(loadComponent('card')).resolves.toEqual({
      status: 'failed',
      error,
    })
  })
})
