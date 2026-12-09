import { useEffect, useState } from 'react'

import type { DefinedComponent } from '@/api'
import { waitForClientResourceStore } from '@/util'

export type ComponentLoad =
  | { status: 'loading' }
  | { status: 'loaded'; component: DefinedComponent }
  | { status: 'missing' }
  | { status: 'failed'; error: unknown }

function toComponentLoad(
  component: DefinedComponent | null | undefined,
  whenAbsent: ComponentLoad
): ComponentLoad {
  return component == null ? whenAbsent : { status: 'loaded', component }
}

export function findLoadedComponent(id: string): ComponentLoad {
  const component = Embr?.clientResources?.findComponent(id)
  return toComponentLoad(component, { status: 'loading' })
}

export async function loadComponent(id: string): Promise<ComponentLoad> {
  try {
    const store = await waitForClientResourceStore()
    const component = await store.getComponent(id)
    return toComponentLoad(component, { status: 'missing' })
  } catch (error) {
    return { status: 'failed', error }
  }
}

export function useComponentLoad(id: string): ComponentLoad {
  const [load, setLoad] = useState(() => findLoadedComponent(id))
  const isLoading = load.status === 'loading'

  useEffect(() => {
    if (!isLoading) {
      return
    }

    let isMounted = true

    void loadComponent(id).then((loaded) => {
      if (isMounted) {
        setLoad(loaded)
      }
    })

    return () => {
      isMounted = false
    }
  }, [id, isLoading])

  return load
}
