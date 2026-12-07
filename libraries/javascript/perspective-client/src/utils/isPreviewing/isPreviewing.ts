import getDesignerStore from '../getDesignerStore'

/**
 * Whether the Perspective Designer is in preview mode.
 * @returns true in the Designer's preview mode, false in design mode and in a session
 */
export default function isPreviewing(): boolean {
  const designer = getDesignerStore() as { isPreviewing?: boolean } | undefined
  return designer?.isPreviewing === true
}
