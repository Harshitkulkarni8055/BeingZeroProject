# MatchBook

## 1. Project overview

MatchBook is a simplified electronic exchange, written in Java. It keeps a book of buy and sell
orders and trades them automatically using **price-time priority**: the best price goes first, and at
the same price the oldest order goes first.

It has two engines that give identical results:

- **Naive engine:** plain lists that are searched from start to end. It is easy to check by hand, so it is our reference.
- **Optimized engine:** a sorted tree of prices, a queue at each price, and a hash map for order IDs.

This is an educational simulator. It handles limit orders for one instrument, one event at a time, and
does not copy any real exchange's full rulebook.

**Status:** both engines, the benchmark module, the Spring Boot REST API, and the React dashboard are implemented and tested. The benchmark CSV currently contains one measured size (10,000 events).

## 2. Architecture

```
          event stream (same for both)
             |                 |
             v                 v
   NaiveMatchingEngine   OptimizedMatchingEngine      both implement MatchingEngine
             |                 |
             +--> compared <---+                      trades, event results, final book
```

| Package (`com.matchbook...`) | Purpose |
|---|---|
| `model` | Shared data: `Order`, `OrderSide`, `OrderStatus`, `Trade`, `RestingOrder`, `OrderBookSnapshot` |
| `engine` | `MatchingEngine`, the interface that both engines implement |
| `engine.naive` | `NaiveMatchingEngine` |
| `engine.optimized` | `OptimizedMatchingEngine` |
| `benchmark` | Event stream generator, measurements and reports |
| `api` | Spring Boot REST controllers, DTOs, and services |

Design rules:

- The engines share only the interface and the data types. With no shared matching code, one bug cannot hide in both.
- Prices are whole `int` ticks, because decimal types such as `double` are not exact.
- An `Order` changes as it fills, so each engine must be given its own `Order` objects.
- Snapshots and trade lists are read-only copies, so callers cannot change an engine's book through them.

## 3. Data structures used

| Engine | Structure | Used for |
|---|---|---|
| Naive | `ArrayList<Order>` for each side | Resting orders, in arrival order |
| Optimized | `TreeMap` for each side | Price levels, best price first |
| Optimized | `LinkedHashMap<Long, Order>` for each level | FIFO queue |
| Optimized | `HashMap<Long, Order>` | Finding an order to cancel |
| Both | `HashSet<Long>` | Rejecting an ID that was already used |

**Why `LinkedHashMap` and not `ArrayDeque`?** Cancelling an order in the middle of an `ArrayDeque` means
searching it. A `LinkedHashMap` keeps arrival order and also removes any order by its ID in O(1).

## 4. Matching algorithm

When an order arrives:

1. **Check it.** A reused ID, a timestamp that is not later than the last one, or an order that is not new is rejected, and nothing changes.
2. **Find the best opposite price:** the lowest sell for a buy, or the highest buy for a sell.
3. **Compare prices.** They are compatible when the buy price is at least the sell price. If not, stop.
4. **Trade with the oldest order at that price.** The quantity is the smaller of the two remaining quantities, and the price is the resting order's price.
5. **Remove the resting order if it is filled.** If it is only partly filled, it keeps its place in the queue.
6. **Repeat** from step 2 until the incoming order is filled or no compatible order is left.
7. **Rest what is left.** Any remaining quantity joins the back of the queue at the order's own price.

Example: sells of 5 and then 4 units rest at price 100. A buy of 7 units at 101 trades 5 units with the
first and 2 with the second, both at 100. The second sell keeps 2 units.

Cancelling removes the order's remaining quantity. Trades already made still stand. Cancelling an order
that is unknown, filled or already cancelled returns `false`.

## 5. How to run the project

You need JDK 17 and Maven, or an IDE with Maven support such as IntelliJ IDEA.

```
mvn compile
```

The engines are a library, so there is no trading screen to start. The runnable program is the benchmark
(section 7). To use an engine directly in Java:

```java
MatchingEngine engine = new OptimizedMatchingEngine(); // or new NaiveMatchingEngine()

// ID, side, price in ticks, quantity, timestamp (must increase)
engine.submit(new Order(1, OrderSide.SELL, 100, 5, 1));
engine.submit(new Order(2, OrderSide.SELL, 100, 4, 2));
List<Trade> trades = engine.submit(new Order(3, OrderSide.BUY, 101, 7, 3));

System.out.println(trades);           // two trades, both at price 100
System.out.println(engine.bestAsk()); // OptionalInt[100]
System.out.println(engine.cancel(2)); // true
System.out.println(engine.bestAsk()); // OptionalInt.empty
```

### 5.1. How to run the REST API

From the repository root:

```powershell
mvn spring-boot:run
```

The API starts at `http://localhost:8080`. Use `-Dmatchbook.engine=naive` to start with the naive engine instead of the default optimized engine:

```powershell
mvn spring-boot:run -Dmatchbook.engine=naive
```

Verify it with:

