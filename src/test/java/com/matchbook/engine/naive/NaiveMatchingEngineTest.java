package com.matchbook.engine.naive;

import com.matchbook.engine.MatchingEngine;
import com.matchbook.engine.MatchingEngineContractTest;

/**
 * Runs every contract test against the naive engine.
 *
 * <p>There are no tests here because all of the expected behavior belongs to the contract:
 * the optimized engine must pass exactly the same tests.
 */
class NaiveMatchingEngineTest extends MatchingEngineContractTest {

    @Override
    protected MatchingEngine createEngine() {
        return new NaiveMatchingEngine();
    }
}
