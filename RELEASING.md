# Releasing

Releases are published by hand from a clean `main`.

1. Make sure CI on `main` is green.
2. Move the entries under `## [Unreleased]` in `CHANGELOG.md` to a new version
   section and update the links at the bottom.
3. Bump the version (this also creates the commit and the `vX.Y.Z` tag):

   ```sh
   npm version <patch|minor|major> -m "chore: release %s"
   ```

4. Check the package contents. `prepack` runs `bob build`:

   ```sh
   npm pack --dry-run
   ```

5. Publish and push:

   ```sh
   npm login            # once per machine
   npm publish          # publishConfig.access is "public"
   git push origin main --follow-tags
   gh release create vX.Y.Z --notes-from-tag   # or paste the CHANGELOG section
   ```

## After a Nitro upgrade

The code in `nitrogen/generated` must come from the same nitrogen version as the
`react-native-nitro-modules` the apps use. When it changes:

```sh
bun add -d nitrogen@<version> react-native-nitro-modules@<version>
bun run codegen
```

Rebuild the example on both platforms, then release a new minor version.
