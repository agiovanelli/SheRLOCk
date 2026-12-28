package org.testlang.api.analysis;

import org.junit.jupiter.api.Test;
import org.testlang.api.dto.common.CompilerSource;
import org.testlang.api.dto.common.SourcePosition;
import org.testlang.api.dto.common.SourceRange;
import org.testlang.api.dto.report.DiagnosticReport.DiagnosticPhase;
import org.testlang.api.dto.report.DiagnosticReport.DiagnosticSeverity;

import static org.junit.jupiter.api.Assertions.*;

class SyntacticAnalyzerTest {
    private final LexicalAnalyzer lexer = new LexicalAnalyzer();
    private final SyntacticAnalyzer parser = new SyntacticAnalyzer();

    private LexicalAnalysisResult lex(String source) {
        return lexer.analyze(new CompilerSource("doc", "test.tlc", source));
    }

    private SyntacticAnalysisResult analyze(String source) {
        return parser.analyze(lex(source));
    }

    @Test
    void parsesExistingTokenStreamAndIgnoresHiddenTokens() {
        var lexical = lex(" ?? comment\r\n TEST \"D\" AS 1, 1 END");
        var result = parser.analyze(lexical);
        assertFalse(result.hasErrors());
        assertTrue(result.diagnostics().isEmpty());
        assertEquals("(PROGRAM (TEST \"D\" (BLOCK (AS 1 1))))", result.tree().toStringTree());
        assertTrue(lexical.tokenReport().tokens().stream()
                .anyMatch(t -> t.typeName().equals("LINE_COMMENT")));
    }

    @Test
    void missingEndUsesActualEndOfSource() {
        var result = analyze("TEST \"D\" AS 1, 1\r\n");
        assertTrue(result.hasErrors());
        assertNull(result.tree());
        var error = result.diagnostics().getFirst();
        assertEquals("syntactic-0", error.id());
        assertEquals("SYNTAX_ERROR", error.code());
        assertEquals(DiagnosticPhase.SYNTACTIC, error.phase());
        assertEquals(DiagnosticSeverity.ERROR, error.severity());
        var end = new SourcePosition(2, 1);
        assertEquals(new SourceRange(end, end), error.range());
        assertFalse(error.message().isBlank());
    }

    @Test
    void missingCommaUsesInsertionPosition() {
        var result = analyze("TEST \"D\"\r\n AS 1 1 END");
        var point = new SourcePosition(2, 7);
        assertEquals(new SourceRange(point, point), result.diagnostics().getFirst().range());
    }

    @Test
    void unexpectedTokenUsesCompleteTokenRange() {
        var result = analyze("TEST \"D\" AS 1, 1 END extra");
        assertTrue(result.hasErrors());
        assertNull(result.tree());
        assertEquals(new SourceRange(new SourcePosition(1, 22), new SourcePosition(1, 27)),
                result.diagnostics().getFirst().range());
    }

    @Test
    void emptySourceIsInvalidAtFirstPosition() {
        var result = analyze("");
        assertTrue(result.hasErrors());
        var point = new SourcePosition(1, 1);
        assertEquals(new SourceRange(point, point), result.diagnostics().getFirst().range());
    }

    @Test
    void lexicalErrorsCannotBePassedToParser() {
        assertThrows(IllegalArgumentException.class, () -> parser.analyze(lex("@")));
    }

    @Test
    void diagnosticsDoNotLeakBetweenRequests() {
        assertTrue(analyze("TEST").hasErrors());
        assertTrue(analyze("TEST \"D\" AS 1, 1 END").diagnostics().isEmpty());
    }
}
