package com.ghmanager.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class WordDiffTest {
    @Test
    public void highlightsChangedWord() {
        WordDiff.Result r = WordDiff.diff("int count = 5;", "int total = 5;");
        assertEquals(1, r.left.size());
        assertEquals(4, r.left.get(0)[0]);
        assertEquals(9, r.left.get(0)[1]);
        assertEquals(1, r.right.size());
        assertEquals(4, r.right.get(0)[0]);
        assertEquals(9, r.right.get(0)[1]);
    }

    @Test
    public void equalLinesHaveNoRanges() {
        WordDiff.Result r = WordDiff.diff("same", "same");
        assertTrue(r.left.isEmpty());
        assertTrue(r.right.isEmpty());
    }

    @Test
    public void pureInsertionOnRight() {
        WordDiff.Result r = WordDiff.diff("a b", "a x b");
        assertTrue(r.left.isEmpty());
        assertEquals(1, r.right.size());
    }

    @Test
    public void splitPairsRuns() {
        List<PatchLines.Line> ls = PatchLines.parse("@@ -1,3 +1,3 @@\n keep\n-old value\n+new value\n-gone\n tail\n");
        List<SplitDiff.Row> rows = SplitDiff.build(ls);
        assertEquals(5, rows.size());
        assertEquals("@@ -1,3 +1,3 @@", rows.get(0).header);
        assertEquals("old value", rows.get(2).left.text);
        assertEquals("new value", rows.get(2).right.text);
        assertTrue(rows.get(2).leftHi.size() > 0);
        assertEquals("gone", rows.get(3).left.text);
        assertEquals(null, rows.get(3).right);
    }
}
