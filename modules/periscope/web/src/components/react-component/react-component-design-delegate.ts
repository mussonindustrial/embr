import {
  ComponentDefinition,
  ComponentInstanceDef,
  ComponentRegistry,
} from '@inductiveautomation/perspective-client'
import type {
  DetailedRectangle,
  Point,
} from '@inductiveautomation/perspective-common'
import {
  ContainerDesignDelegate,
  DeepSelection,
  DesignerComponentStore,
  Move,
  PreferredLocation,
  SelectionStore,
} from '@inductiveautomation/perspective-designer'
import { reaction } from 'mobx'

import type { Bounds, DefinedComponent, UnknownObject } from '@/api'
import { createHandles } from './handles'
import {
  childPositionAt,
  measureClientBoxes,
  measureClientBox,
  dropIndexAt,
  dropZoneAt,
  findDropZone,
  findElement,
  highlightDropZone,
  isInFlow,
  measureScale,
  writePosition,
} from './placement'
import { findPreviewPosition, setPreviewPosition } from './position-previews'
import { findDefinedComponent } from './react-component'

type PositionProps = DefinedComponent['periscope']['position']

type ClientBoxes = Map<DesignerComponentStore, Bounds>

type ResizedChild = {
  component: DesignerComponentStore
  zone: Element
  startBox: Bounds
}

type Drag = {
  status: 'dragging'
  origin: Point
  container: DesignerComponentStore
  selection: SelectionStore
  components: DesignerComponentStore[]
  startBoxes: ClientBoxes
  startIndexes: number[]
}

type Resize = { status: 'resizing'; origin: Point; children: ResizedChild[] }

type Gesture = { status: 'idle' } | Drag | Resize

type SelectionHold =
  | { status: 'released' }
  | { status: 'held'; release: () => void }

const IDLE: Gesture = { status: 'idle' }

const RELEASED: SelectionHold = { status: 'released' }

const PROJECT_BROWSER_REPLY_MS = 100

function holdSelection(
  selection: SelectionStore,
  components: DesignerComponentStore[]
): () => void {
  const paths = components.map((component) => component.path)

  return reaction(
    () => selection.selection.join(),
    (selected) => {
      if (selected !== paths.join()) {
        selection.selectComponents(paths)
      }
    }
  )
}

function warnNotInSlot(component: DesignerComponentStore, action: string) {
  console.warn(
    `Cannot ${action} '${component.metaName}', it is not inside a ChildSlot.`
  )
}

function getChildren(container: DesignerComponentStore) {
  return container.children as DesignerComponentStore[]
}

function getContainer(
  component: DesignerComponentStore | undefined
): DesignerComponentStore | null {
  return (component?.parent ?? null) as DesignerComponentStore | null
}

function moveAddedChildren(
  container: DesignerComponentStore,
  addressPaths: string[],
  index: number
) {
  const added = getChildren(container).filter((child) =>
    addressPaths.includes(child.addressPathString)
  )

  if (added.length < addressPaths.length) {
    console.warn(
      `Cannot place ${addressPaths.length - added.length} dropped component(s) at index ${index}, the container does not list them yet. They stay at the end.`
    )
  }

  if (added.length > 0) {
    container.reorderChildren(added, index, false)
  }
}

function isSamePoint(a: Point, b: Point) {
  return a.x === b.x && a.y === b.y
}

function shiftBox(box: Bounds, x: number, y: number): Bounds {
  return { ...box, x: box.x + x, y: box.y + y }
}

function measureResizedChildren(
  container: DesignerComponentStore,
  components: DesignerComponentStore[]
): ResizedChild[] {
  return components.flatMap((component) => {
    const zone = findDropZone(container, component)
    const startBox = measureClientBox(component)

    if (zone == null) {
      warnNotInSlot(component, 'resize')
      return []
    }

    if (startBox == null) {
      return []
    }

    return [{ component, zone, startBox }]
  })
}

function resizedClientBox(
  startBox: Bounds,
  original: DetailedRectangle,
  next: DetailedRectangle
): Bounds {
  const scale = original.width > 0 ? startBox.width / original.width : 1

  return {
    x: startBox.x + (next.x - original.x) * scale,
    y: startBox.y + (next.y - original.y) * scale,
    width: next.width * scale,
    height: next.height * scale,
  }
}

