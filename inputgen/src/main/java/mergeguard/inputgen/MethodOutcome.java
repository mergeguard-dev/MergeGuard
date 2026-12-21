package mergeguard.inputgen;

import java.util.List;

public record MethodOutcome(Prediction prediction, int executed, int runFailed, Long firstReproductionMs,
        Integer firstPositiveValidOrdinal, String notes, List<InputRun> runs) {
}
