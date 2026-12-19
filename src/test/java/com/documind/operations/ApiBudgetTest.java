package com.documind.operations;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ApiBudgetTest {
    @Test
    void limitsAreIsolatedAndRenewAtTheMinuteBoundary() {
        var budget = new ApiBudget();
        assertThat(budget.admit("alice", 1, 1)).isTrue();
        assertThat(budget.admit("alice", 1, 1)).isFalse();
        assertThat(budget.admit("bob", 1, 1)).isTrue();
        assertThat(budget.admit("alice", 2, 1)).isTrue();
    }
}
