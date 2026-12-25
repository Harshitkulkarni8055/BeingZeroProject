/**
 * Generates the order-event stream and measures both engines on it.
 *
 * <p>Why separate: measuring code must not leak into the engines it measures.
 * The stream must be deterministic (same seed, same events) so that both engines
 * receive identical work and any difference in results is a real bug.
 */
package com.matchbook.benchmark;
