import { useElement } from './useElement'
import type {
  ComponentDefinition,
  ComponentRender,
  ElementProps,
  EventSchema,
  DefinedComponent,
  DefinedComponentEvent,
  PropSchema,
} from './periscopeApi'
import { readDefaults, propsSchema, STYLE_SCHEMA } from './schema'

function readEvents(events: EventSchema): DefinedComponentEvent[] {
  return Object.entries(events).map(([name, event]) => ({
    name,
    description: event.description,
    schema: event.schema,
  }))
}

function readPosition(position: PropSchema | undefined) {
  if (position == null) {
    return {}
  }

  const schema = propsSchema(position)
  return { position: { schema, defaults: readDefaults(schema.properties) } }
}

export function defineReactComponent(
  definition: ComponentDefinition
): DefinedComponent {
  const { render, props = {}, events = {}, position, ...metadata } = definition

  const schema = propsSchema(props)
  const clashes = Object.keys(events).filter((name) => name in props)

  const definedComponent = ((given: ElementProps) =>
    useElement(definedComponent, given)) as DefinedComponent

  return Object.assign(definedComponent, {
    render: render as ComponentRender<never>,
    periscope: {
      ...metadata,
      schema,
      defaults: readDefaults(schema.properties),
      ...readPosition(position),
      events: readEvents(events as EventSchema),
      diagnostics: clashes.map(
        (name) => `'${name}' is both a prop and an event.`
      ),
    },
  })
}

export function describeComponent({ periscope }: DefinedComponent) {
  const defaults = { ...periscope.defaults, style: STYLE_SCHEMA.default }
  return {
    description: periscope.description,
    icon: periscope.icon,
    defaultSize: periscope.defaultSize,
    source: periscope.source,
    events: periscope.events,
    diagnostics: periscope.diagnostics,
    position: periscope.position && {
      ...periscope.position.schema,
      default: periscope.position.defaults,
    },
    variants: (periscope.variants ?? []).map((variant) => ({
      name: variant.name,
      description: variant.description,
      defaultSize: variant.defaultSize,
      props: { ...defaults, ...variant.props },
    })),
    defaults,
    schema: {
      ...periscope.schema,
      default: defaults,
      properties: { ...periscope.schema.properties, style: STYLE_SCHEMA },
    },
  }
}
