package com.ghmanager.app;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ManifestPolicyTest {
    private String manifest() throws Exception {
        return ResourceChecks.read(ResourceChecks.manifest());
    }

    @Test
    public void noActivityHandlesOrientationOrSizeChangesItself() throws Exception {
        String m = manifest();
        assertFalse(m.contains("screenSize"));
        assertFalse(m.contains("orientation|"));
        assertFalse(m.contains("fontScale"));
    }

    @Test
    public void allFilesPermissionIsOnlyDeclaredThroughThePlaceholder() throws Exception {
        String m = manifest();
        assertFalse(m.contains("android:name=\"android.permission.MANAGE_EXTERNAL_STORAGE\""));
        assertTrue(m.contains("${allFilesPermission}"));
        assertFalse(m.contains("requestLegacyExternalStorage"));
    }

    @Test
    public void installPermissionStaysForTheUpdaterOnly() throws Exception {
        assertTrue(manifest().contains("REQUEST_INSTALL_PACKAGES"));
        java.io.File dir = new java.io.File("src/main/java/com/ghmanager/app");
        if (!dir.isDirectory()) dir = new java.io.File("app/src/main/java/com/ghmanager/app");
        for (java.io.File f : dir.listFiles()) {
            if (!f.getName().endsWith(".java") || f.getName().equals("Perms.java")) continue;
            String s = ResourceChecks.read(f);
            assertFalse(f.getName() + " installs APKs outside the updater",
                    s.contains("Perms.installApk") || (s.contains("Perms.installUpdate") && !f.getName().equals("UpdateActivity.java")));
        }
    }

    @Test
    public void splitRulesCoverTheFourListDetailPairs() throws Exception {
        java.io.File f = new java.io.File(ResourceChecks.res(), "xml/split_rules.xml");
        String s = ResourceChecks.read(f);
        for (String n : new String[]{"ReposActivity", "RepoHomeActivity", "IssuesActivity", "IssueDetailActivity",
                "CommitsActivity", "CommitDiffActivity", "ActionsActivity", "RunDetailActivity"}) {
            assertTrue(n, s.contains("com.ghmanager.app." + n));
        }
    }
}
