/**
 * The contract that every matching engine follows.
 *
 * <p>Why a shared contract: the same tests and the same event stream can then run
 * against both the naive and the optimized engine without knowing which is which.
 */
package com.matchbook.engine;
