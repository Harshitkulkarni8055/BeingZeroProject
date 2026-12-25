# MatchBook

A simplified, educational limit order matching engine in Java, using price-time priority.
It compares a naive list-scan engine with an optimized one (ordered tree + FIFO queues + hash map).

**Status:** naive engine done and tested. The optimized engine and benchmark are not started.

## Structure

| Path | Purpose |
|---|---|
| `src/main/java/com/matchbook/model` | Shared data types: orders, sides, trades |
| `src/main/java/com/matchbook/engine` | The contract both engines follow |
| `src/main/java/com/matchbook/engine/naive` | Simple list-scan engine, our correctness reference |
| `src/main/java/com/matchbook/engine/optimized` | Tree + FIFO + hash map engine |
| `src/main/java/com/matchbook/benchmark` | Event stream generator and measurements |
| `src/test/java/com/matchbook` | Tests, mirroring the main packages |

## Requirements

- JDK 17
- Maven (then run `mvn test`), or an IDE with Maven support
