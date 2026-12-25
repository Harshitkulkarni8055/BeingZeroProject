/**
 * The plain data of the exchange: orders, sides (BUY or SELL) and trades.
 *
 * <p>Why separate: both engines must use the same data types, or we could not
 * fairly compare their trade logs. Matching logic does not belong here.
 *
 * <p>Prices will be integer ticks, never floating point, because values such as
 * 0.1 have no exact double representation and price comparisons must be exact.
 */
package com.matchbook.model;
