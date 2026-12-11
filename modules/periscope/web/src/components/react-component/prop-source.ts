import { replaceEqualDeep } from '@embr-js/utils'

import {
  DefinedComponent,
  fillDefaults,
  PropSource,
  rootWrite,
  UnknownObject,
} from '@/api'

export function createComponentPropSource(
  component: DefinedComponent,
  componentPropSource: PropSource,
  fireEventFunctions: UnknownObject
): PropSource {
  const { defaults } = component.periscope
  let lastComponentProps: UnknownObject | undefined
  let hostedProps: UnknownObject = {}

  return {
    read() {
      const componentProps = componentPropSource.read()

      if (componentProps !== lastComponentProps) {
        const next = {
          ...fillDefaults(defaults, componentProps),
          ...fireEventFunctions,
        }
        delete next.events
        delete next.style

        hostedProps = replaceEqualDeep(hostedProps, next)
        lastComponentProps = componentProps
      }

      return hostedProps
    },
    write(path, value) {
      const [name, written] = rootWrite(defaults, path, value)
      const isSetOnComponent = name in componentPropSource.read()

      if (isSetOnComponent) {
        componentPropSource.write(path, value)
      } else {
        componentPropSource.write(name, written)
      }
    },
    subscribe: componentPropSource.subscribe,
  }
}
