import { ClientStore } from '@inductiveautomation/perspective-client'
import { describeComponent, DefinedComponent, UnknownObject } from '@/api'
import { waitForClientResourceStore } from '@/util'

type Payload = Parameters<ClientStore['connection']['send']>[1]

type Message = [protocol: string, payload: Payload]

type ComponentDefaults = Record<
  string,
  {
    defaults: UnknownObject
    positionDefaults?: UnknownObject
  }
>

type DefaultsState =
  | { status: 'loading' }
  | { status: 'unavailable' }
  | { status: 'loaded'; defaults: ComponentDefaults }

const PROTOCOL = {
  DEFAULTS: 'periscope-component-defaults',
}

const VIEW_START_PROTOCOLS = new Set(['view-start', 'view-restart'])

function readComponentDefaults(
  components: Map<string, DefinedComponent>
): ComponentDefaults {
  return Object.fromEntries(
    [...components].map(([id, component]) => {
      const { defaults, position } = describeComponent(component)

      if (position == null) {
        return [id, { defaults }]
      }

      return [id, { defaults, positionDefaults: position.default }]
    })
  )
}

async function loadComponentDefaults(): Promise<DefaultsState> {
  const store = await waitForClientResourceStore()
  const components = await store.getComponents()

  if (components.size === 0) {
    return { status: 'unavailable' }
  }

  return { status: 'loaded', defaults: readComponentDefaults(components) }
}

function warnDefaultsUnavailable(error: unknown): DefaultsState {
  console.warn(
    'Cannot send component defaults, components did not load.',
    error
  )
  return { status: 'unavailable' }
}

export function installComponentDefaults(clientStore: ClientStore) {
  const connection = clientStore.connection
  const sendToGateway = connection.send.bind(connection)
  const viewStartsAwaitingDefaults: Message[] = []
  let state: DefaultsState = { status: 'loading' }
  let socketHoldingDefaults: WebSocket | null = null

  const sendDefaultsOncePerSocket = (defaults: ComponentDefaults) => {
    const isAlreadySent = connection.webSocket === socketHoldingDefaults

    if (isAlreadySent) {
      return
    }

    socketHoldingDefaults = connection.webSocket
    sendToGateway(PROTOCOL.DEFAULTS, defaults)
  }

  const sendAfterDefaults = (protocol: string, payload: Payload) => {
    if (state.status === 'loaded') {
      sendDefaultsOncePerSocket(state.defaults)
    }

    sendToGateway(protocol, payload)
  }

  const finishLoading = (loaded: DefaultsState) => {
    state = loaded

    viewStartsAwaitingDefaults
      .splice(0)
      .forEach(([protocol, payload]) => sendAfterDefaults(protocol, payload))
  }

  const sendHoldingViewStarts = (protocol: string, payload: Payload) => {
    const isViewStart = VIEW_START_PROTOCOLS.has(protocol)

    if (state.status === 'loading' && isViewStart) {
      viewStartsAwaitingDefaults.push([protocol, payload])
      return
    }

    sendAfterDefaults(protocol, payload)
  }

  connection.send = sendHoldingViewStarts

  loadComponentDefaults().catch(warnDefaultsUnavailable).then(finishLoading)
}
