package org.testlang.api.analysis;

import org.antlr.runtime.tree.CommonTree;
import org.testlang.api.dto.report.DiagnosticReport.Diagnostic;

import java.util.List;

// Conserva l'AST interno solo quando il parser riconosce un programma valido.
public record SyntacticAnalysisResult(CommonTree tree, List<Diagnostic> diagnostics) {
    public SyntacticAnalysisResult {
        diagnostics = List.copyOf(diagnostics);
    }

    public boolean hasErrors() {
        return tree == null;
    }
}
