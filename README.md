# Create: Commerce

[Tagged release: v0.2.1-alpha](https://github.com/anchit77702/create-commerce/releases/tag/v0.2.1-alpha) — Download the original compiled mod JAR or tagged source archive. The JAR is an alpha build.

A survival-first commerce expansion for Create, bringing player-operated shops, physical land claims, stock management, and a currency economy into Minecraft.

**Version:** 0.2.1-alpha | **Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Create:** 6.0.10 | **Java:** 21

> Alpha software. The previous v0.2.0 baseline was player-tested. The v0.2.1 compiled JAR exists and passed archive integrity checks; its latest in-world playtest and multiplayer checkout certification remain pending.

## Core features

- Civium mining and alloys, land registration and shop operating boundaries.
- Product Display Tables with prices and stock linked to Civium Chests.
- Shopping Clipboards, exact stock and physical coin validation, and all-or-nothing checkout.
- Regional Exchange ATMs and a world-wide member-based currency issuance ceiling.
- Shop-owner payment collection and a persistent sales ledger.
- New in v0.2.1: Customer Collection Point block. Each owner places one inside the registered shop, allowing buyers to collect only their own purchases.

## Installation

Use the matching Minecraft/NeoForge/Create profile. Put the **Create: Commerce** v0.2.1-alpha mod JAR in the profile's mods folder; remove older versions first. Back up an existing world and verify the alpha in a disposable copy. The Create mod itself is a separate dependency and is not bundled.

## Build from source

Install JDK 21 and allow Gradle dependency resolution. On Windows run build.bat; on Linux/macOS run ./build.sh. The expected artifact is release/create_commerce-0.2.1-alpha.jar. The repository includes a GitHub Actions build workflow.

See [build and install instructions](BUILD_AND_INSTALL.txt), [implementation status](IMPLEMENTATION_STATUS.md), [changelog](CHANGELOG.md), and [area conventions](AREA_UNITS.md).

## License

Mod metadata declares All Rights Reserved. Source visibility does not grant additional redistribution rights.

---

<details>
<summary>Original development documentation</summary>
\n# Create: Commerce — developer alpha v0.2.1

Minecraft 1.21.1 + NeoForge 21.1.265 + Create 6.0.10. Source project, not a precompiled JAR.

## v0.2.0: First single-player retail checkout

This release introduces actual purchases using physical Commerce Coins and linked Civium Chest stock.

### Checkout flow
1. Enter a registered shop and create a Shopping Clipboard.
2. Add products from configured Display Tables. Each line retains its locked unit price.
3. Make sure the cart has sufficient stock and carry enough authentic Commerce Coins.
4. Return to within 8 blocks of the Shop Block and run `/commerce checkout`.
5. The server validates every listing, exact product components, stock, full payment, Shop Block payment-output capacity and customer collection capacity before changing any inventory.
6. If validation fails, nothing is removed or paid.
7. If validation succeeds, the requested stock is removed, coins are moved to the Shop Block's payment output, and goods are stored in the customer's private Shop Block collection.
8. Right-click the shop's Customer Collection Point to move the complete collection into the player's inventory.

### Atomicity and constraints
- Checkout is synchronous and server-authoritative. The method stages all validation and snapshots mutable inventories so unexpected in-process failures restore the original player, stock, payment and collection inventories.
- Multiple cart lines that draw from the same chest are accounted cumulatively, preventing the same stock from satisfying two separate lines.
- Product identity includes item components; an enchanted item does not match its unenchanted counterpart.
- The customer collection is private per UUID and stored in the Shop Block block entity. A customer cannot collect another customer's goods. A Customer Collection Point provides the physical pickup interaction.
- The Shop Block has a 27-slot payment output. It accepts only authentic Commerce Coins and exposes a filtered item-handler capability for Create automation.
- The shop owner can open the payment output by sneaking and right-clicking the Shop Block while empty-handed (provided the management tool has already been issued), or with `/commerce payments` while looking at their Shop Block.
- `/commerce sales` while looking at an owned Shop Block shows the latest ten completed transactions for that shop.
- Breaking the Shop Block drops the payment inventory and any uncollected customer goods rather than silently deleting them.

### Commands
- `/commerce checkout` — validate and complete the active clipboard purchase.
- `/commerce collect` — collect your goods from the Shop Block you are looking at, within 8 blocks.
- `/commerce payments` — open the payment output of the Shop Block you are looking at (owner only).
- `/commerce sales` — show the latest ten sales for the Shop Block you are looking at (owner only).
- Existing commands remain: `/commerce cart`, `/commerce cart quantity`, `/commerce cart remove`, `/commerce cart refresh`, `/commerce cart clear`, `/commerce price`, `/commerce rate`, `/commerce balance`, `/commerce cap`, and operator economy commands.

### Payment rules
- Display Table prices are Commerce Coins per unit.
- Coins are physical items. The checkout requires authentic Commerce Coin stacks in the customer's main inventory or offhand.
- The complete order total must fit in the Shop Block's payment output before checkout begins.
- Coin issuance remains governed by the world-wide cumulative issuance cap from v0.1.9. Spending coins does not re-open minting capacity; the cap is a cumulative issuance ceiling.
- No tax, passive income, automatic demand, or simulated customers are added.

## Known limitations in this alpha
- Multiplayer transaction concurrency and permission tests are postponed. Checkout was designed to execute synchronously on the logical server thread, but it has not been validated under simultaneous multiplayer customers.
- There is no timed stock reservation system yet. In this release, the server validates and commits one checkout synchronously.
- Player goods are held in a UUID-specific collection inside the Shop Block. Customers retrieve them by right-clicking the shop's Customer Collection Point. The legacy `/commerce collect` command remains available for older v0.2.0 collections.
- Payment output is a 27-slot inventory. Owners can retrieve coins through its GUI; automation can extract only authentic Commerce Coins.
- The command-based checkout is an alpha interaction. A dedicated confirmation GUI will be considered after transaction behaviour is validated.
- A hard process/power failure during world save has not been fault-injection tested. The code performs a single synchronous validation/commit and rolls back runtime exceptions, but do not treat this alpha as crash-recovery-certified.
- Service shops, rail tickets, Create transport integration, supply contracts, teams, districts and public land remain future work.

## Compatibility
- Existing land claims, shop records, Display Table products/prices/stock links, Civium Chest contents, Shopping Clipboard sessions, Currency Exchange ATMs, economy data and coin supply counters retain their previous saved formats.
- The Shop Block now has a block entity with a dedicated payment inventory and per-customer collection storage. Existing Shop Blocks acquire the new empty block entity when their chunks load; the existing ShopRecord remains unchanged.
- Existing numeric prices remain Commerce Coin prices.

## Target versions and build
- Minecraft 1.21.1
- NeoForge 21.1.265
- Create 6.0.10 (development artifact 6.0.10-280)
- Java 21
- Gradle 9.2.1 bootstrapped by `build.bat`

Run `build.bat`. On success, the JAR is `release/create_commerce-0.2.1-alpha.jar`. Remove older Create: Commerce JARs before installing. Test in a copy of your world.


## Customer Collection Point (v0.2.1-alpha)
Shop owners craft and place one Customer Collection Point inside the configured shop boundary. New purchases are collected by right-clicking this block within 8 blocks. Collections remain private to the customer's UUID. The previous `/commerce collect` command remains available for older v0.2.0 collections stored at the Shop Block.


## v0.2.1: Customer Collection Point
- Shop owner crafts and places one Customer Collection Point inside the configured operating boundary.
- Each shop may have one registered point. It is tracked as shop infrastructure and blocks land normalisation until removed.
- Any customer can right-click the point within 8 blocks to collect only their own UUID-keyed collection from that shop.
- New checkouts require the shop to have a registered Customer Collection Point, preventing orders from being paid for without a defined pickup location.
- Existing v0.2.0 collections remain accessible through `/commerce collect` at the Shop Block.
- Multiplayer access control and concurrent checkout testing remain postponed.

</details>

