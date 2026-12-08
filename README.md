# Train or Drive?

**Is it cheaper to take the train or drive to work?** A Java console app that looks up the real driving route between two postcodes, works out what the trip costs in fuel, compares it with the train, and tells you whether a railcard is worth buying for how often you actually go in.

```text
$ train-or-drive --from 'SW1A 1AA' --to 'SW1A 2AA' --fare 24.50 --every 2/month --fuel-price 139.9 --railcard 26-30

SW1A 1AA → SW1A 2AA
Route      0.7 miles there, 0.7 back (3 min there, 3 min back)
Commute    twice a month, so 24 trips a year

Per trip   Car £0.20       Train £24.50
Per year   Car £4.80       Train £588.00

Car is cheaper by £583.20 a year

With a 26-30 Railcard (£35.00 a year)
Fare       £16.33 instead of £24.50, saving £8.17 a trip
Pays back  after 5 trips (you make 24 a year)
Verdict    Worth it: saves £161.08 a year after paying for the card
```

Change `--every 2/month` to `--every 1/quarter` and the same railcard becomes **not worth it**: 4 trips a year saves £32.68, less than the £35 card.

## Features

- ⭐ **Train or car?** Real driving distance and time each way from two postcodes, fuel cost from your car's MPG, parking at both ends, and the cost per trip and per year side by side
- ⭐⭐ **Is a railcard worth it?** The discounted fare (including the £12 minimum fare before 10am), how many trips until the card pays for itself, and whether it saves or loses you money over a year
- **Flexible commuting:** `3/week`, `2/month`, `1/quarter` or `4/year`, because hybrid working doesn't fit "days a week"
- **Money is exact:** every amount is whole pence (`long`), never a floating-point number of pounds

## Requirements

- Java 21 or later
- Maven 3.9+
- A free [OpenRouteService](https://openrouteservice.org) API key (for driving routes)

Postcode lookups use [postcodes.io](https://postcodes.io), which needs no key.

## Setup

```bash
cp .env.example .env
```

Add your key to `.env`:

```env
ORS_API_KEY=your_openrouteservice_key_here
```

`.env` is git-ignored. Never commit it.

> **Note:** OpenRouteService moved from `api.openrouteservice.org` to `api.heigit.org` in 2026, and the old address now returns `410 Gone`. Existing keys work on the new address. This app already uses it, but older tutorials and code samples won't.

## Usage

```bash
mvn -q exec:java -Dexec.args="--from 'SW1A 1AA' --to 'SW1A 2AA' --fare 24.50 --every 3/week --fuel-price 139.9"
```

| Option | Required | Description |
|---|---|---|
| `--from` | ✓ | Home postcode |
| `--to` | ✓ | Work postcode |
| `--fare` | ✓ | Return train fare in pounds, e.g. `24.50` |
| `--fuel-price` | ✓ | Fuel price in pence per litre, e.g. `139.9` |
| `--every` | | How often you commute: `3/week`, `2/month`, `1/quarter`, `4/year` (default `1/week`) |
| `--mpg` | | Your car's fuel economy in UK miles per gallon (default `45`) |
| `--parking` | | Parking at work per day, in pounds |
| `--station-parking` | | Parking at the station per day, in pounds |
| `--railcard` | | Check a railcard: `16-17`, `16-25`, `26-30`, `senior`, `veterans` or `disabled` |
| `--before-10am` | | Your train leaves before 10am on a weekday (some railcards have a minimum fare then) |
| `--help`, `--version` | | |

Mistakes give a short message, not a stack trace: `Couldn't look up XX1 1XX: Invalid postcode`, `Unknown period "fortnight": use week, month, quarter or year`.

## How it works

1. **Postcodes → coordinates** with postcodes.io (`PostcodeClient`). Spacing and case don't matter, so `sw1a  1aa` works.
2. **Coordinates → driving route** with OpenRouteService (`RouteClient`), fetched **both ways**, because one-way streets and motorway junctions mean the return trip can be a different length. OpenRouteService wants `[longitude, latitude]`, the opposite way round to most other APIs.
3. **Costs** (`CostCalculator`):
   - car: miles ÷ MPG = gallons × 4.54609 (UK gallons) = litres × pence per litre, plus parking and tolls, rounded **up** to the penny
   - train: the return fare plus station parking
   - per year: cost per trip × trips a year
4. **Trips a year** (`Frequency`): a week counts as **46 working weeks** (52 less leave and bank holidays); a month is 12, a quarter 4, a year 1.
5. **Railcards** (`Railcard`): each card holds its own rules (price, discount, minimum fare), so adding one is a single line. The discounted fare is rounded to the nearest penny; before 10am it can't go below the card's minimum, and a fare already below the minimum isn't discounted at all. The payback is the card's price ÷ the saving per trip, rounded up.

### Railcards

| Card | Price | Discount | Before 10am (Mon–Fri) |
|---|---|---|---|
| 16-17 Saver | £35 | ½ | no minimum |
| 16-25 | £35 | ⅓ | £12 minimum fare |
| 26-30 | £35 | ⅓ | £12 minimum fare |
| Senior | £35 | ⅓ | no minimum outside London & the South East |
| Veterans | £35 | ⅓ | £12 minimum fare |
| Disabled Persons | £20 | ⅓ | no restrictions |

Prices and rules from [railcard.co.uk](https://www.railcard.co.uk), checked December 2026. Two Together, Family & Friends, Network and HM Forces railcards are left out: they need someone else with you, only cover London and the South East, or are a separate scheme.

### What it doesn't count

- **The car's fixed costs:** insurance, tax, servicing and wear. The comparison is the cost of *the trip*, which is the right question if you own a car anyway.
- **The 16-25 and Veterans summer exception:** their minimum fare is lifted in July and August, which isn't modelled yet.
- **Season tickets, Advance fares and split tickets.**
- **Live fuel prices:** you enter the price. Using the GOV.UK Fuel Finder API is a planned improvement.

## Project structure

```text
src/main/java/com/jackljones/trainordrive/
├── App.java                     # picocli options, .env, and the report
├── calculator/
│   └── CostCalculator.java      # car, train, yearly and railcard maths
├── cost/
│   ├── CarCommute.java          # record: miles each way, MPG, fuel price, parking, tolls
│   ├── TrainCommute.java        # record: return fare, station parking
│   ├── Frequency.java           # "2/month" → 24 trips a year
│   ├── Period.java              # week, month, quarter, year
│   └── Railcard.java            # each card's price and rules
└── geo/
    ├── PostcodeClient.java      # postcodes.io
    ├── RouteClient.java         # OpenRouteService
    ├── Coordinates.java
    └── Route.java
```

## Running the tests

```bash
mvn test
```

The tests never touch the network. The API clients are tested against saved real responses in `src/test/resources/` and a fake HTTP server (the JDK's built-in `com.sun.net.httpserver`), which checks what the client actually sends: the cleaned-up postcode in the URL, longitude first in the route request, and the API key in the header.

## Built with

- Java 21, Maven
- [picocli](https://picocli.info) for the command line
- [Jackson](https://github.com/FasterXML/jackson) for JSON
- [dotenv-java](https://github.com/cdimascio/dotenv-java) for `.env`
- [JUnit 5](https://junit.org/junit5/) with parameterised tests
- [postcodes.io](https://postcodes.io) and [OpenRouteService](https://openrouteservice.org)

## Licence

MIT. See [LICENSE](LICENSE).
