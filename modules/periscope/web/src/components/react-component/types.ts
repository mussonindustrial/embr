import type { ComponentEvents } from '@embr-js/perspective-client'

import type { UnknownObject } from '@/api'

export type ReactComponentProps = UnknownObject & { events?: ComponentEvents }
