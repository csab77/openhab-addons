# ZZ Split Demo Binding

**Demo only, not meant to be merged.** This bundle shows how a Modbus extension can move to its own binding ID
without breaking existing `.things` files and item links.
Background: [openhab-core#4878](https://github.com/openhab/openhab-core/issues/4878),
[openhab-addons#22015](https://github.com/openhab/openhab-addons/issues/22015).

It simulates an extension like E3DC: a device bridge below `modbus:tcp` with a child thing.
Before the split the types were `modbus:zzdevice` and `modbus:zzwallbox`, after the split they are
`zzsplit:device` and `zzsplit:wallbox`.

## What it takes

1. **New types with their own binding ID** (`zzsplit.xml`).
   The device bridge uses the bridge of the Modbus binding: `<bridge-type-ref id="tcp" bindingId="modbus"/>`.
1. **Dependency on the Modbus binding** in `feature.xml`: `<feature>openhab-binding-modbus</feature>`.
   The demo needs no Java API of the Modbus binding; a real extension would add it as a `provided` dependency in
   the `pom.xml`.
1. **Old types as hidden legacy types** (`legacy.xml`, `bindingId="modbus"`, `listed="false"`).
   Without them a thing with the old type stays UNINITIALIZED for 120 s on every start, see
   [openhab-addons#22809](https://github.com/openhab/openhab-addons/issues/22809) for the same effect with Homie.
1. **Factory and handlers accept the old types** and call `changeThingType` to the new type in `initialize()`.

No change to openHAB core and no change to the Modbus binding is needed.

## Try it

Build with `mvn clean install -pl :org.openhab.binding.zzsplit`, copy the JAR to `addons/`, then copy
[`demo/zzsplit.things`](demo/zzsplit.things) and [`demo/zzsplit.items`](demo/zzsplit.items) to `conf/`.
No Modbus device is needed: the demo handlers don't read anything, they go ONLINE and set the value 41 or 42.

The `.things` file uses the short syntax with the old type IDs, as in the Modbus READMEs.
Thing UIDs stay `modbus:zzdevice:zztcp:dev` and `modbus:zzwallbox:zztcp:dev:wb`; only the thing type changes.
So the items linked to the old channel UIDs keep working.

## Tested

Tested on openHAB 5.3.0.M6 with the same thing types and handler logic, built without Maven:

| Check | Result |
|---|---|
| Status after 6 s | all ONLINE, bridge hierarchy kept (`wb` → `dev` → `modbus:tcp:zztcp`) |
| Thing type after migration | `modbus:zzdevice` → `zzsplit:device`, `modbus:zzwallbox` → `zzsplit:wallbox` |
| Items on the old channel UIDs | 41 / 42 |
| Reloading the `.things` file | ONLINE and migrated again right away, no WARN or ERROR |

The migration only happens in memory for things from files, so it runs again on every start. That is cheap and
needs no change by the user.

Side note: a bridge with another binding ID can't be nested with the `Bridge … (parentBridge) { … }` syntax
inside another bridge block; it needs the full UID as in the example. This only matters for users who switch to
the new UIDs, not for the legacy case.
