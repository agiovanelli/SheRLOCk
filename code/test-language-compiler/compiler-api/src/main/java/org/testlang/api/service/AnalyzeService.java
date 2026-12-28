package org.testlang.api.service;

import org.springframework.stereotype.Service;
import org.testlang.api.analysis.ASTReportBuilder;
import org.testlang.api.analysis.LexicalAnalyzer;
import org.testlang.api.dto.report.ASTReport;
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
    private final ASTReportBuilder astReportBuilder;

    private enum Preview { LEXICAL, SYNTACTIC, AST }

    public AnalyzeService(LexicalAnalyzer lexicalAnalyzer, SyntacticAnalyzer syntacticAnalyzer,
            ASTReportBuilder astReportBuilder) {
        this.lexicalAnalyzer = lexicalAnalyzer;
        this.syntacticAnalyzer = syntacticAnalyzer;
        this.astReportBuilder = astReportBuilder;
    }

    public AnalyzeResponse previewLexical(CompilerMultipartRequest<AnalyzeRequest> multipart) {
        return preview(multipart.request(), Preview.LEXICAL);
    }

    public AnalyzeResponse previewSyntactic(CompilerMultipartRequest<AnalyzeRequest> multipart) {
        return preview(multipart.request(), Preview.SYNTACTIC);
    }

    public AnalyzeResponse previewAst(CompilerMultipartRequest<AnalyzeRequest> multipart) {
        return preview(multipart.request(), Preview.AST);
    }

    private AnalyzeResponse preview(AnalyzeRequest request, Preview preview) {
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

        ASTReport ast = null;
        boolean syntaxExecuted = preview != Preview.LEXICAL && !invalid;
        if (syntaxExecuted) {
            var syntactic = syntacticAnalyzer.analyze(lexical);
            allDiagnostics.addAll(syntactic.diagnostics());
            invalid = syntactic.hasErrors();
            phases.add(new AnalysisPhaseResult(AnalysisPhase.SYNTACTIC,
                    invalid ? AnalysisPhaseStatus.FAILED : AnalysisPhaseStatus.COMPLETED, null));
            reason = invalid
                    ? "Not executed because syntactic errors were detected."
                    : "Not available in the syntactic preview.";

            if (!invalid && preview == Preview.AST) {
                ast = astReportBuilder.build(lexical, syntactic);
                phases.add(new AnalysisPhaseResult(AnalysisPhase.AST, AnalysisPhaseStatus.COMPLETED, null));
                reason = "Not available in the AST preview.";
            }
        }

        for (AnalysisPhase phase : AnalysisPhase.values()) {
            if (phase != AnalysisPhase.LEXICAL
                    && (phase != AnalysisPhase.SYNTACTIC || !syntaxExecuted)
                    && (phase != AnalysisPhase.AST || ast == null)) {
                phases.add(new AnalysisPhaseResult(phase, AnalysisPhaseStatus.NOT_EXECUTED, reason));
            }
        }

        var diagnostics = new DiagnosticReport(source.documentId(), source.sourceContent(),
                List.copyOf(allDiagnostics), List.copyOf(phases));

        // TODO: collegare le analisi semantiche e le fasi successive.
        var reports = new StaticAnalysisReports(diagnostics, lexical.tokenReport(),
                ast, null, null, null, null);
        return new AnalyzeResponse(request.requestId(),
                invalid ? AnalysisStatus.INVALID_SOURCE : AnalysisStatus.PARTIAL, reports);
    }
}
