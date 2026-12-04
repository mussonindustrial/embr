import type { DefinedComponent } from './periscopeApi'

export const COMPONENT_TYPE_PREFIX = 'embr.periscope.component.'

function isDefinedComponent(value: unknown): value is DefinedComponent {
  const component = value as Partial<DefinedComponent> | null
  return (
    typeof value === 'function' &&
    typeof component?.render === 'function' &&
    typeof component.periscope?.schema === 'object'
  )
}

export function toComponentType(id: string) {
  return COMPONENT_TYPE_PREFIX + id
}

export function toComponentId(type: string) {
  return type.slice(COMPONENT_TYPE_PREFIX.length)
}

export function readComponent(exports: unknown): DefinedComponent {
  const component = (exports as { default?: unknown } | null)?.default

  if (!isDefinedComponent(component)) {
    throw new Error('The default export must be made with defineComponent.')
  }

  return component
}
