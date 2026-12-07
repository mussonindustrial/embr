import getClientStore from '../getClientStore'

/**
 * Whether the page is running inside the Perspective Designer.
 * @returns true in the Designer, in design and in preview mode alike
 */
export default function isDesigning(): boolean {
  return getClientStore()?.isDesigner === true
}