function flowDropIndex(
  zone: Element | null,
  siblings: DesignerComponentStore[],
  location?: PreferredLocation
): number | null {
  if (zone == null || location == null) {
    return null
  }

  const siblingInZone = siblings
    .map(findElement)
    .find((element) => element != null && zone.contains(element))

  if (!isInFlow(zone, siblingInZone)) {
    return null
  }

  return dropIndexAt(zone, siblings, location)
}

function newChildPosition(
  definition: ComponentDefinition,
  positionProps: PositionProps,
  zone: Element | null,
  location?: PreferredLocation
): UnknownObject {
  const positionNames = Object.keys(positionProps?.schema.properties ?? {})
  const keptPosition = Object.fromEntries(
    Object.entries(definition.position ?? {}).filter(([name]) =>
      positionNames.includes(name)
    )
  )

  const size = ComponentRegistry.getMeta(definition.type)?.getDefaultSize()
  const scale = zone == null ? 1 : measureScale(zone)

  let client: Bounds | null = null

  if (location != null) {
    const width = Number(location.width ?? size?.width) || 0
    const height = Number(location.height ?? size?.height) || 0

    client = {
      x: location.x,
      y: location.y,
      width: width * scale,
      height: height * scale,
    }
  }

  return {
    ...positionProps?.defaults,
    ...keptPosition,
    ...childPositionAt(zone, client, 'drop'),
  }
}

function commitDrag({ container, selection, components, startIndexes }: Drag) {
  components.forEach((component) => {
    const position = findPreviewPosition(component)

    if (position != null) {
      setPreviewPosition(component)
      writePosition(component, position)
    }
  })

  const endIndexes = container.childrenIndexes

  if (startIndexes.join() !== endIndexes.join()) {
    selection.parent.onUndoableAction('undo-reorder-children', {
      path: container.addressPathString,
      previousChildrenIndexes: startIndexes,
      newChildrenIndexes: endIndexes,
    })
  }
}

export class ReactComponentDesignDelegate implements ContainerDesignDelegate {
  readonly type: string
  isContainer = true as const

  private gesture: Gesture = IDLE
  private selectionHold: SelectionHold = RELEASED

  constructor(type: string) {
    this.type = type
  }

  createHandles(selection: SelectionStore) {
    return createHandles(selection, this.applyResize)
  }

  applyResize = (
    originals: Map<string, DetailedRectangle>,
    bounds: Map<string, DetailedRectangle>,
    components: DesignerComponentStore[],
    move?: Move
  ) => {
    if (move == null) {
      this.finishGesture()
      return
    }

    const container = getContainer(components[0])

    if (container == null) {
      console.warn('Cannot resize children that have no container.')
      return
    }

    const { children } = this.continueResize(container, components, move.origin)

    children.forEach(({ component, zone, startBox }) => {
      const original = originals.get(component.path)
      const next = bounds.get(component.path)

      if (original == null || next == null) {
        console.warn(
          `Cannot resize '${component.metaName}', the Designer gave no bounds for it.`
        )
        return
      }

      const client = resizedClientBox(startBox, original, next)
      writePosition(component, childPositionAt(zone, client, 'resize'))
    })
  }

  addNewComponents(
    definitions: ComponentDefinition[],
    _selection: SelectionStore,
    container: DesignerComponentStore,
    location?: PreferredLocation
  ): ComponentInstanceDef[] {
    const positionProps = findDefinedComponent(this.type)?.periscope.position
    const zone = location == null ? null : dropZoneAt(container, location)
    const siblings = [...getChildren(container)]
    const index = flowDropIndex(zone, siblings, location)

    const added = definitions.map((definition) => {
      const component = {
        ...definition,
        position: newChildPosition(definition, positionProps, zone, location),
      }

      return { component, addressPath: container._addComponent(component) }
    })

    if (index != null && index < siblings.length) {
      const addressPaths = added.map(({ addressPath }) => addressPath)
      moveAddedChildren(container, addressPaths, index)
    }

    return added
  }

