package mergeguard.inputgen;

/** records/runs.csv 한 줄. final_label 필드는 일부러 없다(평가 담당자가 별도 사본에 붙인다). */
public record SummaryRow(String runId, String caseId, Method method, String baseSha, String aSha, String bSha,
        String mergedTree, String ruleVersion, String promptVersion, String seed, int inputBudget, int attempted,
        int executed, int invalid, int duplicate, int runFailed, Long firstReproductionMs, Long generationMs,
        Long executionMs, Prediction prediction, String evidencePath, String notes) {
}
