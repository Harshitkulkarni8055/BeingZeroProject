/**
 * The optimized engine, which combines three data structures:
 *
 * <ul>
 *   <li>a self-balancing ordered tree of price levels, to find the best price quickly;
 *   <li>a FIFO queue at each price level, so the oldest order trades first;
 *   <li>a hash map from order ID to order, so a cancellation needs no scan.
 * </ul>
 */
package com.matchbook.engine.optimized;
