import getDesignerStore from '../getDesignerStore'

type Selection = {
  selection?: { selectedComponents: { path?: string }[] }
}

/**
 * The paths of the components selected in the Perspective Designer.
 * @returns one path per selected component, and none outside the Designer
 */
export default function getSelectedPaths(): string[] {
  const designer = getDesignerStore() as Selection | undefined
  const selected = designer?.selection?.selectedComponents ?? []
  return selected.map((component) => component.path ?? '')
}
