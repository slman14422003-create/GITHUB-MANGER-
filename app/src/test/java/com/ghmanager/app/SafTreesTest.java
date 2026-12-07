package com.ghmanager.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.junit.Test;

public class SafTreesTest {
    @Test
    public void addPutsNewestFirstAndDeduplicates() {
        Set<String> cur = new LinkedHashSet<>(Arrays.asList("a", "b"));
        List<String> out = SafTrees.add(cur, "b");
        assertEquals(Arrays.asList("b", "a"), out);
    }

    @Test
    public void addCapsTheList() {
        Set<String> cur = new LinkedHashSet<>();
        for (int i = 0; i < SafTrees.MAX + 5; i++) cur.add("u" + i);
        assertEquals(SafTrees.MAX, SafTrees.add(cur, "new").size());
        assertEquals("new", SafTrees.add(cur, "new").get(0));
    }

    @Test
    public void addIgnoresEmptyUri() {
        Set<String> cur = new LinkedHashSet<>(Arrays.asList("a"));
        assertEquals(Arrays.asList("a"), SafTrees.add(cur, ""));
        assertEquals(Arrays.asList("a"), SafTrees.add(cur, null));
    }

    @Test
    public void removeDropsOnlyThatEntry() {
        Set<String> cur = new LinkedHashSet<>(Arrays.asList("a", "b", "c"));
        assertEquals(Arrays.asList("a", "c"), SafTrees.remove(cur, "b"));
        assertTrue(SafTrees.remove(null, "b").isEmpty());
    }

    @Test
    public void labelUsesLastFolderName() {
        assertEquals("Work", SafTrees.labelOf("primary:Download/Work"));
        assertEquals("Download", SafTrees.labelOf("primary:Download/"));
        assertEquals("primary", SafTrees.labelOf("primary:"));
        assertEquals("", SafTrees.labelOf(""));
    }

    @Test
    public void fileNamesAreSanitised() {
        assertEquals("a_b", SafTrees.safeFileName("a/b"));
        assertEquals("file", SafTrees.safeFileName(".."));
        assertEquals("file", SafTrees.safeFileName(null));
        assertEquals("ok.txt", SafTrees.safeFileName("ok.txt"));
    }
}
