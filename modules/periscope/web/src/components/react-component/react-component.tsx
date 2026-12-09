import React, {
  MutableRefObject,
  useEffect,
  useMemo,
  useRef,
  useSyncExternalStore,
} from 'react'
import {
  AbstractUIElementStore,
  ComponentMeta,
  ComponentProps,
  ComponentStore,
  ComponentStoreDelegate,
  PComponent,
  PlainObject,
  PropertyTree,
} from '@inductiveautomation/perspective-client'
import type { SizeObject } from '@inductiveautomation/perspective-common'
import {
  ComponentDelegateJavaScriptProxy,
  createPropertyTreeSource,
  getScriptTransform,
  JavaScriptRunEvent,
  useComponentEvents,
} from '@embr-js/perspective-client'
import { transformProps } from '@embr-js/utils'

import {
  ComponentDelegate,
  ComponentHost,
  createDelegateEvents,
  detachedDelegate,
  HostedComponent,
  DefinedComponent,
  DefinedComponentEvent,
  PropSource,
  toComponentId,
  UnknownObject,
} from '@/api'
import { rootAttributes } from './attributes'
import { useComponentLoad } from './component-load'
import { ChildSlot, useChildren, useSelectedChild } from './children'
import { currentMode } from './designer-state'
import type { ReactComponentProps } from './types'
import { createComponentPropSource } from './prop-source'
import { findProxyTarget } from './proxy-target'
import './react-component.css'

type ComponentPropsRef = MutableRefObject<ComponentProps<ReactComponentProps>>

type FireEventFunctions = Record<string, (event?: PlainObject) => void>

type LoadedReactComponentProps = {
  component: DefinedComponent
  delegate: ReactComponentDelegate | null
  latestComponentProps: ComponentPropsRef
  componentPropSource: PropSource<ReactComponentProps>
}

function useLatest<T>(value: T): MutableRefObject<T> {
  const latest = useRef(value)
  latest.current = value
  return latest
}

function useComponentPropSource(
  store: ComponentStore,
  latestComponentProps: ComponentPropsRef
): PropSource<ReactComponentProps> {
  return useMemo(
    () =>
      createPropertyTreeSource(
        store.props,
        (tree) =>
          transformProps(tree.read(), [
            getScriptTransform(latestComponentProps.current, store),
          ]) as ReactComponentProps
      ),
    [store, latestComponentProps]
  )
}

function useConfiguredEvents(
  store: ComponentStore,
  componentPropSource: PropSource<ReactComponentProps>
) {
  const { events } = useSyncExternalStore(
    componentPropSource.subscribe,
    componentPropSource.read
  )

  useComponentEvents(store, events ?? {}, undefined)
}

function useFireEventFunctions(
  events: DefinedComponentEvent[],
  latestComponentProps: ComponentPropsRef
): FireEventFunctions {
  return useMemo(
    () =>
      Object.fromEntries(
        events.map(({ name }) => [
          name,
          (event?: PlainObject) => {
            const { componentEvents } = latestComponentProps.current
            return componentEvents.fireComponentEvent(name, event ?? {})
          },
        ])
      ),
    [events, latestComponentProps]
  )
}

function useChildrenWithSelection(
  store: ComponentStore,
  positionDefaults: UnknownObject | undefined
) {
  const children = useChildren(store, positionDefaults)
  const selectedChild = useSelectedChild(children)

  return useMemo(
    () =>
      children.items.map((child) =>
        child === selectedChild ? { ...child, selected: true } : child
      ),
    [children, selectedChild]
  )
}

function findDelegate(store: ComponentStore): ReactComponentDelegate | null {
  const { delegate } = store
  return delegate instanceof ReactComponentDelegate ? delegate : null
}

function useDelegate(
  id: string,
  store: ComponentStore
): ReactComponentDelegate | null {
  const delegate = findDelegate(store)
  const isMissing = delegate == null

  useEffect(() => {
    if (isMissing) {
      console.warn(
        `React Component '${id}' has no component delegate. Its delegate events and JavaScript proxy will not work.`
      )
    }
  }, [id, isMissing])

  return delegate
}

