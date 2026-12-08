## 0.1.0-beta: first release

- Mined chunks grow ~1% of their original ore back every midnight, never above the original amount.
- Ore that is gone from a chunk and its neighbours returns on every full moon.
- New ore only appears fully enclosed in natural rock (anti-farm).
- Works with every ore in the `c:ores` tag (vanilla and modded) in all dimensions; learns host rock and heights from world generation.
- Unloaded chunks catch up on missed nights when they load.
- Operator commands `/orerecovery` (`/ore`) for info and testing; config in `config/ore_recovery.json`.
- Server-side only: vanilla clients can join.
