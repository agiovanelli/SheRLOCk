package org.testlang.api.service;

import org.junit.jupiter.api.Test;
import org.testlang.api.analysis.ASTReportBuilder;
import org.testlang.api.analysis.LexicalAnalyzer;
import org.testlang.api.analysis.SyntacticAnalyzer;
import org.testlang.api.dto.common.CompilerContext;
import org.testlang.api.dto.common.CompilerSource;
import org.testlang.api.dto.request.AnalyzeRequest;
import org.testlang.api.dto.report.DiagnosticReport.AnalysisPhase;
import org.testlang.api.dto.report.DiagnosticReport.AnalysisPhaseStatus;
import org.testlang.api.dto.response.AnalyzeResponse.AnalysisStatus;
import org.testlang.api.multipart.CompilerMultipartRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AnalyzeServiceTest {
    private final AnalyzeService service = new AnalyzeService(new LexicalAnalyzer(), new SyntacticAnalyzer(), new ASTReportBuilder());

    private org.testlang.api.dto.response.AnalyzeResponse preview(String source) {
        return service.previewLexical(request(source));
    }

    private CompilerMultipartRequest<AnalyzeRequest> request(String source) {
        var context = new CompilerContext(new CompilerSource("doc", "test.tlc", source), List.of(), 0L);
        return new CompilerMultipartRequest<>(new AnalyzeRequest("req", context), List.of());
    }

    @Test
    void lexicallyValidButSyntacticallyUnverifiedSourceIsPartial() {
        // TEST da solo non forma un programma valido: il lexer non può verificarlo.
        var response = preview("TEST");
        assertEquals("req", response.requestId());
        assertEquals(AnalysisStatus.PARTIAL, response.status());
        assertEquals("TEST", response.reports().diagnostics().sourceContent());
        assertEquals("doc", response.reports().tokens().documentId());
        assertEquals(AnalysisPhaseStatus.COMPLETED, response.reports().diagnostics().phases().getFirst().status());
        var phases = response.reports().diagnostics().phases();
        assertEquals(List.of(AnalysisPhase.values()), phases.stream().map(p -> p.phase()).toList());
        assertTrue(phases.stream().skip(1).allMatch(p -> p.status() == AnalysisPhaseStatus.NOT_EXECUTED));
        assertNull(response.reports().ast());
        assertNull(response.reports().symbols());
        assertNull(response.reports().cfg());
        assertNull(response.reports().dataFlow());
        assertNull(response.reports().tests());
    }

    @Test
    void lexicalErrorMarksInvalidSourceAndSkipsAllLaterPhases() {
        var response = preview("TEST @ END");
        assertEquals(AnalysisStatus.INVALID_SOURCE, response.status());
        assertEquals(AnalysisPhaseStatus.FAILED, response.reports().diagnostics().phases().getFirst().status());
        assertTrue(response.reports().diagnostics().phases().stream().skip(1)
                .allMatch(p -> p.status() == AnalysisPhaseStatus.NOT_EXECUTED));
        assertFalse(response.reports().diagnostics().diagnostics().isEmpty());
        assertFalse(response.reports().tokens().tokens().isEmpty());
    }

    @Test
    void validSyntaxCompletesFirstTwoPhasesButRemainsPartial() {
        var response = service.previewSyntactic(request("TEST \"D\" AS 1, 1 END"));
        var phases = response.reports().diagnostics().phases();
        assertEquals(AnalysisStatus.PARTIAL, response.status());
        assertEquals(List.of(AnalysisPhase.values()), phases.stream().map(p -> p.phase()).toList());
        assertEquals(AnalysisPhaseStatus.COMPLETED, phases.get(0).status());
        assertEquals(AnalysisPhaseStatus.COMPLETED, phases.get(1).status());
        assertTrue(phases.stream().skip(2).allMatch(p -> p.status() == AnalysisPhaseStatus.NOT_EXECUTED));
        assertTrue(response.reports().diagnostics().diagnostics().isEmpty());
        assertNull(response.reports().ast());
        assertFalse(response.reports().tokens().tokens().isEmpty());
    }

    @Test
    void invalidSyntaxKeepsTokensAndSkipsLaterPhases() {
        var response = service.previewSyntactic(request("TEST \"D\" AS 1 1 END"));
        var phases = response.reports().diagnostics().phases();
        assertEquals(AnalysisStatus.INVALID_SOURCE, response.status());
        assertEquals(AnalysisPhaseStatus.COMPLETED, phases.get(0).status());
        assertEquals(AnalysisPhaseStatus.FAILED, phases.get(1).status());
        assertTrue(phases.stream().skip(2).allMatch(p -> p.status() == AnalysisPhaseStatus.NOT_EXECUTED));
        assertEquals("SYNTAX_ERROR", response.reports().diagnostics().diagnostics().getFirst().code());
        assertFalse(response.reports().tokens().tokens().isEmpty());
        assertNull(response.reports().ast());
    }

    @Test
    void lexicalFailurePreventsSyntacticAnalysis() {
        var response = service.previewSyntactic(request("TEST @ END"));
        assertEquals(AnalysisStatus.INVALID_SOURCE, response.status());
        var phases = response.reports().diagnostics().phases();
        assertEquals(AnalysisPhaseStatus.FAILED, phases.getFirst().status());
        assertTrue(phases.stream().skip(1).allMatch(p -> p.status() == AnalysisPhaseStatus.NOT_EXECUTED));
        assertTrue(response.reports().diagnostics().diagnostics().stream()
                .allMatch(d -> d.phase() == org.testlang.api.dto.report.DiagnosticReport.DiagnosticPhase.LEXICAL));
    }

    @Test
    void astPreviewReturnsTreeAndCompletesFirstThreePhases() {
        var response = service.previewAst(request("TEST \"D\" AS 1, 1 END"));
        assertEquals(AnalysisStatus.PARTIAL, response.status());
        var phases = response.reports().diagnostics().phases();
        assertEquals(List.of(AnalysisPhase.values()), phases.stream().map(p -> p.phase()).toList());
        assertTrue(phases.stream().limit(3).allMatch(p -> p.status() == AnalysisPhaseStatus.COMPLETED));
        assertTrue(phases.stream().skip(3).allMatch(p -> p.status() == AnalysisPhaseStatus.NOT_EXECUTED));
        assertEquals("PROGRAM", response.reports().ast().root().kind());
        assertTrue(response.reports().diagnostics().diagnostics().isEmpty());
    }

    @Test
    void astPreviewOmitsTreeWhenEarlierPhasesFail() {
        for (String source : List.of("TEST @", "TEST")) {
            var response = service.previewAst(request(source));
            assertEquals(AnalysisStatus.INVALID_SOURCE, response.status());
            assertNull(response.reports().ast());
            assertEquals(AnalysisPhaseStatus.NOT_EXECUTED,
                    response.reports().diagnostics().phases().get(2).status());
        }
    }
}
