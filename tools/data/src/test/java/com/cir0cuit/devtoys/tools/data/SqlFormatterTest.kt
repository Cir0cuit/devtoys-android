package com.cir0cuit.devtoys.tools.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SqlFormatterTest {

    @Test
    fun clausesGetOwnLineWithIndentedContent() {
        assertEquals(
            "SELECT\n  a,\n  b\nFROM\n  t\nWHERE\n  x = 1\n  AND y = 2\nORDER BY\n  a",
            formatSql("SELECT a, b FROM t WHERE x = 1 AND y = 2 ORDER BY a")
        )
    }

    @Test
    fun keywordCaseIsPreservedByDefault() {
        assertEquals("select\n  a\nfrom\n  t", formatSql("select a from t"))
    }

    @Test
    fun keywordCaseCanBeChangedWithoutTouchingIdentifiers() {
        assertEquals("SELECT\n  a\nFROM\n  t", formatSql("select a from t", keywordCase = SqlKeywordCase.UPPER))
        assertEquals("select\n  A\nfrom\n  T", formatSql("SELECT A FROM T", keywordCase = SqlKeywordCase.LOWER))
        assertEquals("SELECT 'from' FROM t", minifySql("select 'from' from t", SqlKeywordCase.UPPER))
    }

    @Test
    fun multiWordKeywordWhitespaceIsCollapsed() {
        assertEquals("SELECT\n  a\nFROM\n  t\nGROUP BY\n  a", formatSql("SELECT a FROM t GROUP \n  BY a"))
    }

    @Test
    fun joinsAreIndentedUnderFrom() {
        assertEquals(
            "SELECT\n  *\nFROM\n  a\n  LEFT JOIN b ON a.id = b.id\n  INNER JOIN c ON c.id = a.id\n  LEFT OUTER JOIN d ON d.id = a.id",
            formatSql("SELECT * FROM a LEFT JOIN b ON a.id = b.id INNER JOIN c ON c.id = a.id LEFT OUTER JOIN d ON d.id = a.id")
        )
    }

    @Test
    fun subqueriesNest() {
        assertEquals(
            "SELECT\n  *\nFROM\n  (\n    SELECT\n      a\n    FROM\n      t\n  ) x\nWHERE\n  id IN (\n    SELECT\n      id\n    FROM\n      u\n  )",
            formatSql("SELECT * FROM (SELECT a FROM t) x WHERE id IN (SELECT id FROM u)")
        )
    }

    @Test
    fun functionCallsAndValueListsStayInline() {
        assertEquals(
            "SELECT\n  COUNT(*),\n  MAX(a)\nFROM\n  t\nWHERE\n  a IN (1, 2)\n  AND b BETWEEN 1 AND 5",
            formatSql("SELECT COUNT(*), MAX(a) FROM t WHERE a IN (1,2) AND b BETWEEN 1 AND 5")
        )
    }

    @Test
    fun clauseKeywordsInsideFunctionParensDoNotBreak() {
        assertEquals("SELECT\n  EXTRACT(YEAR FROM d)\nFROM\n  t", formatSql("SELECT EXTRACT(YEAR FROM d) FROM t"))
    }

    @Test
    fun caseExpressionIsIndented() {
        assertEquals(
            "SELECT\n  CASE\n    WHEN a = 1 AND b = 2 THEN 'x'\n    ELSE 'y'\n  END AS c\nFROM\n  t",
            formatSql("SELECT CASE WHEN a = 1 AND b = 2 THEN 'x' ELSE 'y' END AS c FROM t")
        )
    }

    @Test
    fun insertWithMultipleRows() {
        assertEquals(
            "INSERT INTO\n  t (a, b)\nVALUES\n  (1, 'x'),\n  (2, 'y')",
            formatSql("INSERT INTO t (a, b) VALUES (1, 'x'), (2, 'y')")
        )
    }

    @Test
    fun updateSetAndReturning() {
        assertEquals(
            "UPDATE\n  t\nSET\n  a = 1,\n  b = 2\nWHERE\n  id = 3\nRETURNING\n  id",
            formatSql("UPDATE t SET a = 1, b = 2 WHERE id = 3 RETURNING id")
        )
    }

    @Test
    fun cteAndUnion() {
        assertEquals(
            "WITH\n  x AS (\n    SELECT\n      1\n  )\nSELECT\n  *\nFROM\n  x\nUNION ALL\nSELECT\n  2",
            formatSql("WITH x AS (SELECT 1) SELECT * FROM x UNION ALL SELECT 2")
        )
    }

    @Test
    fun statementsAreSeparatedByBlankLine() {
        assertEquals("SELECT\n  1;\n\nDELETE FROM\n  t;", formatSql("SELECT 1; DELETE FROM t;"))
    }

    @Test
    fun indentWidthFour() {
        assertEquals("SELECT\n    a\nFROM\n    t", formatSql("SELECT a FROM t", indentWidth = 4))
    }

    @Test
    fun keywordsInsideStringLiteralsAreUntouched() {
        assertEquals("SELECT\n  'select from where'\nFROM\n  t", formatSql("SELECT 'select from where' FROM t"))
        assertEquals("SELECT\n  'it''s from here'\nFROM\n  t", formatSql("SELECT 'it''s from here' FROM t"))
    }

    @Test
    fun keywordsInsideQuotedIdentifiersAreUntouched() {
        assertEquals("SELECT\n  \"from\",\n  `where`,\n  [and]\nFROM\n  t", formatSql("SELECT \"from\", `where`, [and] FROM t"))
    }

    @Test
    fun keywordsInsideCommentsAreUntouched() {
        assertEquals("SELECT\n  a /* from where */\nFROM\n  t", formatSql("SELECT a /* from where */ FROM t"))
        assertEquals("SELECT\n  a -- from where\nFROM\n  t", formatSql("SELECT a -- from where\nFROM t"))
    }

    @Test
    fun keywordSubstringsInIdentifiersAreNotSplit() {
        assertEquals(
            "SELECT\n  orders,\n  android,\n  fromage,\n  sel_or\nFROM\n  t",
            formatSql("SELECT orders, android, fromage, sel_or FROM t")
        )
    }

    @Test
    fun leadingWhitespaceIsTrimmed() {
        assertEquals("SELECT\n  1", formatSql("   SELECT 1"))
    }

    @Test
    fun minifyCollapsesWhitespaceAndDropsComments() {
        assertEquals(
            "SELECT a, b FROM t WHERE x = 'a  b';",
            minifySql("SELECT a, -- c\n  b /* x */ FROM t\nWHERE  x = 'a  b';")
        )
        assertEquals("SELECT a b", minifySql("SELECT a/*x*/b"))
    }

    @Test
    fun unterminatedLiteralRunsToTheEndAndIsReported() {
        assertEquals("select\n  'abc from t where (x", formatSql("select 'abc from t where (x"))
        assertEquals("select 'a  from", minifySql("select 'a  from"))
        assertTrue(hasUnterminatedSql("select 'abc from t"))
        assertTrue(hasUnterminatedSql("select \"a from t"))
        assertTrue(hasUnterminatedSql("select 'it''s"))
        assertTrue(hasUnterminatedSql("select 1 /* note"))
        assertFalse(hasUnterminatedSql("select 'it''s', \"a\", [b] from t /* c */ -- d"))
    }

    @Test
    fun namesAfterADotAndParametersAreNotKeywords() {
        assertEquals(
            "SELECT\n  a\nFROM\n  t\nLIMIT\n  :limit\nOFFSET\n  :offset",
            formatSql("select a from t limit :limit offset :offset", keywordCase = SqlKeywordCase.UPPER)
        )
        assertEquals("SELECT a FROM t LIMIT :limit OFFSET :offset", minifySql("select a from t limit :limit offset :offset", SqlKeywordCase.UPPER))
        assertEquals(
            "SELECT\n  t.key,\n  t.limit\nFROM\n  t\nWHERE\n  t.set = @set\n  AND x = #{limit}",
            formatSql("select t.key, t.limit from t where t.set = @set and x = #{limit}", keywordCase = SqlKeywordCase.UPPER)
        )
        assertEquals("SELECT x::date FROM t", minifySql("select x::date from t", SqlKeywordCase.UPPER))
    }

    @Test
    fun hashCommentsEndAtTheLineBreak() {
        // MySQL: "#" starts a comment that runs to the end of the line.
        val sql = "select a, # it's first\nb # second\nfrom t"
        assertEquals("select\n  a,\n  # it's first\n  b # second\nfrom\n  t", formatSql(sql))
        assertEquals("select a, # it's first\nb # second\nfrom t", minifySql(sql))
        assertFalse(hasUnterminatedSql(sql))
        // SQL Server temporary table, PostgreSQL JSON path operator
        assertEquals("select * from #temp where a #> b", minifySql("select * from #temp where a #> b"))
    }

    @Test
    fun hashCommentsWithoutASpaceEndAtTheLineBreak() {
        // MySQL 8.4 Reference Manual, "Comments": from a # character to the end of the line, no space needed.
        assertEquals("select\n  a,\n  #first\n  b\nfrom\n  t", formatSql("select a, #first\nb from t"))
        assertEquals("select\n  a,\n  #first\n  b\nfrom\n  t", formatSql("select a,#first\nb from t"))
        assertEquals("#comment\nselect 1", minifySql("#comment\nselect 1"))
        assertEquals("#don't join, or from\nselect\n  'a  b'", formatSql("#don't join, or from\r\nselect 'a  b'"))
        assertEquals("SELECT a FROM t #limit rows\nWHERE a = 1", minifySql("select a from t #limit rows\nwhere a = 1", SqlKeywordCase.UPPER))
    }

    @Test
    fun hashNamesAndOperatorsStayCode() {
        assertEquals("SELECT\n  *\nFROM\n  #temp t\nWHERE\n  a = 1", formatSql("SELECT *\nFROM #temp t\nWHERE a = 1"))
        assertEquals("SELECT\n  *\nFROM\n  #temp\nWHERE\n  a = 1", formatSql("SELECT * FROM #temp WHERE a = 1\n"))
        assertEquals("CREATE TABLE #t (\n  id int,\n  b int\n);\n\nSELECT\n  1", formatSql("CREATE TABLE #t (\n id int,\n b int\n);\nSELECT 1"))
        assertEquals("CREATE TABLE ##t (id int)", minifySql("CREATE TABLE ##t\n(id int)"))
        assertEquals("select a #>> '{b}', c #- '{d}' from t where x = #{limit} and y = 1", minifySql("select a #>> '{b}',\nc #- '{d}'\nfrom t where x = #{limit}\nand y = 1"))
    }

    @Test
    fun longLiteralsAreKeptWhole() {
        val literal = "'" + "x".repeat(300_000) + "''" + "y".repeat(300_000) + "'"
        assertEquals("select\n  $literal", formatSql("select $literal"))
        assertFalse(hasUnterminatedSql("select $literal"))
    }

    @Test
    fun minifyKeepsHintsAndExecutableComments() {
        assertEquals("select /*+ INDEX(t i) */ a from t", minifySql("select /*+ INDEX(t i) */ a /* x */ from t"))
        assertEquals("/*!40101 SET NAMES utf8 */;", minifySql("/*!40101 SET NAMES utf8 */;"))
    }

    @Test
    fun clausesWithAnotherClauseKeywordInsideStayTogether() {
        assertEquals("SELECT\n  *\nFROM\n  t FOR UPDATE", formatSql("select * from t for update", keywordCase = SqlKeywordCase.UPPER))
        assertEquals(
            "INSERT INTO\n  t (id)\nVALUES\n  (1) ON CONFLICT (id) DO UPDATE SET a = 1,\n  b = 2",
            formatSql("INSERT INTO t (id) VALUES (1) ON CONFLICT (id) DO UPDATE SET a = 1, b = 2")
        )
        assertEquals("SELECT\n  a IS NOT DISTINCT FROM b\nFROM\n  t", formatSql("SELECT a IS NOT DISTINCT FROM b FROM t"))
        assertEquals("SELECT\n  ts::timestamp WITH TIME ZONE\nFROM\n  t", formatSql("SELECT ts::timestamp WITH TIME ZONE FROM t"))
        assertEquals("ALTER TABLE t ALTER COLUMN a SET NOT NULL", formatSql("ALTER TABLE t ALTER COLUMN a SET NOT NULL"))
    }

    @Test
    fun createTableHasOneColumnPerLine() {
        assertEquals(
            "CREATE TABLE t (\n  id int PRIMARY KEY,\n  name varchar(20) NOT NULL,\n  p int REFERENCES q (a, b) ON DELETE SET NULL\n);\n\nSELECT\n  1",
            formatSql("CREATE TABLE t (id int PRIMARY KEY, name varchar(20) NOT NULL, p int REFERENCES q (a, b) ON DELETE SET NULL); SELECT 1")
        )
        assertEquals("CREATE TEMP TABLE IF NOT EXISTS s.\"t\" (\n  a int\n)", formatSql("CREATE TEMP TABLE IF NOT EXISTS s.\"t\" (a int)"))
        assertEquals("CREATE TABLE t AS (\n  SELECT\n    1\n)", formatSql("CREATE TABLE t AS (SELECT 1)"))
    }
}
