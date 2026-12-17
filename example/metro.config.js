// Resolves the library from ../src so edits show up without a rebuild.
const path = require('path')
const { getDefaultConfig } = require('expo/metro-config')

const root = path.resolve(__dirname, '..')
const pkg = require('../package.json')

const config = getDefaultConfig(__dirname)

// Private cache: the default one in $TMPDIR is shared with other projects
// on the machine, and a parallel reset there breaks this build.
const { FileStore } = require('metro-cache')
config.cacheStores = [
  new FileStore({ root: path.join(__dirname, '.metro-cache') }),
]

config.watchFolders = [root]
config.resolver.nodeModulesPaths = [
  path.resolve(__dirname, 'node_modules'),
  path.resolve(root, 'node_modules'),
]
config.resolver.extraNodeModules = {
  [pkg.name]: root,
}
const upstream = config.resolver.resolveRequest
config.resolver.resolveRequest = (context, moduleName, platform) => {
  if (moduleName === pkg.name) {
    return { type: 'sourceFile', filePath: path.join(root, 'src/index.ts') }
  }
  return (upstream ?? context.resolveRequest)(context, moduleName, platform)
}

module.exports = config
