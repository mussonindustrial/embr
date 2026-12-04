import type { UnknownObject } from '@/api'

type PreviewPositionListener = () => void

const previewPositions = new WeakMap<object, UnknownObject>()
const previewPositionListeners = new Set<PreviewPositionListener>()

export function findPreviewPosition(
  component: object
): UnknownObject | undefined {
  return previewPositions.get(component)
}

export function setPreviewPosition(
  component: object,
  position?: UnknownObject
) {
  if (position == null) {
    previewPositions.delete(component)
  } else {
    previewPositions.set(component, position)
  }

  previewPositionListeners.forEach((listener) => listener())
}

export function onPreviewPosition(listener: PreviewPositionListener) {
  previewPositionListeners.add(listener)

  return () => {
    previewPositionListeners.delete(listener)
  }
}
