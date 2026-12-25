# MatchBook working rules

The full requirements are in `SNIST Y24 Phase 2 Project - Group-2.pdf`.

- Java is the primary language (JDK 17, Maven layout).
- The team must understand the logic before accepting generated code: explain the
  approach first, and work in small steps that can be reviewed.
- Do not blindly copy implementations.
- Test every important algorithm.
- Correctness comes before optimization: the naive engine comes first, as the reference.
- Keep Git commits clean: one logical change each, with a clear message.
- Comment generously for a learner: explain why a step is done and why it is done that way.

## Design rules

- Both engines implement the same contract (one shared interface in `engine`).
- Prices are `int` ticks. Never use floating point for prices.
- The two engines are independent: neither may use the other's code, and they must not
  share matching helpers. Otherwise one bug could affect both and the comparison would miss it.
  They share only the `model` types and the contract.
- `Order` is mutable, so each engine must receive its own `Order` objects.
