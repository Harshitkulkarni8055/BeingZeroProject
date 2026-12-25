package com.matchbook.engine.optimized;

import com.matchbook.engine.MatchingEngine;
import com.matchbook.engine.MatchingEngineContractTest;

/**
 * Runs every contract test against the optimized engine: exactly the same scenarios that
 * the naive engine has to pass.
 */
class OptimizedMatchingEngineTest extends MatchingEngineContractTest {

    @Override
    protected MatchingEngine createEngine() {
        return new OptimizedMatchingEngine();
    }
}
