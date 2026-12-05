import type { ComponentProps } from '@inductiveautomation/perspective-client'
import type { ComponentEvents } from '@embr-js/perspective-client'

import type { UnknownObject } from '@/api'

export type PerspectiveProps = ComponentProps<
  UnknownObject & { events?: ComponentEvents }
>
