package org.testlang.api.analysis;

import org.junit.jupiter.api.Test;
import org.testlang.api.dto.common.CompilerSource;
import org.testlang.api.dto.common.SourcePosition;
import org.testlang.api.dto.common.SourceRange;
import org.testlang.api.dto.report.ASTReport;
import org.testlang.api.dto.report.ASTReport.ASTNode;
import tools.jackson.databind.node.JsonNodeFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ASTReportBuilderTest {
    private final LexicalAnalyzer lexer = new LexicalAnalyzer();
    private final SyntacticAnalyzer parser = new SyntacticAnalyzer();
    private final ASTReportBuilder builder = new ASTReportBuilder();

    private ASTReport report(String source) {
        var lexical = lexer.analyze(new CompilerSource("doc", "test.tlc", source));
        return builder.build(lexical, parser.analyze(lexical));
    }

    private SourceRange range(int line, int start, int end) {
        return new SourceRange(new SourcePosition(line, start), new SourcePosition(line, end));
    }

    private List<ASTNode> flatten(ASTNode root) {
        List<ASTNode> nodes = new ArrayList<>();
        nodes.add(root);
        for (var child : root.children()) nodes.addAll(flatten(child));
        return nodes;
    }

    @Test
    void preservesStructureAndSourceContext() {
        String source = "TEST \"Demo\" AS 1, 1 END";
        var report = report(source);
        assertEquals("doc", report.documentId());
        assertEquals(source, report.sourceContent());
        var root = report.root();
        assertEquals("PROGRAM", root.kind());
        assertEquals(range(1, 1, 24), root.range());
        var test = root.children().getFirst();
        assertEquals("TEST", test.kind());
        assertEquals(JsonNodeFactory.instance.stringNode("Demo"), test.children().getFirst().value());
        var assertion = test.children().get(1).children().getFirst();
        assertEquals("AS", assertion.kind());
        assertEquals(range(1, 13, 20), assertion.range());
        assertEquals(JsonNodeFactory.instance.numberNode(1L), assertion.children().getFirst().value());
        assertEquals(List.of(), assertion.children().getFirst().children());
    }

    @Test
    void reconstructsIntermediateOperatorRangesIncludingOperands() {
        var root = report("TEST \"D\"\n AS 10 - 3 - 2, -(1 + 2)\nEND").root();
        var assertion = root.children().getFirst().children().get(1).children().getFirst();
        var minus = assertion.children().getFirst();
        assertEquals("BINARY_EXPRESSION", minus.kind());
        assertEquals(range(2, 5, 15), minus.range());
        assertEquals(range(2, 5, 11), minus.children().getFirst().range());
        var neg = assertion.children().get(1);
        assertEquals("UNARY_EXPRESSION", neg.kind());
        assertEquals("-", neg.label());
        assertEquals(range(2, 17, 25), neg.range());
        assertEquals(JsonNodeFactory.instance.stringNode("-"), neg.attributes().get("operator"));
    }

    @Test
    void mapsIdentifiersBooleansNullAndDecimals() {
        var nodes = flatten(report("TEST \"D\" SET x = 1.25 ASTRUE TRUE ASFALSE FALSE ASNULL NULL END").root());
        assertTrue(nodes.stream().anyMatch(n -> n.kind().equals("IDENTIFIER")
                && JsonNodeFactory.instance.stringNode("x").equals(n.value())));
        assertTrue(nodes.stream().anyMatch(n -> n.kind().equals("BOOLEAN")
                && JsonNodeFactory.instance.booleanNode(true).equals(n.value())));
        assertTrue(nodes.stream().anyMatch(n -> n.kind().equals("BOOLEAN")
                && JsonNodeFactory.instance.booleanNode(false).equals(n.value())));
        assertTrue(nodes.stream().anyMatch(n -> n.kind().equals("NULL") && n.value().isNull()));
        assertTrue(nodes.stream().anyMatch(n -> n.kind().equals("DECIMAL") && n.value().isNumber()));
    }

    @Test
    void retainsExactLexemesForNumbersBeyondClientPrecision() {
        var nodes = flatten(report("TEST \"D\" AS 9007199254740993, 0.1234567890123456789 END").root());
        assertTrue(nodes.stream().anyMatch(n -> n.label().equals("9007199254740993")
                && JsonNodeFactory.instance.stringNode(n.label()).equals(n.value())));
        assertTrue(nodes.stream().anyMatch(n -> n.label().equals("0.1234567890123456789")
                && JsonNodeFactory.instance.stringNode(n.label()).equals(n.value())));
    }

    @Test
    void idsAreUniqueAndRepeatableAcrossRequests() {
        String source = "TEST \"D\" AS 1, 1 END TEST \"D2\" AS 2, 2 END";
        var ids = flatten(report(source).root()).stream().map(ASTNode::id).toList();
        assertEquals(ids.size(), new HashSet<>(ids).size());
        assertEquals(ids, flatten(report(source).root()).stream().map(ASTNode::id).toList());
        assertEquals("ast-0", ids.getFirst());
    }

    @Test
    void rejectsInvalidSyntaxInsteadOfConvertingRecoveryTree() {
        var lexical = lexer.analyze(new CompilerSource("doc", "test.tlc", "TEST"));
        var syntactic = parser.analyze(lexical);
        assertThrows(IllegalArgumentException.class, () -> builder.build(lexical, syntactic));
    }
}