  onMove(
    move: Move | undefined,
    selection: SelectionStore,
    _initialPositions: Map<string, unknown>,
    selected: DesignerComponentStore[],
    parent: DeepSelection
  ) {
    const container = parent.component

    if (move == null) {
      this.finishGesture()
      return
    }

    if (move.sourceEventType === 'key') {
      this.finishGesture()
      this.nudge(container, selected, move)
      return
    }

    this.drag(container, selected, selection, move)
  }

  private finishGesture() {
    const gesture = this.gesture
    this.gesture = IDLE
    highlightDropZone(null)

    if (gesture.status === 'dragging') {
      commitDrag(gesture)
    }
  }

  private continueResize(
    container: DesignerComponentStore,
    components: DesignerComponentStore[],
    origin: Point
  ) {
    const gesture = this.gesture

    if (gesture.status === 'resizing' && isSamePoint(gesture.origin, origin)) {
      return gesture
    }

    this.finishGesture()

    const started: Resize = {
      status: 'resizing',
      origin,
      children: measureResizedChildren(container, components),
    }

    this.gesture = started
    return started
  }

  private continueDrag(
    container: DesignerComponentStore,
    selected: DesignerComponentStore[],
    selection: SelectionStore,
    origin: Point
  ) {
    const gesture = this.gesture

    if (gesture.status === 'dragging' && isSamePoint(gesture.origin, origin)) {
      return gesture
    }

    this.finishGesture()

    const started: Drag = {
      status: 'dragging',
      origin,
      container,
      selection,
      components: selected,
      startBoxes: measureClientBoxes(selected),
      startIndexes: [...container.childrenIndexes],
    }

    this.gesture = started
    return started
  }

  private holdSelectionAfterReorder(
    selection: SelectionStore,
    components: DesignerComponentStore[]
  ) {
    this.releaseSelection()

    const stopHolding = holdSelection(selection, components)
    const timeout = setTimeout(
      () => this.releaseSelection(),
      PROJECT_BROWSER_REPLY_MS
    )

    this.selectionHold = {
      status: 'held',
      release: () => {
        clearTimeout(timeout)
        stopHolding()
      },
    }
  }

  private releaseSelection() {
    const hold = this.selectionHold
    this.selectionHold = RELEASED

    if (hold.status === 'held') {
      hold.release()
    }
  }

  private nudge(
    container: DesignerComponentStore,
    selected: DesignerComponentStore[],
    move: Move
  ) {
    selected.forEach((component) => {
      const zone = findDropZone(container, component)
      const box = measureClientBox(component)

      if (zone == null) {
        warnNotInSlot(component, 'nudge')
        return
      }

      if (box == null) {
        return
      }

      const scale = measureScale(zone)
      const moved = shiftBox(box, move.delta.x * scale, move.delta.y * scale)

      writePosition(component, childPositionAt(zone, moved, 'move'))
    })
  }

  private drag(
    container: DesignerComponentStore,
    selected: DesignerComponentStore[],
    selection: SelectionStore,
    move: Move
  ) {
    const { origin, target } = move
    const { components, startBoxes } = this.continueDrag(
      container,
      selected,
      selection,
      origin
    )

    const zone = dropZoneAt(container, target)
    highlightDropZone(zone)

    if (zone == null) {
      return
    }

    components.forEach((component) => {
      const startBox = startBoxes.get(component)
      const client =
        startBox == null
          ? null
          : shiftBox(startBox, target.x - origin.x, target.y - origin.y)

      const position = childPositionAt(zone, client, 'move')
      const current = JSON.stringify(findPreviewPosition(component))

      if (current !== JSON.stringify(position)) {
        setPreviewPosition(component, position)
      }
    })

    if (isInFlow(zone, findElement(components[0]))) {
      this.reorder(container, components, selection, zone, target)
    }
  }

  private reorder(
    container: DesignerComponentStore,
    components: DesignerComponentStore[],
    selection: SelectionStore,
    zone: Element,
    target: Point
  ) {
    const children = getChildren(container)
    const siblings = children.filter((child) => !components.includes(child))
    const index = dropIndexAt(zone, siblings, target)

    const first = children.indexOf(components[0])
    const currentRun = children.slice(first, first + components.length)
    const isInPlace =
      first === index &&
      currentRun.every((child, offset) => child === components[offset])

    if (isInPlace) {
      return
    }

    this.holdSelectionAfterReorder(selection, components)
    container.reorderChildren(components, index, false)
  }
}
