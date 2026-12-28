package org.testlang.api.analysis;

import org.antlr.runtime.CommonTokenStream;
import org.testlang.api.dto.report.DiagnosticReport.Diagnostic;
import org.testlang.api.dto.report.TokenReport;

import java.util.List;

// I risultati lessicali sono utilizzabili anche in assenza delle fasi successive.
public record LexicalAnalysisResult(TokenReport tokenReport, List<Diagnostic> diagnostics,
        CommonTokenStream tokenStream) {
    public LexicalAnalysisResult {
        diagnostics = List.copyOf(diagnostics);
    }

    public boolean hasErrors() {
        return diagnostics.stream().anyMatch(d -> d.severity() ==
                org.testlang.api.dto.report.DiagnosticReport.DiagnosticSeverity.ERROR);
    }
}
