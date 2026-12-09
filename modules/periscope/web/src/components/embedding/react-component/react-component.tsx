import React, {
  ComponentType,
  lazy,
  MutableRefObject,
  Suspense,
  useMemo,
  useRef,
  useState,
  useSyncExternalStore,
} from 'react'
import {
  ComponentStoreDelegate,
  PlainObject,
} from '@inductiveautomation/perspective-client'
import {
  ComponentDelegateJavaScriptProxy,
  ComponentEvents,
  createPropertyTreeSource,
  getScriptTransform,
  JavaScriptRunEvent,
  useComponentEvents,
} from '@embr-js/perspective-client'
import { transformProps } from '@embr-js/utils'

import {
  createAttributesKey,
  ComponentDelegate,
  createDelegateEvents,
  detachedDelegate,
  HostedComponent,
  DefinedComponent,
  PropSource,
  UnknownObject,
} from '@/api'
import { waitForClientResourceStore } from '@/util'
import { rootAttributes } from './attributes'
import { ChildSlot, useChildren, useSelectedChild } from './children'
import { currentMode } from './designer-state'
import type { PerspectiveProps } from './types'
import { createComponentPropSource } from './prop-source'
import { findProxyTarget } from './proxy-target'
import './react-component.css'

type PerspectiveRef = MutableRefObject<PerspectiveProps>

type ReactComponentViewProps = {
  perspective: PerspectiveProps
  source: PropSource
}

type ResolvedComponentProps = ReactComponentViewProps & {
  component: DefinedComponent
}

type EventFunctions = Record<string, (event?: PlainObject) => void>

function useEventFunctions(
  component: DefinedComponent,
  perspective: PerspectiveRef
): EventFunctions {
  return useMemo(
    () =>
      Object.fromEntries(
        component.periscope.events.map(({ name }) => [
          name,
          (event?: PlainObject) => {
            const { componentEvents } = perspective.current
            return componentEvents.fireComponentEvent(name, event ?? {})
          },
        ])
      ),
    [component, perspective]
  )
}

function usePerspectiveChildren(
  component: DefinedComponent,
  perspective: PerspectiveProps
) {
  const children = useChildren(
    perspective.store,
    component.periscope.position?.defaults
  )
  const selectedChild = useSelectedChild(children)

  return useMemo(
    () =>
      children.items.map((child) =>
        child === selectedChild ? { ...child, selected: true } : child
      ),
    [children, selectedChild]
  )
}

function findDelegate(
  perspective: PerspectiveProps
): ReactComponentDelegate | undefined {
  const delegate = perspective.store.delegate

  if (delegate instanceof ReactComponentDelegate) {
    return delegate
  }

  return undefined
}

function ResolvedComponent({
  component,
  perspective,
  source,
}: ResolvedComponentProps) {
  const latest = useRef(perspective)
  latest.current = perspective

  const children = usePerspectiveChildren(component, perspective)
  const eventFunctions = useEventFunctions(component, latest)

  const props = useMemo(
    () => createComponentPropSource(component, source, eventFunctions),
    [component, source, eventFunctions]
  )

  const attributes = rootAttributes(perspective)
  const delegate = findDelegate(perspective)

  return (
    <HostedComponent
      component={component}
      host={{
        props,
        root: {
          attributesKey: createAttributesKey(
            attributes.className,
            attributes.style
          ),
          attributes: (options) => rootAttributes(latest.current, options),
          setElement: delegate?.setProxyElement,
        },
        context: {
          children,
          ChildSlot,
          mode: currentMode(),
          delegate: delegate?.componentDelegate ?? detachedDelegate,
        },
        setProxyTarget: delegate?.setProxyTarget,
        perspective: () => latest.current,
      }}
    />
  )
}

function resolveComponent(id: string): ComponentType<ReactComponentViewProps> {
  return lazy(async () => {
    const store = await waitForClientResourceStore()
    const component = await store.getComponent(id)

    if (component == null) {
      return {
        default: () => {
          throw new Error(`React Component '${id}' not found.`)
        },
      }
    }

    return {
      default: (props: ReactComponentViewProps) => (
        <ResolvedComponent component={component} {...props} />
      ),
    }
  }) as ComponentType<ReactComponentViewProps>
}

function findLoadedComponent(id: string) {
  return Embr?.clientResources?.components.get(id)
}

export function createReactComponent(id: string) {
  const Resolved = resolveComponent(id)

  return function ProjectViewComponent(props: PerspectiveProps) {
    const latest = useRef(props)
    latest.current = props

    const source = useMemo(
      () =>
        createPropertyTreeSource(
          props.store.props,
          (tree) =>
            transformProps(tree.read(), [
              getScriptTransform(latest.current, props.store),
            ]) as UnknownObject
        ),
      [props.store]
    )

    const { events } = useSyncExternalStore(source.subscribe, source.read) as {
      events?: ComponentEvents
    }

    useComponentEvents(props.store, events ?? {}, undefined)

    const [loaded] = useState(() => findLoadedComponent(id))

    if (loaded != null) {
      return (
        <ResolvedComponent
          component={loaded}
          perspective={props}
          source={source}
        />
      )
    }

    return (
      <Suspense fallback={<div {...rootAttributes(props)} />}>
        <Resolved perspective={props} source={source} />
      </Suspense>
    )
  }
}

export class ReactComponentDelegate extends ComponentStoreDelegate {
  private readonly events = createDelegateEvents()
  private readonly javaScriptProxy =
    new ComponentDelegateJavaScriptProxy<object>(this)
  private element: Element | null = null
  private target: unknown = undefined

  readonly componentDelegate: ComponentDelegate = {
    fireEvent: (name, event = {}) => this.fireEvent(name, event),
    onEvent: this.events.on,
  }

  readonly setProxyElement = (element: Element | null) => {
    this.element = element
  }

  readonly setProxyTarget = (target: unknown) => {
    this.target = target
  }

  handleEvent(eventName: string, eventObject: UnknownObject): void {
    if (this.javaScriptProxy.handles(eventName)) {
      this.javaScriptProxy.setRef(findProxyTarget(this.target, this.element))
      this.javaScriptProxy.handleEvent(
        eventObject as unknown as JavaScriptRunEvent
      )
      return
    }

    this.events.emit(eventName, eventObject)
  }
}