function LoadedReactComponent({
  component,
  delegate,
  latestComponentProps,
  componentPropSource,
}: LoadedReactComponentProps) {
  const { store } = latestComponentProps.current
  const { events, position } = component.periscope

  const children = useChildrenWithSelection(store, position?.defaults)
  const fireEventFunctions = useFireEventFunctions(events, latestComponentProps)

  const hostedPropSource = useMemo(
    () =>
      createComponentPropSource(
        component,
        componentPropSource,
        fireEventFunctions
      ),
    [component, componentPropSource, fireEventFunctions]
  )

  const root: ComponentHost['root'] = {
    attributes: (options) =>
      rootAttributes(latestComponentProps.current, options),
    setElement: delegate?.setRootElement,
  }

  const context: ComponentHost['context'] = {
    children,
    ChildSlot,
    mode: currentMode(),
    delegate: delegate?.componentDelegate ?? detachedDelegate,
  }

  return (
    <HostedComponent
      component={component}
      host={{
        props: hostedPropSource,
        root,
        context,
        setProxyTarget: delegate?.setJavaScriptProxyTarget,
        perspective: () => latestComponentProps.current,
      }}
    />
  )
}

export function createReactComponent(id: string) {
  return function ReactComponentView(
    componentProps: ComponentProps<ReactComponentProps>
  ) {
    const { store } = componentProps
    const latestComponentProps = useLatest(componentProps)

    const componentPropSource = useComponentPropSource(
      store,
      latestComponentProps
    )
    useConfiguredEvents(store, componentPropSource)

    const load = useComponentLoad(id)
    const delegate = useDelegate(id, store)

    if (load.status === 'loading') {
      return <div {...rootAttributes(componentProps)} />
    }

    if (load.status === 'missing') {
      throw new Error(`React Component '${id}' not found.`)
    }

    if (load.status === 'failed') {
      throw new Error(`React Component '${id}' failed to load.`, {
        cause: load.error,
      })
    }

    return (
      <LoadedReactComponent
        component={load.component}
        delegate={delegate}
        latestComponentProps={latestComponentProps}
        componentPropSource={componentPropSource}
      />
    )
  }
}

export class ReactComponentDelegate extends ComponentStoreDelegate {
  private readonly events = createDelegateEvents()
  private readonly javaScriptProxy =
    new ComponentDelegateJavaScriptProxy<object>(this)
  private rootElement: Element | null = null
  private javaScriptProxyTarget: unknown = undefined

  readonly componentDelegate: ComponentDelegate = {
    fireEvent: (name, event = {}) => this.fireEvent(name, event),
    onEvent: this.events.on,
  }

  readonly setRootElement = (element: Element | null) => {
    this.rootElement = element
  }

  readonly setJavaScriptProxyTarget = (target: unknown) => {
    this.javaScriptProxyTarget = target
  }

  handleEvent(eventName: string, eventObject: UnknownObject): void {
    if (this.javaScriptProxy.handles(eventName)) {
      this.javaScriptProxy.setRef(
        findProxyTarget(this.javaScriptProxyTarget, this.rootElement)
      )
      this.javaScriptProxy.handleEvent(
        eventObject as unknown as JavaScriptRunEvent
      )
      return
    }

    this.events.emit(eventName, eventObject)
  }
}

export function findDefinedComponent(type: string): DefinedComponent | null {
  return Embr?.clientResources?.findComponent(toComponentId(type)) ?? null
}

export class ReactComponentMeta implements ComponentMeta {
  private readonly type: string
  private readonly component: PComponent

  constructor(type: string) {
    this.type = type
    this.component = createReactComponent(toComponentId(type)) as PComponent
  }

  getComponentType(): string {
    return this.type
  }

  get isContainer(): boolean {
    return findDefinedComponent(this.type)?.periscope.position != null
  }

  get isDeepSelectable(): boolean {
    return this.isContainer
  }

  private get defaultSize() {
    return findDefinedComponent(this.type)?.periscope.defaultSize
  }

  getRootDefaultSize(): UnknownObject {
    return this.defaultSize ?? { width: 800, height: 600 }
  }

  getDefaultSize(): SizeObject {
    return this.defaultSize ?? { width: 300, height: 300 }
  }

  createDelegate(component: AbstractUIElementStore): ComponentStoreDelegate {
    return new ReactComponentDelegate(component)
  }

  getPropsReducer(tree: PropertyTree): UnknownObject {
    return { ...tree.read(), style: tree.readStyle('style') }
  }

  getViewComponent(): PComponent {
    return this.component
  }
}
