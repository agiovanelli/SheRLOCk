parser grammar TestLanguageParser;

options {
    language = Java;
    tokenVocab = TestLanguageLexer;
    output = AST;
    ASTLabelType = CommonTree;
}

tokens {
    PROGRAM;
    BLOCK;
    NEG;
}

@header {
    package org.testlang.parser;
}

// SYNTAX ERROR HANDLING
@members {

    private final java.util.List<String> errors =
        new java.util.ArrayList<String>();

    @Override
    public void displayRecognitionError(
            String[] names,
            RecognitionException e) {

        String message =
            getErrorHeader(e) + " " +
            getErrorMessage(e, names);

        errors.add(message);
    }

    public java.util.List<String> getSyntaxErrors() {

        return java.util.Collections.unmodifiableList(
            errors
        );
    }

    public boolean hasSyntaxErrors() {

        return !errors.isEmpty();
    }
}

// STRUCTURE
program
    : testDeclaration+ EOF
      -> ^(PROGRAM testDeclaration+)
    ;

testDeclaration
    : TEST STRING inputDeclaration* block END
      -> ^(TEST STRING inputDeclaration* block)
    ;

// INPUT DECLARATIONS
inputDeclaration
    : INPUT ID IN signedInteger TO signedInteger
      -> ^(INPUT ID signedInteger signedInteger)
    ;

signedInteger
    : MINUS INTEGER -> ^(NEG INTEGER)
    | INTEGER
    ;

// STATEMENTS
block
    : statement+
      -> ^(BLOCK statement+)
    ;

statement
    : SET ID ASSIGN expression
      -> ^(SET ID expression)

    | functionCall

    | AS expression COMMA expression
      -> ^(AS expression expression)

    | ASTRUE^ expression
    | ASFALSE^ expression
    | ASNULL^ expression

    | ifStatement
    | forStatement
    ;

// CONDITIONAL STATEMENTS
ifStatement
    : IF expression THEN yes=block
      (ELSE no=block)? END

      -> ^(IF expression $yes $no?)
    ;

// FOR LOOPS
forStatement
    : FOR ID ASSIGN expression TO expression
      THEN block END

      -> ^(FOR ID expression expression block)
    ;

// FUNCTION CALLS
functionCall
    : CALL ID LPAREN
      (expression (COMMA expression)*)?
      RPAREN

      -> ^(CALL ID expression*)
    ;

// EXPRESSIONS
expression
    : logicalOr
    ;

logicalOr
    : logicalAnd (OR^ logicalAnd)*
    ;

logicalAnd
    : logicalNot (AND^ logicalNot)*
    ;

logicalNot
    : NOT^ logicalNot
    | equality
    ;

equality
    : comparison ((EQ | NEQ)^ comparison)*
    ;

comparison
    : additive ((LT | LE | GT | GE)^ additive)*
    ;

additive
    : product ((PLUS | MINUS)^ product)*
    ;

product
    : unary ((MULT | DIV | MOD)^ unary)*
    ;

unary
    : MINUS unary -> ^(NEG unary)
    | primary
    ;

// PRIMARY EXPRESSIONS
primary
    : INTEGER
    | DECIMAL
    | STRING
    | TRUE
    | FALSE
    | NULL
    | ID
    | functionCall
    | LPAREN! expression RPAREN!
    ;