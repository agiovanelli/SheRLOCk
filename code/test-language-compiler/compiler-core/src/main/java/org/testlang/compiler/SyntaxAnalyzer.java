package org.testlang.compiler;

import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;

import org.antlr.runtime.ANTLRStringStream;
import org.antlr.runtime.CommonTokenStream;
import org.antlr.runtime.RecognitionException;
import org.antlr.runtime.tree.CommonTree;

import org.testlang.parser.TestLanguageLexer;
import org.testlang.parser.TestLanguageParser;

public final class SyntaxAnalyzer {

    private SyntaxAnalyzer() {
    }
    // ANALYSIS PHASE
    public enum Phase {
        LEXER,
        PARSER,
        OK
    }

    // ANALYSIS RESULT
    public record Result(
            Phase phase,
            CommonTree tree,
            List<String> errors
    ) {

        public Result {
            errors = List.copyOf(errors);
        }

        public boolean valid() {
            return phase == Phase.OK;
        }
    }

    // LEXICAL AND SYNTACTIC ANALYSIS
    public static Result parse(String source) {

        // Input stream
        ANTLRStringStream input =
                new ANTLRStringStream(source);

        // Lexer
        TestLanguageLexer lexer =
                new TestLanguageLexer(input);

        // Token stream
        CommonTokenStream tokens =
                new CommonTokenStream(lexer);

        tokens.fill();

        // Lexical error
        if (lexer.hasLexicalErrors()) {

            return new Result(
                    Phase.LEXER,
                    null,
                    lexer.getLexicalErrors()
            );
        }

        return parseTokens(tokens, (error, message) -> {});
    }

    // Riutilizza un flusso già tokenizzato, validato e non ancora consumato dal parser.
    // Il listener riceve gli errori originali per costruire la diagnostica strutturata.
    public static Result parseTokens(CommonTokenStream tokens,
            BiConsumer<RecognitionException, String> errorListener) {
        Objects.requireNonNull(tokens);
        Objects.requireNonNull(errorListener);

        TestLanguageParser parser = new TestLanguageParser(tokens) {
            @Override
            public void displayRecognitionError(String[] names, RecognitionException error) {
                super.displayRecognitionError(names, error);
                errorListener.accept(error, getErrorMessage(error, names));
            }
        };

        try {

            // Parsing
            TestLanguageParser.program_return result =
                    parser.program();

            // AST extraction
            CommonTree tree =
                    (CommonTree) result.getTree();

            // Syntax error checking
            if (!parser.hasSyntaxErrors()
                    && tree != null) {

                return new Result(
                        Phase.OK,
                        tree,
                        List.of()
                );
            }

        } catch (RecognitionException e) {

            parser.displayRecognitionError(
                    parser.getTokenNames(),
                    e
            );
        }

        // Invalid syntax
        return new Result(
                Phase.PARSER,
                null,
                parser.getSyntaxErrors()
        );
    }
}
