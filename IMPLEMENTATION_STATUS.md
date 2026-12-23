# Implementation status — v0.2.1-alpha

| System | Status | Notes |
|---|---|---|
| Civium materials / ore generation | Retained | Existing survival progression |
| Private land registration / quotas | Retained | Existing saved claims and revised area convention |
| Land Normaliser | Retained | Exact original-cost consumption and quota release |
| Shop registration / boundaries | Retained | Shop ownership and configured area preserved |
| Display Table / Civium Chest | Retained | Product samples, locked prices, exact component matching, stock links |
| Shopping Clipboard / cart | Retained | Sessions, shift-stack, line mutation and persistence |
| Commerce Coin / Exchange ATM | Retained | Global exchange, member-based cumulative issuance ceiling, regional ATM registry |
| Shop Block payment output | Implemented in source | 27 slots; only authentic Commerce Coins accepted; filtered item handler |
| Customer collection | Implemented in source | Separate 27-slot collection per customer UUID, persistent in Shop Block block entity |
| Checkout validation | Implemented in source | Listing, product identity, linked stock, payment, payment-output capacity and collection capacity checked before mutation |
| Checkout commit / rollback | Implemented in source | Synchronous server-thread transaction with snapshots and runtime rollback |
| Purchase ledger | Implemented in source | World-persistent last 2,000 successful sales |
| Collect purchased goods | Implemented in source | Physical Customer Collection Point; per-customer UUID collection and all-or-nothing player inventory transfer. Legacy `/commerce collect` remains for existing collections |
| Shop payment access | Implemented in source | Owner-only GUI and filtered item-handler capability |
| Multiplayer checkout concurrency | Postponed | Must be tested later; no claim of multiplayer certification |
| Crash fault-injection recovery | Not verified | Synchronous commit and runtime rollback are present; abrupt crash recovery not certified |
| Dedicated checkout / collection GUI | Future work | Current checkout and collect entry points use commands |
| Timed stock reservations | Future work | No long-lived reservation state in this release |
| Create logistics automation | Initial capability only | Shop payment output exposes filtered Commerce Coin item handler; full funnels/arms regression still needed |

## Checkout invariants
- One checkout either completes entirely or returns without changing stock, payment or collection.
- Multiple lines drawing from the same Civium Chest use cumulative stock accounting.
- Payment is withdrawn only from authentic physical Commerce Coin stacks in the buyer's main inventory/offhand.
- The total must fit in the Shop Block payment output before checkout is committed.
- Goods are stored in a per-customer collection; they are not exposed through the stock or payment inventory.
- The cart lines are cleared only after a successful sale; the shopping session remains available for further purchases. Checkout must be initiated within 8 blocks of the Shop Block.
- The last 2,000 completed sales are stored in world data.

## Multiplayer status
The member registry and coin cap remain from v0.1.9. Member-count and exchange-cap multiplayer scenarios remain unverified because multiplayer testing is currently postponed. Checkout concurrency is also unverified and is not advertised as multiplayer-ready.





## v0.2.1-alpha — Customer Collection Point
- Added a physical, customer-facing pickup block inside each configured shop.
- One point is permitted per shop; the owning shop owner must place it inside the shop boundary.
- Right-clicking it retrieves only the interacting customer's UUID-keyed purchases, within 8 blocks of the point.
- New checkout requires a registered Customer Collection Point.
- Existing v0.2.0 collections remain retrievable through the legacy `/commerce collect` command at the Shop Block.
- The point is registered shop infrastructure and prevents land normalisation until removed.
- Multiplayer access control and crash-recovery testing remain deferred.
