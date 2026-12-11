import React, {
  Fragment,
  ReactElement,
  ReactNode,
  useContext,
  useEffect,
  useMemo,
  useRef,
} from 'react'

import { joinClasses, replaceEqualDeep } from '@embr-js/utils'

import { ComponentReactContext, ElementSlot } from './context'
import { detachedDelegate } from './delegateEvents'
import { createElementPropSource } from './elementPropSource'
import { ComponentHost, HostedComponent } from './HostedComponent'
import type {
  Child,
  ElementProps,
  PlacedChild,
  DefinedComponent,
  DefinedComponentEvent,
} from './periscopeApi'
import { fillDefaults } from './schema'
import type { UnknownObject } from './types'
import type { PropSource } from './useProp'

type Position = DefinedComponent['periscope']['position']

function createElementChild(
  node: ReactNode,
  index: number,
  position: UnknownObject,
  key: string
): Child {
  return {
    key,
    index,
    name: key,
    type: '',
    position: position as Child['position'],
    selected: false,
    render: (options) => {
      if (options?.className == null && options?.style == null) {
        return <Fragment key={key}>{node}</Fragment>
      }

      const { className, style } = options
      return (
        <div key={key} className={className} style={style}>
          {node}
        </div>
      )
    },
  }
}

function withoutUndefined(values: UnknownObject): UnknownObject {
  return Object.fromEntries(
    Object.entries(values).filter(([, value]) => value !== undefined)
  )
}

function createSilentEventFunctions(
  events: DefinedComponentEvent[]
): UnknownObject {
  return Object.fromEntries(events.map((event) => [event.name, () => {}]))
}

function createChildren(
  position: Position,
  content: ReactNode,
  placed: PlacedChild[] | undefined
): Child[] {
  if (position == null) {
    return []
  }

  const items: PlacedChild[] = []

  if (content != null && content !== false) {
    items.push({ position: {}, node: content, key: 'children' })
  }

  items.push(...(placed ?? []))

  return items.map((item, index) =>
    createElementChild(
      item.node,
      index,
      fillDefaults(position.defaults, item.position),
      item.key ?? `placed-${index}`
    )
  )
}

function useDeepStable<T>(value: T): T {
  const stable = useRef(value)
  stable.current = replaceEqualDeep(stable.current, value)
  return stable.current
}

function useElementPropSource(props: UnknownObject): PropSource {
  const propSource = useMemo(createElementPropSource, [])
  propSource.setGivenProps(props)
  useEffect(() => propSource.notifyListeners(), [propSource, props])
  return propSource
}

export function useElement(
  component: DefinedComponent,
  elementProps: ElementProps
): ReactElement | null {
  const {
    className,
    style,
    children: content,
    placed,
    ...givenProps
  } = elementProps
  const { defaults, events, position } = component.periscope
  const outerContext = useContext(ComponentReactContext)

  const stableGivenProps = useDeepStable<UnknownObject>(givenProps)

  const silentEventFunctions = useMemo(
    () => createSilentEventFunctions(events),
    [events]
  )

  const props = useMemo(
    () =>
      fillDefaults(
        { ...defaults, ...silentEventFunctions },
        withoutUndefined(stableGivenProps)
      ),
    [stableGivenProps, defaults, silentEventFunctions]
  )

  const propSource = useElementPropSource(props)

  const children = useMemo(
    () => createChildren(position, content, placed),
    [content, placed, position]
  )

  const root: ComponentHost['root'] = {
    attributes: (options) => ({
      className: joinClasses(options.className, className),
      style: { ...options.style, ...style },
      ...(options.ref == null ? {} : { ref: options.ref }),
    }),
  }

  const readOuterComponentProps = () => {
    if (outerContext == null) {
      throw new Error(
        'Perspective props are only available inside a React Component.'
      )
    }

    return outerContext.component
  }

  return (
    <HostedComponent
      component={component}
      host={{
        propSource,
        root,
        children,
        ChildSlot: ElementSlot,
        mode: outerContext?.mode ?? 'session',
        delegate: detachedDelegate,
        componentProps: readOuterComponentProps,
      }}
    />
  )
}
