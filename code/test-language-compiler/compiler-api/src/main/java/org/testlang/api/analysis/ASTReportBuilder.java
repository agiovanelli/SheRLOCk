package org.testlang.api.analysis;

import org.antlr.runtime.CommonToken;
import org.antlr.runtime.CommonTokenStream;
import org.antlr.runtime.Token;
import org.antlr.runtime.tree.CommonTree;
import org.springframework.stereotype.Component;
import org.testlang.api.dto.report.ASTReport;
import org.testlang.api.dto.report.ASTReport.ASTNode;
import org.testlang.parser.TestLanguageParser;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.testlang.parser.TestLanguageParser.*;

// Converte l'albero ANTLR nel contratto REST senza modificare la grammatica.
@Component
public class ASTReportBuilder {
    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;
    private static final BigInteger MAX_SAFE_INTEGER = BigInteger.valueOf(9007199254740991L);

    public ASTReport build(LexicalAnalysisResult lexical, SyntacticAnalysisResult syntactic) {
        if (lexical.hasErrors() || syntactic.hasErrors()) {
            throw new IllegalArgumentException("A valid syntax tree is required");
        }
        var report = lexical.tokenReport();
        var conversion = new Conversion(lexical.tokenStream(), report.sourceContent());
        return new ASTReport(report.documentId(), report.sourceContent(),
                conversion.convert(syntactic.tree()).node());
    }

    private record Span(int start, int end) {
        Span union(Span other) {
            if (other == null) return this;
            return new Span(Math.min(start, other.start), Math.max(end, other.end));
        }
    }

    private record Converted(ASTNode node, Span span) {}

    // Lo stato della visita è locale alla singola richiesta.
    private static final class Conversion {
        private final CommonTokenStream tokens;
        private final SourceCoordinates coordinates;
        private final int sourceLength;
        private int nextId;

        Conversion(CommonTokenStream tokens, String source) {
            this.tokens = tokens;
            coordinates = new SourceCoordinates(source);
            sourceLength = source.length();
        }

        Converted convert(CommonTree tree) {
            String id = "ast-" + nextId++;
            Span span = tokenBounds(tree);
            List<ASTNode> children = new ArrayList<>();
            for (int i = 0; i < tree.getChildCount(); i++) {
                var child = convert((CommonTree) tree.getChild(i));
                children.add(child.node());
                span = span == null ? child.span() : span.union(child.span());
            }
            // I nodi intermedi degli operatori possono avere limiti ANTLR incompleti.
            // L'unione con gli intervalli dei figli ricostruisce l'espressione.
            if (tree.getType() == PROGRAM) span = new Span(0, sourceLength);
            var range = span == null ? null : coordinates.range(span.start(), span.end());

            String kind = kind(tree.getType());
            String label = tree.getType() == NEG ? "-" : tree.getText();
            Map<String, JsonNode> attributes = switch (kind) {
                case "UNARY_EXPRESSION", "BINARY_EXPRESSION" ->
                        Map.of("operator", JSON.stringNode(label));
                default -> null;
            };
            var node = new ASTNode(id, kind, label, value(tree), range, attributes, List.copyOf(children));
            return new Converted(node, span);
        }

        private Span tokenBounds(CommonTree tree) {
            Span span = spanOf(tokenAt(tree.getTokenStartIndex()));
            Span last = spanOf(tokenAt(tree.getTokenStopIndex()));
            if (span == null) span = last;
            else span = span.union(last);

            // Il token concreto dell'operatore/keyword integra i limiti della produzione.
            Span own = spanOf(tree.getToken());
            return span == null ? own : span.union(own);
        }

        private Token tokenAt(int index) {
            return index >= 0 && index < tokens.size() ? tokens.get(index) : null;
        }

        private Span spanOf(Token token) {
            // I token sintetici e EOF non rappresentano caratteri del sorgente.
            if (!(token instanceof CommonToken common) || common.getTokenIndex() < 0
                    || common.getType() == Token.EOF) return null;
            int start = common.getStartIndex();
            int end = common.getStopIndex() + 1;
            return start >= 0 && end > start && end <= sourceLength ? new Span(start, end) : null;
        }
    }

    private static String kind(int type) {
        return switch (type) {
            case ID -> "IDENTIFIER";
            case TRUE, FALSE -> "BOOLEAN";
            case NEG, NOT -> "UNARY_EXPRESSION";
            case PLUS, MINUS, MULT, DIV, MOD, EQ, NEQ, LT, LE, GT, GE, AND, OR ->
                    "BINARY_EXPRESSION";
            default -> TestLanguageParser.tokenNames[type];
        };
    }

    private static JsonNode value(CommonTree tree) {
        String text = tree.getText();
        return switch (tree.getType()) {
            case ID -> JSON.stringNode(text);
            case STRING -> JSON.stringNode(text.substring(1, text.length() - 1));
            case TRUE -> JSON.booleanNode(true);
            case FALSE -> JSON.booleanNode(false);
            case NULL -> JSON.nullNode();
            case INTEGER -> integerValue(text);
            case DECIMAL -> decimalValue(text);
            default -> null;
        };
    }

    // Mantiene il lessema esatto anche per numeri non rappresentabili dal client JavaScript.
    private static JsonNode integerValue(String text) {
        BigInteger number = new BigInteger(text);
        return number.compareTo(MAX_SAFE_INTEGER) <= 0
                ? JSON.numberNode(number.longValueExact()) : JSON.stringNode(text);
    }

    private static JsonNode decimalValue(String text) {
        BigDecimal number = new BigDecimal(text);
        double approximate = number.doubleValue();
        return Double.isFinite(approximate) && BigDecimal.valueOf(approximate).compareTo(number) == 0
                ? JSON.numberNode(number) : JSON.stringNode(text);
    }
}
