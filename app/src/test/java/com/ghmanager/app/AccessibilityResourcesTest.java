package com.ghmanager.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

public class AccessibilityResourcesTest {
    /** Header action buttons are described at runtime by BaseRepoActivity.action(). */
    private static final Set<String> RUNTIME_DESCRIBED = new HashSet<>(Arrays.asList(
            "@+id/btnA1", "@+id/btnA2", "@+id/btnA3"));

    @Test
    public void everyImageButtonHasADescriptionOrIsHidden() throws Exception {
        for (File f : ResourceChecks.layouts()) {
            for (String e : ResourceChecks.elements(ResourceChecks.read(f), "ImageButton")) {
                String id = ResourceChecks.attr(e, "id");
                if (id != null && RUNTIME_DESCRIBED.contains(id)) continue;
                boolean ok = ResourceChecks.attr(e, "contentDescription") != null
                        || "no".equals(ResourceChecks.attr(e, "importantForAccessibility"));
                assertTrue(f.getName() + " " + id + " has no contentDescription", ok);
            }
        }
    }

    @Test
    public void clickableImagesHaveADescription() throws Exception {
        for (File f : ResourceChecks.layouts()) {
            for (String e : ResourceChecks.elements(ResourceChecks.read(f), "ImageView")) {
                if (!"true".equals(ResourceChecks.attr(e, "clickable"))) continue;
                assertTrue(f.getName() + " clickable ImageView without description",
                        ResourceChecks.attr(e, "contentDescription") != null);
            }
        }
    }

    @Test
    public void explicitTouchTargetsAreAtLeast48dp() throws Exception {
        for (File f : ResourceChecks.layouts()) {
            String xml = ResourceChecks.read(f);
            for (String tag : new String[]{"ImageButton", "ImageView"}) {
                for (String e : ResourceChecks.elements(xml, tag)) {
                    boolean clickable = tag.equals("ImageButton") || "true".equals(ResourceChecks.attr(e, "clickable"));
                    if (!clickable) continue;
                    for (String dim : new String[]{"layout_width", "layout_height"}) {
                        String v = ResourceChecks.attr(e, dim);
                        if (v == null || !v.matches("\\d+dp") || v.equals("0dp")) continue;
                        int dp = Integer.parseInt(v.substring(0, v.length() - 2));
                        assertTrue(f.getName() + " " + ResourceChecks.attr(e, "id") + " " + dim + "=" + v, dp >= 48);
                    }
                }
            }
        }
    }

    @Test
    public void textSizesUseScalableUnits() throws Exception {
        for (File f : ResourceChecks.layouts()) {
            String xml = ResourceChecks.read(f);
            assertEquals(f.getName(), 0, ResourceChecks.elements(xml, "TextView").stream()
                    .filter(e -> {
                        String v = ResourceChecks.attr(e, "textSize");
                        return v != null && !v.endsWith("sp");
                    }).count());
        }
    }

    @Test
    public void darkAndLightPalettesMeetWcagAaForText() throws Exception {
        Map<String, String> dark = ResourceChecks.colors(new File(ResourceChecks.res(), "values/colors.xml"));
        Map<String, String> theme = ResourceChecks.colors(new File(ResourceChecks.res(), "values/colors_themes.xml"));
        String[] fg = {"text_primary", "text_secondary", "text_hint", "accent_text"};
        String[] bg = {"bg", "surface", "surface_high"};
        for (String b : bg) {
            for (String t : fg) {
                assertTrue("dark " + t + " on " + b, ResourceChecks.contrast(
                        ResourceChecks.parseColor(dark.get(t)), ResourceChecks.parseColor(dark.get(b))) >= 4.5);
                assertTrue("light " + t + " on " + b, ResourceChecks.contrast(
                        ResourceChecks.parseColor(theme.get("light_" + t)),
                        ResourceChecks.parseColor(theme.get("light_" + b))) >= 4.5);
            }
        }
        assertTrue(ResourceChecks.contrast(ResourceChecks.parseColor(dark.get("on_accent")),
                ResourceChecks.parseColor(dark.get("accent"))) >= 4.5);
        assertTrue(ResourceChecks.contrast(ResourceChecks.parseColor(theme.get("light_on_accent")),
                ResourceChecks.parseColor(theme.get("light_accent"))) >= 4.5);
    }
}
