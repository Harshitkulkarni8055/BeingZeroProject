/**
 * The naive engine: resting orders in plain lists, scanned in full for each match.
 *
 * <p>Why build it first: it is slow but simple, so it is easier to verify by hand.
 * It then acts as the reference that the optimized engine must agree with.
 */
package com.matchbook.engine.naive;
