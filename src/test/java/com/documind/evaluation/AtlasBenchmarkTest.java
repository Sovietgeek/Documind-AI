package com.documind.evaluation;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AtlasBenchmarkTest {
    @Test
    void comparesSameQuestionsAndOnlyScoresLabelledGroups() throws Exception {
        var reports = new EvaluationController(JsonMapper.builder().build()).reports();
        var questions = reports.getFirst().cases().stream().map(AtlasBenchmark.Sample::question).toList();
        assertThat(questions).hasSize(40).doesNotHaveDuplicates();
        for (var run : reports) {
            assertThat(run.cases()).extracting(AtlasBenchmark.Sample::question).containsExactlyElementsOf(questions);
            assertThat(run.recall()).extracting(AtlasBenchmark.Retrieval::group)
                    .containsExactly("answerable", "conflicting");
            assertThat(run.exactAnswers().total()).isEqualTo(10);
        }
        assertThat(reports).extracting(run -> run.exactAnswers().count()).containsExactly(6L, 8L, 7L);
        var current = reports.getLast();
        assertThat(current.citedSpans()).isEqualTo(14);
        assertThat(current.unsupportedResponses()).isEqualTo(new AtlasBenchmark.Score(0, 10));
        assertThat(current.conflicts()).isEqualTo(new AtlasBenchmark.Score(10, 10));
        assertThat(current.recall().getLast())
                .isEqualTo(new AtlasBenchmark.Retrieval("conflicting", 10, 0.95, 0.95, 1.0));
        assertThat(current.p50()).isEqualTo(614);
        assertThat(current.p95()).isEqualTo(914);
    }

    @Test
    void correctCitationAloneDoesNotProveCorrectness() {
        var claim = new AtlasBenchmark.Claim("Different sentence", "p.2");
        var sample = new AtlasBenchmark.Sample("answerable", "Example?", "Gold sentence", 10,
                "ANSWERED", false, true, List.of(claim), 1.0, 1.0, 1.0);
        assertThat(sample.exactAnswer()).isFalse();
    }

    @Test
    void roundsPercentileRanksUp() {
        long[] times = {10, 30, 40};
        assertThat(AtlasBenchmark.percentile(times, 50)).isEqualTo(30);
        assertThat(AtlasBenchmark.percentile(times, 95)).isEqualTo(40);
    }
}
