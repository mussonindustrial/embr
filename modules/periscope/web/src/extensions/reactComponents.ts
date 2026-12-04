import {
  ComponentMeta,
  ComponentRegistry,
} from '@inductiveautomation/perspective-client'
import { InteractionRegistry } from '@inductiveautomation/perspective-designer'

import { COMPONENT_TYPE_PREFIX, toComponentType } from '@/api'
import {
  ReactComponentDesignDelegate,
  ReactComponentMeta,
} from '@/components/embedding/react-component'
import { waitForClientResourceStore } from '@/util'

function isReactComponentType(type: string | undefined): boolean {
  return type?.startsWith(COMPONENT_TYPE_PREFIX) === true
}

export function installReactComponents() {
  const reactComponentMetas = new Map<string, ComponentMeta>()
  const findRegisteredMeta = ComponentRegistry.getMeta.bind(ComponentRegistry)

  const findReactComponentMeta = (type: string) => {
    const existing = reactComponentMetas.get(type)

    if (existing != null) {
      return existing
    }

    const created = new ReactComponentMeta(type)
    reactComponentMetas.set(type, created)
    return created
  }

  const getMeta = (type: string) => {
    const registeredMeta = findRegisteredMeta(type)

    if (registeredMeta == null && isReactComponentType(type)) {
      return findReactComponentMeta(type)
    }

    return registeredMeta
  }

  Object.defineProperty(ComponentRegistry, 'getMeta', {
    value: getMeta,
    configurable: true,
    writable: true,
  })
}

export async function installReactComponentDesign() {
  const store = await waitForClientResourceStore()
  const components = await store.getComponents()

  components.forEach((component, id) => {
    if (component.periscope.position != null) {
      InteractionRegistry.registerInteractionDelegates(
        new ReactComponentDesignDelegate(toComponentType(id))
      )
    }
  })
}
