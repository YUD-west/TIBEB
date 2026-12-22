package com.tibeb.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Token-aware SQLite DDL splitter preserving CREATE TRIGGER ... BEGIN ... END; blocks,
 * including nested CASE ... END expressions, comments, string literals,
 * and double-quoted, bracket-quoted [identifiers], and backtick-quoted `identifiers`.
 */
public final class SqlScriptSplitter {

    private SqlScriptSplitter() {
    }

    public static List<String> splitStatements(String sqlScript) {
        if (sqlScript == null || sqlScript.isBlank()) {
            return List.of();
        }
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        StringBuilder word = new StringBuilder();

        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        boolean inBracketQuote = false;
        boolean inBacktickQuote = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;

        int headerStep = 0; // 0 = start, 1 = saw CREATE, 2 = saw CREATE [TEMP] TRIGGER
        int blockDepth = 0;

        int len = sqlScript.length();
        for (int i = 0; i < len; i++) {
            char c = sqlScript.charAt(i);
            char next = (i + 1 < len) ? sqlScript.charAt(i + 1) : '\0';

            if (inLineComment) {
                if (c == '\n') {
                    inLineComment = false;
                    current.append(c);
                }
                continue;
            }
            if (inBlockComment) {
                if (c == '*' && next == '/') {
                    inBlockComment = false;
                    i++;
                }
                continue;
            }
            if (inSingleQuote) {
                current.append(c);
                if (c == '\'') {
                    if (next == '\'') {
                        current.append(next);
                        i++;
                    } else {
                        inSingleQuote = false;
                    }
                }
                continue;
            }
            if (inDoubleQuote) {
                current.append(c);
                if (c == '"') {
                    if (next == '"') {
                        current.append(next);
                        i++;
                    } else {
                        inDoubleQuote = false;
                    }
                }
                continue;
            }
            if (inBracketQuote) {
                current.append(c);
                if (c == ']') {
                    inBracketQuote = false;
                }
                continue;
            }
            if (inBacktickQuote) {
                current.append(c);
                if (c == '`') {
                    if (next == '`') {
                        current.append(next);
                        i++;
                    } else {
                        inBacktickQuote = false;
                    }
                }
                continue;
            }

            if (isWordChar(c)) {
                current.append(c);
                word.append(c);
                continue;
            }

            if (word.length() > 0) {
                String token = word.toString().toUpperCase(Locale.ROOT);
                word.setLength(0);
                if (blockDepth == 0) {
                    if (headerStep == 0 && "CREATE".equals(token)) {
                        headerStep = 1;
                    } else if (headerStep == 1) {
                        if ("TRIGGER".equals(token)) {
                            headerStep = 2;
                        } else if (!"TEMP".equals(token) && !"TEMPORARY".equals(token)) {
                            headerStep = -1;
                        }
                    } else if (headerStep == 2 && "BEGIN".equals(token)) {
                        blockDepth = 1;
                        headerStep = 0;
                    } else if (headerStep == 0) {
                        headerStep = -1;
                    }
                } else {
                    if ("CASE".equals(token) || "BEGIN".equals(token)) {
                        blockDepth++;
                    } else if ("END".equals(token)) {
                        blockDepth--;
                    }
                }
            }

            if (c == '-' && next == '-') {
                inLineComment = true;
                i++;
                continue;
            }
            if (c == '/' && next == '*') {
                inBlockComment = true;
                i++;
                continue;
            }
            if (c == '\'') {
                inSingleQuote = true;
                current.append(c);
                continue;
            }
            if (c == '"') {
                inDoubleQuote = true;
                current.append(c);
                continue;
            }
            if (c == '[') {
                inBracketQuote = true;
                current.append(c);
                continue;
            }
            if (c == '`') {
                inBacktickQuote = true;
                current.append(c);
                continue;
            }

            if (c == ';' && blockDepth == 0 && headerStep != 2) {
                String trimmed = current.toString().trim();
                if (!trimmed.isEmpty()) {
                    statements.add(trimmed);
                }
                current.setLength(0);
                headerStep = 0;
                continue;
            }

            current.append(c);
        }

        String remainder = current.toString().trim();
        if (!remainder.isEmpty()) {
            statements.add(remainder);
        }
        return statements;
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }
}
