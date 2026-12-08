import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { ClientResourceDefinition } from '../../src/stores/clientBundle'
import {
  BundledModule,
  moduleUrls,
  replaceImports,
} from '../../src/stores/moduleUrls'

describe('replaceImports', () => {
  it('replaces only the specifiers at the given positions', () => {
    const source = `import a from '/a'; const text = "from '/a'"; import('/b')`
    const first = source.indexOf('/a')
    const second = source.lastIndexOf('/b')

    const replaced = replaceImports(
      source,
      [
        [first, first + 2],
        [second, second + 2],
      ],
      (specifier) => `https://host${specifier}`
    )

    expect(replaced).toBe(
      `import a from 'https://host/a'; const text = "from '/a'"; import('https://host/b')`
    )
  })

  it('returns the source when there are no imports', () => {
    expect(replaceImports('const a = 1', [], () => 'unused')).toBe(
      'const a = 1'
    )
  })

  it('passes the resource of an import to the resolver', () => {
    const source = `import a from '/a'; import b from '/b'`
    const first = source.indexOf('/a')
    const second = source.indexOf('/b')

    const replaced = replaceImports(
      source,
      [
        [first, first + 2, 'lib/a'],
        [second, second + 2],
      ],
      (specifier, resource) => resource ?? specifier
    )

    expect(replaced).toBe(`import a from 'lib/a'; import b from '/b'`)
  })

  it('reads positions as UTF-16 code units', () => {
    const source = `const face = '😀'; import a from '/a'`
    const start = source.indexOf('/a')

    expect(replaceImports(source, [[start, start + 2]], () => '/b')).toBe(
      `const face = '😀'; import a from '/b'`
    )
  })
})

describe('moduleUrls', () => {
  const origin = 'https://host'
  const toUrl = (path: string) => `/resource/${encodeURI(path)}`

  let blobs: Map<string, Blob>

  function resource(
    path: string,
    resources: string[] = []
  ): ClientResourceDefinition {
    return { path, type: 'script', imports: { resources, modules: [] } }
  }

  function module(imports: Record<string, string | undefined>): BundledModule {
    const lines = Object.keys(imports).map(
      (specifier) => `import '${specifier}'`
    )
    const source = lines.join('\n')

    return {
      source,
      imports: Object.entries(imports).map(([specifier, path]) => {
        const start = source.indexOf(specifier)
        const end = start + specifier.length

        return path == null ? [start, end] : [start, end, path]
      }),
    }
  }

  function sourceOf(url: string | undefined): Promise<string> {
    return blobs.get(url ?? '')!.text()
  }

  beforeEach(() => {
    blobs = new Map()

    vi.stubGlobal('window', { location: { origin } })
    vi.spyOn(URL, 'createObjectURL').mockImplementation((blob) => {
      const url = `blob:${blobs.size}`
      blobs.set(url, blob as Blob)
      return url
    })
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('points an import at the bundled module of its resource', async () => {
    const urls = moduleUrls({
      manifest: {
        hash: 'abc',
        resources: [resource('Card', ['lib/util']), resource('lib/util')],
      },
      modules: {
        Card: module({ '/rewritten/by/a/proxy': 'lib/util' }),
        'lib/util': module({}),
      },
      toUrl,
    })

    expect(await sourceOf(urls.get('Card'))).toContain(
      `import '${urls.get('lib/util')}'`
    )
  })

  it('finds a resource whose path needs encoding', async () => {
    const urls = moduleUrls({
      manifest: {
        hash: 'abc',
        resources: [resource('Card', ['my lib/util']), resource('my lib/util')],
      },
      modules: {
        Card: module({ '/resource/my lib/util': 'my lib/util' }),
        'my lib/util': module({}),
      },
      toUrl,
    })

    expect(await sourceOf(urls.get('Card'))).toContain(
      `import '${urls.get('my lib/util')}'`
    )
  })

  it('points an import at the address of a resource outside the bundle', async () => {
    const urls = moduleUrls({
      manifest: {
        hash: 'abc',
        resources: [resource('Card', ['styles']), resource('styles')],
      },
      modules: { Card: module({ '/resource/styles': 'styles' }) },
      toUrl,
    })

    expect(urls.has('styles')).toBe(false)
    expect(await sourceOf(urls.get('Card'))).toContain(
      `import '${origin}/resource/styles'`
    )
  })

  it('gives other imports the origin of the page', async () => {
    const urls = moduleUrls({
      manifest: { hash: 'abc', resources: [resource('Card')] },
      modules: {
        Card: module({
          '/system-module/periscope': undefined,
          'https://example.com/remote.js': undefined,
        }),
      },
      toUrl,
    })

    const source = await sourceOf(urls.get('Card'))

    expect(source).toContain(`import '${origin}/system-module/periscope'`)
    expect(source).toContain(`import 'https://example.com/remote.js'`)
  })

  it('loads by address everything a module loaded by address imports, so no resource loads twice', () => {
    const urls = moduleUrls({
      manifest: {
        hash: 'abc',
        resources: [
          resource('shared'),
          resource('missing', ['shared']),
          resource('bundled', ['shared']),
          resource('alone'),
        ],
      },
      modules: {
        shared: module({}),
        bundled: module({ '/resource/shared': 'shared' }),
        alone: module({}),
      },
      toUrl,
    })

    expect([...urls.keys()].sort()).toEqual(['alone', 'bundled'])
  })

  it('leaves modules that import each other out of the bundle', () => {
    const urls = moduleUrls({
      manifest: {
        hash: 'abc',
        resources: [
          resource('a', ['b']),
          resource('b', ['a']),
          resource('c', ['a']),
        ],
      },
      modules: {
        a: module({ '/resource/b': 'b' }),
        b: module({ '/resource/a': 'a' }),
        c: module({ '/resource/a': 'a' }),
      },
      toUrl,
    })

    expect([...urls.keys()]).toEqual(['c'])
  })
})
