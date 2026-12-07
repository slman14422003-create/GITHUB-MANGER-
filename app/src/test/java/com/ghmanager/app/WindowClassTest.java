package com.ghmanager.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WindowClassTest {
    @Test
    public void widthBreakpoints() {
        assertEquals(WindowClass.COMPACT, WindowClass.widthClass(599));
        assertEquals(WindowClass.MEDIUM, WindowClass.widthClass(600));
        assertEquals(WindowClass.MEDIUM, WindowClass.widthClass(839));
        assertEquals(WindowClass.EXPANDED, WindowClass.widthClass(840));
    }

    @Test
    public void heightBreakpoints() {
        assertEquals(WindowClass.COMPACT, WindowClass.heightClass(479));
        assertEquals(WindowClass.MEDIUM, WindowClass.heightClass(480));
        assertEquals(WindowClass.EXPANDED, WindowClass.heightClass(900));
        assertTrue(WindowClass.shortHeight(360));
        assertFalse(WindowClass.shortHeight(800));
    }

    @Test
    public void sidePaddingCentresTheColumn() {
        assertEquals(0, WindowClass.sidePaddingDp(411, 840));
        assertEquals(0, WindowClass.sidePaddingDp(840, 840));
        assertEquals(220, WindowClass.sidePaddingDp(1280, 840));
        assertEquals(0, WindowClass.sidePaddingDp(1280, 0));
    }

    @Test
    public void gridColumnsAreBounded() {
        assertEquals(1, WindowClass.gridColumns(100));
        assertEquals(2, WindowClass.gridColumns(360));
        assertEquals(6, WindowClass.gridColumns(2000));
    }
}
