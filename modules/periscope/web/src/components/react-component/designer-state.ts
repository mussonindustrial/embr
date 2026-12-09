import { isDesigning, isPreviewing } from '@embr-js/perspective-client'

import type { ComponentMode } from '@/api'

export function currentMode(): ComponentMode {
  if (!isDesigning()) {
    return 'session'
  }

  return isPreviewing() ? 'preview' : 'design'
}
