package org.testlang.api.analysis;

import org.antlr.runtime.CommonToken;
import org.antlr.runtime.MissingTokenException;
import org.antlr.runtime.RecognitionException;
import org.antlr.runtime.Token;
import org.springframework.stereotype.Component;
import org.testlang.api.dto.common.SourceRange;
import org.testlang.api.dto.report.DiagnosticReport.Diagnostic;
import org.testlang.api.dto.report.DiagnosticReport.DiagnosticPhase;
import org.testlang.api.dto.report.DiagnosticReport.DiagnosticSeverity;
import org.testlang.compiler.SyntaxAnalyzer;

import java.util.ArrayList;
import java.util.List;

// Adatta il risultato del parser ai contratti REST senza ripetere l'analisi lessicale.
@Component
public class SyntacticAnalyzer {

    public SyntacticAnalysisResult analyze(LexicalAnalysisResult lexical) {
        if (lexical.hasErrors()) {
            throw new IllegalArgumentException("Cannot parse a source with lexical errors");
        }

        String source = lexical.tokenReport().sourceContent();
        SourceCoordinates coordinates = new SourceCoordinates(source);
        List<Diagnostic> diagnostics = new ArrayList<>();

        var result = SyntaxAnalyzer.parseTokens(lexical.tokenStream(), (error, message) ->
                diagnostics.add(new Diagnostic("syntactic-" + diagnostics.size(), "SYNTAX_ERROR",
                        DiagnosticSeverity.ERROR, DiagnosticPhase.SYNTACTIC,
                        message, errorRange(error, coordinates, source.length()))));

        // Un risultato non valido deve avere almeno una segnalazione diagnostica.
        if (!result.valid() && diagnostics.isEmpty()) {
            diagnostics.add(new Diagnostic("syntactic-0", "SYNTAX_ERROR",
                    DiagnosticSeverity.ERROR, DiagnosticPhase.SYNTACTIC,
                    "Unable to construct a valid syntax tree.", null));
        }

        return new SyntacticAnalysisResult(result.valid() ? result.tree() : null, diagnostics);
    }

    private static SourceRange errorRange(RecognitionException error,
            SourceCoordinates coordinates, int sourceLength) {
        Token token = error.token;
        if (token != null && token.getType() == Token.EOF) {
            return coordinates.range(sourceLength, sourceLength);
        }
        if (token instanceof CommonToken common) {
            int start = common.getStartIndex();
            // Un token mancante va inserito prima del token corrente.
            int end = error instanceof MissingTokenException ? start : common.getStopIndex() + 1;
            return coordinates.range(start, end);
        }
        return null;
    }
}
