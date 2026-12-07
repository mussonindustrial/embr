import { ClientStore } from '@inductiveautomation/perspective-client'
import type { DesignerPageStore } from '@inductiveautomation/perspective-designer'

import type { UnknownObject } from '@/api'

type ComponentDrop = {
  type: string
  payload: {
    type: string
    name: string
    props: UnknownObject
    width?: number
    height?: number
  }
}

const DROP_TYPE = 'embr-periscope-react-component'

function parseComponentDrop(event: DragEvent): ComponentDrop | null {
  try {
    const data = event.dataTransfer?.getData('text/plain') ?? ''
    const drop = JSON.parse(data)

    return drop?.type === DROP_TYPE ? drop : null
  } catch {
    return null
  }
}

export function installComponentDrop(clientStore: ClientStore) {
  document.addEventListener(
    'drop',
    (event) => {
      const drop = parseComponentDrop(event)

      if (drop == null) {
        return
      }

      event.preventDefault()
      event.stopPropagation()

      const { type, name, props, width, height } = drop.payload
      const page = clientStore.page as DesignerPageStore

      page.componentManager.addComponents(
        [
          {
            type,
            props,
            meta: { name },
            position: {},
            version: -1,
            events: {},
          },
        ],
        { x: event.clientX, y: event.clientY, width, height }
      )
    },
    true
  )
}
