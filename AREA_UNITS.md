# Create: Commerce — revised square-footprint area convention (v0.1.8-alpha)

Starting with v0.1.6, every shorthand value expressed as “N square blocks” or “N sq blocks” means an **N × N block footprint**, not N individual block positions.

| Shorthand | Footprint dimensions | Actual area |
|---|---:|---:|
| 8 square blocks | 8 × 8 | 64 block positions |
| 100 square blocks | 100 × 100 | 10,000 block positions |
| 150 square blocks | 150 × 150 | 22,500 block positions |
| 300 square blocks | 300 × 300 | 90,000 block positions |
| 10,000 square blocks | 10,000 × 10,000 | 100,000,000 block positions |

## Rules that do not change

- Plot corner coordinates remain inclusive.
- Plot dimensions are still measured as width × depth in blocks.
- Current private plot geometry remains 8 × 8 minimum and 128 × 128 maximum per side.
- Every actual block position converted from Living Land to private Shop Land costs one Civium Nugget-equivalent unit. Payment accepts 1 Nugget = 1 unit or 1 Civium Alloy = 9 units, matching the existing alloy-to-nugget recipe. If an extra Alloy is needed, exact change is returned as Nuggets.
- Quotas add real area (`width × depth`) across all plots in a region. The shorthand side-length numbers are not added together. The same one-unit-per-position value is used for initial land registration and Land Normaliser reclamation.
- The private region remains 1,000 × 1,000 blocks. This was already defined by two side lengths and is not reinterpreted.
- Existing saved plot area and original Civium cost fields already contain actual block counts. Existing v0.1.4 saves need no data migration.

## Updated quotas

- Private land: 3 plots maximum and a combined area ceiling of 300 × 300 = 90,000 actual block positions per player per 1,000 × 1,000 region.
- Public land (future; not implemented in v0.1.6): 150 × 150 = 22,500 actual public-land block positions per 10,000 × 10,000 allocation region. The one-third per-player occupancy ceiling is 7,500 actual positions in that allocation region.

## Practical consequence in v0.1.6

With the current maximum plot side of 128 and maximum of 3 plots, the largest possible combined private area for one player in one region is 3 × 128 × 128 = 49,152 block positions. Therefore the 90,000-position area quota is not currently the limiting rule; the three-plot cap and per-plot dimension cap bind first. This is documented rather than silently changing the separate geometry rules.
