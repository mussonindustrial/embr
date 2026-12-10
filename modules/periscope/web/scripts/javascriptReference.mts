import { Application, ReflectionKind } from 'typedoc'

const modules: Record<string, string> = {
  'src/scripting/scriptGlobals.ts': 'globals',
  'src/api/periscopeApi.ts': 'system:periscope',
  '../../../libraries/javascript/perspective-client/src/scripting/perspectiveApi.ts':
    'system:perspective',
}

const outputFile = process.argv[2]
if (!outputFile) throw new Error('Usage: javascriptReference.mts <output file>')

const entryStem = (path: string) =>
  path.replace(/^(\.\.\/)+/, '').replace(/\.ts$/, '')

const documentedName = (reflectionName: string) => {
  const entry = Object.entries(modules).find(([path]) =>
    reflectionName.endsWith(entryStem(path))
  )
  if (!entry) throw new Error(`No documented name for module ${reflectionName}`)
  return entry[1]
}

const app = await Application.bootstrap({
  entryPoints: Object.keys(modules),
  tsconfig: 'tsconfig.json',
  excludeExternals: true,
  excludePrivate: true,
  excludeInternal: true,
  skipErrorChecking: true,
  readme: 'none',
  disableSources: true,
})

const project = await app.convert()
if (!project)
  throw new Error('TypeDoc could not convert the Periscope JavaScript API')

for (const module of project.getReflectionsByKind(ReflectionKind.Module)) {
  module.name = documentedName(module.name)
}
await app.generateJson(project, outputFile)
