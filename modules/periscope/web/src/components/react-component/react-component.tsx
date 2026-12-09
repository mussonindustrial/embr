import React, {
  MutableRefObject,
  useEffect,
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

type LoadedComponent = DefinedComponent | 'missing'

type LoadedReactComponentProps = {
  component: DefinedComponent
  perspectiveProps: PerspectiveProps
  source: PropSource
}

type EventFunctions = Record<string, (event?: PlainObject) => void>

function useEventFunctions(
  component: DefinedComponent,
  latest: PerspectiveRef
): EventFunctions {
  return useMemo(
    () =>
      Object.fromEntries(
        component.periscope.events.map(({ name }) => [
          name,
          (event?: PlainObject) => {
            const { componentEvents } = latest.current
            return componentEvents.fireComponentEvent(name, event ?? {})
          },
        ])
      ),
    [component, latest]
  )
}

function usePerspectiveChildren(
  component: DefinedComponent,
  perspectiveProps: PerspectiveProps
) {
  const children = useChildren(
    perspectiveProps.store,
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
  perspectiveProps: PerspectiveProps
): ReactComponentDelegate | undefined {
  const delegate = perspectiveProps.store.delegate

  if (delegate instanceof ReactComponentDelegate) {
    return delegate
  }

  return undefined
}

function LoadedReactComponent({
  component,
  perspectiveProps,
  source,
}: LoadedReactComponentProps) {
  const latest = useRef(perspectiveProps)
  latest.current = perspectiveProps

  const children = usePerspectiveChildren(component, perspectiveProps)
  const eventFunctions = useEventFunctions(component, latest)

  const props = useMemo(
    () => createComponentPropSource(component, source, eventFunctions),
    [component, source, eventFunctions]
  )

  const attributes = rootAttributes(perspectiveProps)
  const delegate = findDelegate(perspectiveProps)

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

async function loadComponent(id: string): Promise<LoadedComponent> {
  try {
    const store = await waitForClientResourceStore()
    return (await store.getComponent(id)) ?? 'missing'
  } catch {
    return 'missing'
  }
}

function useDefinedComponent(id: string): DefinedComponent | undefined {
  const [component, setComponent] = useState<LoadedComponent | undefined>(() =>
    Embr?.clientResources?.findComponent(id)
  )
  const isLoading = component === undefined

  useEffect(() => {
    if (!isLoading) {
      return
    }

    let isMounted = true

    void loadComponent(id).then((loaded) => {
      if (isMounted) {
        setComponent(() => loaded)
      }
    })

    return () => {
      isMounted = false
    }
  }, [id, isLoading])

  if (component === 'missing') {
    throw new Error(`React Component '${id}' not found.`)
  }

  return component
}

function usePropSource(perspectiveProps: PerspectiveProps): PropSource {
  const latest = useRef(perspectiveProps)
  latest.current = perspectiveProps

  const { store } = perspectiveProps

  return useMemo(
    () =>
      createPropertyTreeSource(
        store.props,
        (tree) =>
          transformProps(tree.read(), [
            getScriptTransform(latest.current, store),
          ]) as UnknownObject
      ),
    [store]
  )
}

export function createReactComponent(id: string) {
  return function ReactComponentView(perspectiveProps: PerspectiveProps) {
    const source = usePropSource(perspectiveProps)

    const { events } = useSyncExternalStore(source.subscribe, source.read) as {
      events?: ComponentEvents
    }

    useComponentEvents(perspectiveProps.store, events ?? {}, undefined)

    const component = useDefinedComponent(id)

    if (component == null) {
      return <div {...rootAttributes(perspectiveProps)} />
    }

    return (
      <LoadedReactComponent
        component={component}
        perspectiveProps={perspectiveProps}
        source={source}
      />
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
