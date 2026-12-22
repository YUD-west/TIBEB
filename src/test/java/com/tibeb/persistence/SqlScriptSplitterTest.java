package com.tibeb.persistence;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqlScriptSplitterTest {

    @Test
    void preservesAndExecutesTriggerWithNestedCaseEndAndSemicolonsInSqlite() throws Exception {
        String sql = """
                -- Leading comment with BEGIN and END;
                CREATE TABLE demo (id INTEGER PRIMARY KEY, val INTEGER, note TEXT);

                CREATE TRIGGER trg_nested_case
                AFTER UPDATE OF val ON demo
                BEGIN
                    UPDATE demo
                    SET note = CASE
                                   WHEN NEW.val > 10 THEN
                                       CASE WHEN NEW.note = 'END;' THEN 'nested-end' ELSE 'over-10' END
                                   ELSE 'under-10'
                               END
                    WHERE id = NEW.id;
                    SELECT RAISE(ABORT, 'blocked; check CASE END') WHERE NEW.val < 0;
                END;

                /* trailing block comment ; */
                INSERT INTO demo (id, val, note) VALUES (1, 5, 'ok');
                """;

        List<String> statements = SqlScriptSplitter.splitStatements(sql);
        assertEquals(3, statements.size());
        assertTrue(statements.get(0).startsWith("CREATE TABLE demo"));
        assertTrue(statements.get(1).startsWith("CREATE TRIGGER trg_nested_case"));
        assertTrue(statements.get(1).endsWith("END"));
        assertTrue(statements.get(2).startsWith("INSERT INTO demo"));

        try (Connection conn = DriverManager.getConnection("jdbc:sqlite::memory:");
             Statement stmt = conn.createStatement()) {
            for (String s : statements) {
                stmt.execute(s);
            }
            stmt.execute("UPDATE demo SET val = 20, note = 'END;' WHERE id = 1");
            try (ResultSet rs = stmt.executeQuery("SELECT note FROM demo WHERE id = 1")) {
                assertTrue(rs.next());
                assertEquals("nested-end", rs.getString(1));
            }
        }
    }

    @Test
    void handlesBracketBacktickDoubleQuotesEscapedQuotesAndWhenCaseHeaderInSqlite() throws Exception {
        String sql = """
                CREATE TABLE [BEGIN] (
                    [END] INTEGER PRIMARY KEY,
                    `CASE``BEGIN;` TEXT,
                    "END""QUOTE;" TEXT
                );

                CREATE TEMP TRIGGER trg_quoted_and_when_case
                AFTER INSERT ON [BEGIN]
                WHEN (CASE WHEN NEW.[END] > 0 THEN 1 ELSE 0 END) = 1
                BEGIN
                    UPDATE [BEGIN]
                    SET `CASE``BEGIN;` = 'it''s; BEGIN END; CASE',
                        "END""QUOTE;" = 'done; END'
                    WHERE [END] = NEW.[END];
                END;

                INSERT INTO [BEGIN] ([END], `CASE``BEGIN;`, "END""QUOTE;")
                VALUES (1, 'init', 'init');
                """;

        List<String> statements = SqlScriptSplitter.splitStatements(sql);
        assertEquals(3, statements.size());
        assertTrue(statements.get(0).startsWith("CREATE TABLE [BEGIN]"));
        assertTrue(statements.get(1).startsWith("CREATE TEMP TRIGGER trg_quoted_and_when_case"));
        assertTrue(statements.get(1).endsWith("END"));
        assertTrue(statements.get(2).startsWith("INSERT INTO [BEGIN]"));

        try (Connection conn = DriverManager.getConnection("jdbc:sqlite::memory:");
             Statement stmt = conn.createStatement()) {
            for (String s : statements) {
                stmt.execute(s);
            }
            try (ResultSet rs = stmt.executeQuery(
                    "SELECT `CASE``BEGIN;`, \"END\"\"QUOTE;\" FROM [BEGIN] WHERE [END] = 1")) {
                assertTrue(rs.next());
                assertEquals("it's; BEGIN END; CASE", rs.getString(1));
                assertEquals("done; END", rs.getString(2));
            }
        }
    }
}
