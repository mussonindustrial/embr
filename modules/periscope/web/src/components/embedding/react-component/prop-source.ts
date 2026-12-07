import { replaceEqualDeep } from '@embr-js/utils'
import type { PropertyTree } from '@inductiveautomation/perspective-client'

import {
  DefinedComponent,
  Listener,
  PropSource,
  rootWrite,
  UnknownObject,
} from '@/api'

export function createTreePropSource(
  tree: PropertyTree,
  readProps: (tree: PropertyTree) => UnknownObject
): PropSource {
  const listeners = new Set<Listener>()
  let props: UnknownObject = {}
  let isCurrent = false
  let unsubscribeFromTree = () => {}

  const invalidate = () => {
    isCurrent = false
    listeners.forEach((listener) => listener())
  }

  return {
    read() {
      if (!isCurrent) {
        props = replaceEqualDeep(props, readProps(tree))
        isCurrent = listeners.size > 0
      }

      return props
    },
    write(path, value) {
      tree.write(path, value)
      invalidate()
    },
    subscribe(listener) {
      if (listeners.size === 0) {
        unsubscribeFromTree = tree.subscribe(invalidate)
        isCurrent = false
      }

      listeners.add(listener)

      return () => {
        listeners.delete(listener)

        if (listeners.size === 0) {
          unsubscribeFromTree()
        }
      }
    },
  }
}

export function createComponentPropSource(
  component: DefinedComponent,
  source: PropSource,
  eventFunctions: UnknownObject
): PropSource {
  const { defaults } = component.periscope
  let given: UnknownObject | undefined
  let props: UnknownObject = {}

  return {
    read() {
      const current = source.read()

      if (current !== given) {
        const next = { ...defaults, ...current, ...eventFunctions }
        delete next.events
        delete next.style

        props = replaceEqualDeep(props, next)
        given = current
      }

      return props
    },
    write(path, value) {
      const [name, written] = rootWrite(defaults, path, value)

      if (name in source.read()) {
        source.write(path, value)
      } else {
        source.write(name, written)
      }
    },
    subscribe: source.subscribe,
  }
}
