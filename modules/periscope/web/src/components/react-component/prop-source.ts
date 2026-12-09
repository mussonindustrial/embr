import { replaceEqualDeep } from '@embr-js/utils'

import { DefinedComponent, PropSource, rootWrite, UnknownObject } from '@/api'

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
