import React, {
  Children,
  cloneElement,
  createContext,
  CSSProperties,
  ElementType,
  forwardRef,
  isValidElement,
  ReactElement,
  ReactNode,
  Ref,
  useContext,
} from 'react'
import {
  joinClasses,
  mergeProps,
  useIsomorphicLayoutEffect,
  useMergedRef,
} from '@embr-js/utils'

import type { ComponentContext } from './periscopeApi'
import type { UnknownObject } from './types'

export type RootOptions = {
  className?: string
  style?: CSSProperties
  ref?: Ref<HTMLElement>
}

export type RootHost = {
  attributes(options: RootOptions): object
  countMountedRoot(): () => void
  setElement?: (element: Element | null) => void
}

type RootElementProps = {
  as?: ElementType
  asChild?: boolean
  className?: string
  style?: CSSProperties
  children?: ReactNode
  [name: string]: unknown
}

export const RootContext = createContext<RootHost | null>(null)

function onlyChild(children: ReactNode): ReactElement<UnknownObject> {
  const child = Children.only(children)

  if (!isValidElement(child)) {
    throw new Error('Root with asChild must have exactly one element child.')
  }

  return child as ReactElement<UnknownObject>
}

export const Root = forwardRef<HTMLElement, RootElementProps>(
  function Root(props, forwardedRef) {
    const { as, asChild, className, style, children, ...rest } =
      props as RootElementProps
    const host = useContext(RootContext)

    if (host == null) {
      throw new Error('Root must be used inside a React Component.')
    }

    useIsomorphicLayoutEffect(
      () => host.countMountedRoot(),
      [host.countMountedRoot]
    )

    const child = asChild ? onlyChild(children) : null
    const {
      className: childClassName,
      style: childStyle,
      ...childProps
    } = (child?.props ?? {}) as RootElementProps

    const childRef = (child as { ref?: Ref<HTMLElement> } | null)?.ref
    const ref = useMergedRef<HTMLElement>(
      forwardedRef,
      childRef,
      host.setElement
    )

    const attributes = mergeProps(
      host.attributes({
        className: joinClasses(className, childClassName),
        style: { ...style, ...childStyle },
        ref,
      }) as UnknownObject,
      rest
    )

    if (child != null) {
      return cloneElement(child, mergeProps(attributes, childProps))
    }

    const Tag = (as ?? 'div') as ElementType

    return <Tag {...attributes}>{children}</Tag>
  }
) as ComponentContext['Root']
