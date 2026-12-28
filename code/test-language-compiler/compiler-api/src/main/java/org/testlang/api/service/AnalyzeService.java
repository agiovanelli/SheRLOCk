package org.testlang.api.service;

import org.springframework.stereotype.Service;
import org.testlang.api.analysis.LexicalAnalyzer;
import org.testlang.api.analysis.SyntacticAnalyzer;
import org.testlang.api.dto.request.AnalyzeRequest;
import org.testlang.api.dto.report.DiagnosticReport;
import org.testlang.api.dto.report.DiagnosticReport.AnalysisPhase;
import org.testlang.api.dto.report.DiagnosticReport.AnalysisPhaseResult;
import org.testlang.api.dto.report.DiagnosticReport.AnalysisPhaseStatus;
import org.testlang.api.dto.response.AnalyzeResponse;
import org.testlang.api.dto.response.AnalyzeResponse.AnalysisStatus;
import org.testlang.api.dto.response.StaticAnalysisReports;
import org.testlang.api.multipart.CompilerMultipartRequest;

import java.util.ArrayList;
import java.util.List;

// Coordina le anteprime di analisi senza eseguire il codice esterno.
@Service
public class AnalyzeService {
    private final LexicalAnalyzer lexicalAnalyzer;

    private final SyntacticAnalyzer syntacticAnalyzer;

    public AnalyzeService(LexicalAnalyzer lexicalAnalyzer, SyntacticAnalyzer syntacticAnalyzer) {
        this.lexicalAnalyzer = lexicalAnalyzer;
        this.syntacticAnalyzer = syntacticAnalyzer;
    }

    public AnalyzeResponse previewLexical(CompilerMultipartRequest<AnalyzeRequest> multipart) {
        return preview(multipart.request(), false);
    }

    public AnalyzeResponse previewSyntactic(CompilerMultipartRequest<AnalyzeRequest> multipart) {
        return preview(multipart.request(), true);
    }

    private AnalyzeResponse preview(AnalyzeRequest request, boolean includeSyntax) {
        var source = request.context().source();

        // L'analisi lessicale non dipende dalle librerie e non carica codice esterno.
        var lexical = lexicalAnalyzer.analyze(source);
        List<AnalysisPhaseResult> phases = new ArrayList<>();
        phases.add(new AnalysisPhaseResult(AnalysisPhase.LEXICAL,
                lexical.hasErrors() ? AnalysisPhaseStatus.FAILED : AnalysisPhaseStatus.COMPLETED, null));

        var allDiagnostics = new ArrayList<>(lexical.diagnostics());
        boolean invalid = lexical.hasErrors();
        String reason = invalid
                ? "Not executed because lexical errors were detected."
                : "Not available in the lexical preview.";

        boolean syntaxExecuted = includeSyntax && !invalid;
        if (syntaxExecuted) {
            var syntactic = syntacticAnalyzer.analyze(lexical);
            allDiagnostics.addAll(syntactic.diagnostics());
            invalid = syntactic.hasErrors();
            phases.add(new AnalysisPhaseResult(AnalysisPhase.SYNTACTIC,
                    invalid ? AnalysisPhaseStatus.FAILED : AnalysisPhaseStatus.COMPLETED, null));
            reason = invalid
                    ? "Not executed because syntactic errors were detected."
                    : "Not available in the syntactic preview.";
        }

        for (AnalysisPhase phase : AnalysisPhase.values()) {
            if (phase != AnalysisPhase.LEXICAL
                    && (phase != AnalysisPhase.SYNTACTIC || !syntaxExecuted)) {
                phases.add(new AnalysisPhaseResult(phase, AnalysisPhaseStatus.NOT_EXECUTED, reason));
            }
        }

        var diagnostics = new DiagnosticReport(source.documentId(), source.sourceContent(),
                List.copyOf(allDiagnostics), List.copyOf(phases));

        // TODO: convertire l'AST interno nel report REST e collegare le analisi successive.
        var reports = new StaticAnalysisReports(diagnostics, lexical.tokenReport(),
                null, null, null, null, null);
        return new AnalyzeResponse(request.requestId(),
                invalid ? AnalysisStatus.INVALID_SOURCE : AnalysisStatus.PARTIAL, reports);
    }
}
