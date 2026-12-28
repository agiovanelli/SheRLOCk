package org.testlang.compiler;

import org.antlr.runtime.tree.CommonTree;

public class ParserMain {

    public static void main(String[] args) {

        // SOURCE CODE
        String source = """
                TEST "Calculator validation"

                    INPUT x IN -100 TO 100

                    ?? Variable declarations
                    SET a = 10
                    SET price = 19.99
                    SET active = TRUE

                    SET result = CALL add(x, a)

                    IF result >= 0 AND active THEN
                        ASTRUE result != 0
                    ELSE
                        ASFALSE active
                    END

                    FOR i = 1 TO 5 THEN
                        AS i % 2, 0
                    END

                    SET user = NULL
                    ASNULL user

                END
                """;

        // ANALYSIS
        SyntaxAnalyzer.Result result =
                SyntaxAnalyzer.parse(source);

        System.out.println("=".repeat(75));
        System.out.println("SYNTACTIC ANALYSIS");
        System.out.println("=".repeat(75));

        // ERROR HANDLING
        if (!result.valid()) {

            if (result.phase() == SyntaxAnalyzer.Phase.LEXER) {

                System.out.println(
                        "LEXICAL ANALYSIS FAILED"
                );

            } else {

                System.out.println(
                        "SYNTACTIC ANALYSIS FAILED"
                );
            }

            System.out.println("-".repeat(75));

            for (String error : result.errors()) {
                System.out.println(error);
            }

            System.out.println("-".repeat(75));

            System.out.println(
                    "Total errors: " + result.errors().size()
            );

            return;
        }

        // SUCCESSFUL ANALYSIS
        System.out.println("LEXICAL ANALYSIS SUCCESSFUL");
        System.out.println("SYNTACTIC ANALYSIS SUCCESSFUL");

        CommonTree tree = result.tree();

        // AST REPRESENTATION
        System.out.println();
        System.out.println("=".repeat(75));
        System.out.println("ABSTRACT SYNTAX TREE");
        System.out.println("=".repeat(75));

        System.out.println(tree.toStringTree());

        // AST - HIERARCHICAL REPRESENTATION
        System.out.println();
        System.out.println("=".repeat(75));
        System.out.println("HIERARCHICAL AST");
        System.out.println("=".repeat(75));

        printTree(tree, 0);

        System.out.println("=".repeat(75));
    }

    // AST PRINTING
    private static void printTree(
            CommonTree tree,
            int level) {

        if (tree == null) {
            return;
        }

        String indentation = "    ".repeat(level);

        System.out.println(
                indentation + tree.getText()
        );

        for (int i = 0; i < tree.getChildCount(); i++) {

            CommonTree child =
                    (CommonTree) tree.getChild(i);

            printTree(child, level + 1);
        }
    }
}