```powershell
Invoke-RestMethod http://localhost:8080/api/health
```

### 5.2. How to run the React dashboard

From `MatchBook-Frontend/`:

```powershell
npm install
npm run dev -- --host 0.0.0.0
```

Open `http://localhost:5173/`. The dashboard connects to `http://localhost:8080` by default; override it with `VITE_API_BASE_URL` in a frontend `.env` file.

### 5.3. Run a full local session

Use two terminals:

```text
Terminal 1: mvn spring-boot:run
Terminal 2: cd MatchBook-Frontend && npm run dev
```

## 6. How to run tests

```
mvn test
```

| Test class | What it checks |
|---|---|
| `MatchingEngineContractTest` | The matching rules. Both `NaiveMatchingEngineTest` and `OptimizedMatchingEngineTest` inherit it |
| `EnginesAgreeTest` | Both engines match on edge cases, every sequence of 5 events from a small set, and random streams |
| `BookIntegrityTest` | No stale IDs or empty price levels inside the optimized engine |
| `EventStreamGeneratorTest` | The benchmark stream has the required mix and book size |
| `BenchmarkTest` | Counting, reproducibility, and that wrong results are rejected |
| `OrderTest`, `TradeTest`, `OrderBookSnapshotTest` | The data types |

## 7. How to run benchmarks

Plug the laptop in and close other programs first. A busy or power-saving computer gives unreliable times.

```
mvn compile
java -Xms2g -Xmx2g -cp target/classes com.matchbook.benchmark.BenchmarkMain
```

This prints a report and replaces `benchmark-results/benchmark.csv`. All five sizes with five runs each may
take an hour or more, because the naive engine is very slow at 500,000 and 1,000,000 events.

| Option | Meaning |
|---|---|
| `--events=10000,50000` | Run only these sizes |
| `--runs=3` | Measured runs per engine and size (default 5) |
| `--out=FILE` | Write the CSV somewhere else |

How to read the results:

- **Same work:** both engines replay the same stream. If any trade, event result or final book differs, the benchmark stops and reports nothing for that size.
- **Insertion** covers orders that rest without trading. It includes checking whether they can trade, so the naive engine searches the other side here too.
- **Matching** covers marketable orders, and **cancellation** covers cancellations.
- **Peak memory** reports the retained heap delta after garbage collection at the end of the stream; it is not a continuous peak heap measurement. The benchmark excludes temporary garbage and the `Order` objects, which are created before timing starts.
- **Partial fills** are trades that leave the resting order with quantity still to trade.
- **Clock cost:** each event includes one clock reading, which adds a small, similar cost to both engines.
- **Reproducible:** the stream uses a fixed seed, so trades, partial fills, cancellations and book size are the same on every run. Times and memory vary.

### Results currently recorded

`benchmark-results/benchmark.csv` currently contains 10,000-event measurements with 2 runs for both engines:

| Engine | Average total | Min–max | Average latency | Throughput | Peak retained memory |
|---|---:|---:|---:|---:|---:|
| Naive | 18.682 ms | 17.981–19.383 ms | 1,868.2 ns/event | 535,279 events/sec | 0.27 MB |
| Optimized | 5.388 ms | 4.061–6.715 ms | 538.8 ns/event | 1,855,856 events/sec | 0.41 MB |

In this small sample, the optimized engine averaged about **3.47× faster** overall. These results are not a claim about 50,000, 100,000, 500,000, or 1,000,000 events because they have not been recorded in the current CSV.

## 9. REST API and dashboard

The Spring Boot API exposes health, order submission, cancellation, order book, trade history, and best-price endpoints. CORS allows the Vite server at `http://localhost:5173`.

The React dashboard provides:

- Live trading with BUY/SELL order entry
- Order cancellation by order ID
- Live best bid, best ask, spread, active orders, and trade history
- Separate bid/ask order-book views
- Benchmark charts loaded from `benchmark-results/benchmark.csv`
- Loading, empty, disconnected, stale, and error states

See `MatchBook-Frontend/README.md` for frontend architecture and feature details.

## 10. Time complexity comparison

These describe how the work grows in theory. They are not measurements.

N = resting orders, P = price levels, F = resting orders filled by the incoming order, L = price levels emptied by it.

| Operation | Naive | Optimized |
|---|---|---|
| Add an order to the book | O(1) | O(log P) |
| Find the best opposite price | O(N) | O(log P) |
| Match one incoming order | O(N) for each fill, so O(N x F) | O(F + (L + 1) log P) |
| Cancel by ID | O(N) | O(1) to find it, then O(log P) to reach its level |
| Best bid or ask | O(N) | O(log P) |
| Memory for the book | O(N) | O(N + P) |

- Hash map and list-append costs are averages.
- "Add" is only the step of storing the order. Every submitted order is first checked for a match, so a full submission costs the naive engine O(N) even when nothing trades.
- Both engines also keep every trade and every used ID, so their total memory grows with the number of events.
