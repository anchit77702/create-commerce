## 0.2.1-alpha
- Added a Customer Collection Point block with recipe, item/block model, texture and loot table.
- A shop owner can place one point inside the shop's configured operating boundary.
- Customers retrieve only their own Shop Block collection by right-clicking the point within 8 blocks.
- New checkouts require a registered Customer Collection Point; old v0.2.0 collections remain accessible with `/commerce collect`.
- Registered the point as shop infrastructure so it prevents land normalisation until removed.

# Changelog

## 0.2.0-alpha
- Added a Shop Block block entity with a 27-slot Commerce Coin-only payment output.
- Added filtered item-handler capability for the payment output so Create automation cannot insert non-currency items through that capability.
- Added separate persistent customer collection inventories keyed by customer UUID.
- Added `/commerce checkout` with full validation of shop/session, display identity, linked stock, cumulative stock use, physical coin payment, payment output capacity and customer collection capacity.
- Added synchronous all-or-nothing commit with snapshots and rollback on runtime commit errors.
- Added `/commerce collect` to retrieve a customer's goods from the Shop Block without exposing another customer's collection.
- Added `/commerce payments` (owner only) and `/commerce sales` (owner only).
- Added persistent sales ledger, retaining the latest 2,000 successful sales.
- Preserved the existing member-based world coin cap and independent regional Exchange ATMs.
- Multiplayer checkout concurrency and hard crash fault-injection tests remain postponed/unverified.

## 0.1.9-alpha
- Removed the per-shop Currency Exchange Display requirement; shops can be browsed without any exchange equipment.
- Converted the Currency Exchange Display into an independent, ATM-like world exchange station that can be placed outside shops.
- Enforced one registered Exchange ATM per dimension-local 1,000 × 1,000 coordinate region, including correct negative-coordinate region handling.
- Added legacy migration for v0.1.8 shop-bound exchange displays; the first existing display per region is retained and old duplicates are deactivated.
- Added a persistent known-member registry that scans UUID-named playerdata files, so offline existing players count toward the supply cap; new joining players are added permanently.
- Added world-wide cumulative coin issuance cap: default 10,000 Coins per known member, operator configurable.
- Added `/commerce cap`, `/commerce admin members`, `/commerce admin coins-per-member` and `/commerce admin minted set`.
- Exchange preview and confirmation now refuse a full Alloy conversion when the global issuance cap lacks sufficient remaining capacity; no partial minting occurs.
- Made Exchange ATMs independent of shop fixture tracking and removed them as a Land Normaliser blocker.


## v0.2.1-alpha — Customer Collection Point
- Added a physical Customer Collection Point block for retrieving completed purchases.
- Limited each configured shop to one registered collection point.
- Customers retrieve their own UUID-keyed Shop Block collection by right-clicking the point within 8 blocks.
- New checkouts require a registered collection point; previously stored v0.2.0 collections remain retrievable through the legacy `/commerce collect` command.
- Collection point is tracked as shop infrastructure and prevents land normalisation until removed.
