import {
  ComponentMeta,
  ComponentRegistry,
} from '@inductiveautomation/perspective-client'
import { InteractionRegistry } from '@inductiveautomation/perspective-designer'

import { COMPONENT_TYPE_PREFIX, toComponentType } from '@/api'
import {
  ProjectComponentDesignDelegate,
  ProjectComponentMeta,
} from '@/components/embedding/project'
import { waitForClientResourceStore } from '@/util'

function isProjectComponentType(type: string | undefined): boolean {
  return type?.startsWith(COMPONENT_TYPE_PREFIX) === true
}

export function installProjectComponents() {
  const projectComponentMetas = new Map<string, ComponentMeta>()
  const findRegisteredMeta = ComponentRegistry.getMeta.bind(ComponentRegistry)

  const findProjectComponentMeta = (type: string) => {
    const existing = projectComponentMetas.get(type)

    if (existing != null) {
      return existing
    }

    const created = new ProjectComponentMeta(type)
    projectComponentMetas.set(type, created)
    return created
  }

  const getMeta = (type: string) => {
    const registeredMeta = findRegisteredMeta(type)

    if (registeredMeta == null && isProjectComponentType(type)) {
      return findProjectComponentMeta(type)
    }

    return registeredMeta
  }

  Object.defineProperty(ComponentRegistry, 'getMeta', {
    value: getMeta,
    configurable: true,
    writable: true,
  })
}

export async function installProjectComponentDesign() {
  const store = await waitForClientResourceStore()
  const components = await store.getComponents()

  components.forEach((component, id) => {
    if (component.periscope.position != null) {
      InteractionRegistry.registerInteractionDelegates(
        new ProjectComponentDesignDelegate(toComponentType(id))
      )
    }
  })
}
