# Player storefront: natural survival client soak

- Date: 2026-12-17.
- Build: NeoForge 1.21.1; production checkout interaction introduced by `8076b05`.
- World: Godone-Natural-Survival, existing indoor corridor. One actual integrated client/server instance. No Creative gameplay; input injected through the client for reproducible walking, item selection and use interactions. Temporary fixture and funds are QA-only.
- Duration: 1811.8125 wall-clock seconds continuously in the interaction loop.
- Completed: 147 transactions at 3 angel coins each. 441 coins in the real till, 147 purchased units; stock and acquired goods verified per completed cycle.
- Fixture cleared and player inventory and position returned; world saved after restoration.
- Not a multiplayer load, economy-balancing or mod-matrix certification. Earlier runs that stopped before 1800 seconds do not count.

```
GODONE_SHOP_LONG_START natural_survival client_packets=true
GODONE_SHOP_LONG_CHECK elapsed=1725.345084395 cycles=140 paid_coins=420 stock_and_goods_verified=true
GODONE_SHOP_LONG_PASS elapsed=1811.812533487 cycles=147 paid_coins=441
GODONE_SHOP_LONG_FIXTURE_RESTORED success=true
```
