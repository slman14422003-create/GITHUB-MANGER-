package com.ghmanager.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class TaskListTest {
    private static final String BODY = "intro\n- [ ] one\n- [x] two\n```\n- [ ] code\n```\n* [X] three\n1. [ ] four\n";

    @Test
    public void parsesItemsOutsideFences() {
        List<TaskList.Item> l = TaskList.parse(BODY);
        assertEquals(4, l.size());
        assertFalse(l.get(0).checked);
        assertTrue(l.get(1).checked);
        assertTrue(l.get(2).checked);
        assertEquals("four", l.get(3).text);
    }

    @Test
    public void toggleChangesOnlyThatItem() {
        String r = TaskList.toggle(BODY, 0, true);
        assertTrue(r.contains("- [x] one"));
        assertTrue(r.contains("- [ ] code"));
        String back = TaskList.toggle(r, 1, false);
        assertTrue(back.contains("- [ ] two"));
        assertTrue(back.contains("* [X] three"));
    }

    @Test
    public void progressCounts() {
        int[] p = TaskList.progress(BODY);
        assertEquals(2, p[0]);
        assertEquals(4, p[1]);
    }

    @Test
    public void outOfRangeIsNoop() {
        assertEquals(BODY, TaskList.toggle(BODY, 9, true));
    }
}
