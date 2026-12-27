package org.testlang.compiler;

import static org.junit.jupiter.api.Assertions.*;

import static org.testlang.compiler.SyntaxAnalyzer.Phase.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TestLanguageParserTest {

    // UTILITY METHODS
    private static String program(String body) {

        return "TEST \"T\" " + body + " END";
    }

    private static String tree(String source) {

        SyntaxAnalyzer.Result result =
                SyntaxAnalyzer.parse(source);

        assertEquals(
                OK,
                result.phase(),
                result.errors().toString()
        );

        return result.tree().toStringTree();
    }

    // OPERATOR PRECEDENCE
    @Test
    void precedence() {

        assertEquals(
                "(PROGRAM (TEST \"T\" (BLOCK " +
                "(ASTRUE (OR (AND (NOT " +
                "(== (< (+ (NEG x) (* 2 3)) 8) TRUE)) y) z)))))",

                tree(program(
                        "ASTRUE NOT -x + 2 * 3 < 8 == TRUE " +
                        "AND y OR z"
                ))
        );
    }

    // GROUPING AND ASSOCIATIVITY
    @Test
    void groupingAndAssociativity() {

        assertEquals(
                "(PROGRAM (TEST \"T\" (BLOCK " +
                "(AS (- (- 10 3) 2) (* (+ 1 2) 3)))))",

                tree(program(
                        "AS 10-3-2, (1+2)*3"
                ))
        );
    }

    // NESTED FUNCTION CALLS
    @Test
    void nestedCalls() {

        assertEquals(
                "(PROGRAM (TEST \"T\" (BLOCK " +
                "(SET r (CALL f (CALL g) 2 (+ x 1))))))",

                tree(program(
                        "SET r = CALL f(CALL g(), 2, x+1)"
                ))
        );
    }

    // NESTED BLOCKS
    @Test
    void nestedBlocks() {

        assertEquals(
                "(PROGRAM (TEST \"T\" " +
                "(INPUT x (NEG 2) 2) " +
                "(BLOCK (FOR i 1 x " +
                "(BLOCK (IF (> i 1) " +
                "(BLOCK (CALL f i)) " +
                "(BLOCK (AS i 1))))))))",

                tree(program("""
                        INPUT x IN -2 TO 2

                        FOR i = 1 TO x THEN
                            IF i > 1 THEN
                                CALL f(i)
                            ELSE
                                AS i, 1
                            END
                        END
                        """))
        );
    }

    // VALID SYNTAX
    @ParameterizedTest
    @ValueSource(strings = {

        "INPUT x IN 0 TO 10 INPUT y IN -3 TO -1 CALL reset()",

        "SET p = 19.99 SET s = \"Hello??\" + name SET active = FALSE",

        "SET user = NULL ASNULL user ASFALSE FALSE ASTRUE TRUE",

        "IF x >= 5 THEN ASTRUE x != 0 END",

        "FOR i = 1+2 TO CALL limit() THEN AS i%2,0 END",

        "ASTRUE NOT NOT x OR a <= b AND c > d",

        "AS 10--5, 15 ?? comment\n AS -(-2), 2",

        "AS CALL add(2, 3)*4, 20",

        "ASTRUE 25",

        "AS missing,10",

        "SET x = 10 / 0",

        "AS 10,20"
    })
    void validSyntax(String body) {

        tree(program(body));
    }

    // MULTIPLE TEST DECLARATIONS
    @Test
    void multipleTests() {

        tree(
                program("AS 5+3,8") +
                "\n" +
                program("AS 10-4,6") +
                " ?? fine"
        );
    }

    // SYNTAX ERRORS
    @ParameterizedTest
    @ValueSource(strings = {

        "",

        "TEST \"T\" END",

        "TEST T CALL x() END",

        "TEST \"T\" AS 5,5",

        "TEST \"T\" INPUT x IN 0 TO 1 END",

        "TEST \"T\" AS 1,1 END END",

        "TEST \"T\" SET a=1 INPUT x IN 0 TO 1 END",

        "TEST \"T\" INPUT x IN 0.5 TO 1 CALL f() END",

        "TEST \"T\" INPUT x IN a TO 1 AS x,0 END",

        "TEST \"T\" IF TRUE THEN INPUT x IN 0 TO 1 END END",

        "TEST \"T\" IF TRUE THEN ELSE CALL f() END END",

        "TEST \"T\" IF x THEN AS x,1 END",

        "TEST \"T\" FOR i=1 TO 5 CALL f() END END",

        "TEST \"T\" AS 5 == END",

        "TEST \"T\" AS 1 END",

        "TEST \"T\" CALL f(1,) END",

        "TEST \"T\" SET x = add(1,2) END",

        "TEST \"T\" SET x = (1+2 END",

        "TEST \"T\" SET x == 3 END"
    })
    void syntaxError(String source) {

        SyntaxAnalyzer.Result result =
                SyntaxAnalyzer.parse(source);

        assertEquals(PARSER, result.phase());

        assertFalse(result.errors().isEmpty());

        assertNull(result.tree());
    }

    // LEXICAL ERRORS
    @ParameterizedTest
    @ValueSource(strings = {

        "SET x = @1",

        "AS 1,1;",

        "SET s = \"unfinished"
    })
    void lexicalError(String body) {

        SyntaxAnalyzer.Result result =
                SyntaxAnalyzer.parse(program(body));

        assertEquals(LEXER, result.phase());

        assertFalse(result.errors().isEmpty());

        assertNull(result.tree());
    }
}