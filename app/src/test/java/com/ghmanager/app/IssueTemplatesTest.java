package com.ghmanager.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class IssueTemplatesTest {
    @Test
    public void markdownFrontMatter() {
        String t = "---\nname: Bug report\nabout: Something broke\ntitle: \"[BUG] \"\nlabels: bug, triage\nassignees:\n  - octocat\n---\n\n## Steps\n";
        IssueTemplates.Template x = IssueTemplates.fromMarkdown("bug.md", t);
        assertEquals("Bug report", x.name);
        assertEquals("Something broke", x.about);
        assertEquals("[BUG] ", x.title);
        assertEquals(2, x.labels.size());
        assertEquals("octocat", x.assignees.get(0));
        assertTrue(x.body.contains("## Steps"));
    }

    @Test
    public void formBuildsBody() {
        String t = "name: Feature\ndescription: Ask for one\ntitle: \"[FR] \"\nlabels: [\"enhancement\"]\nbody:\n"
                + "  - type: markdown\n    attributes:\n      value: hello\n"
                + "  - type: textarea\n    attributes:\n      label: Problem\n      placeholder: describe\n"
                + "  - type: checkboxes\n    attributes:\n      label: Checks\n      options:\n        - label: Searched\n";
        IssueTemplates.Template x = IssueTemplates.fromForm("f.yml", t);
        assertTrue(x.form);
        assertEquals("Feature", x.name);
        assertEquals("[FR] ", x.title);
        assertEquals("enhancement", x.labels.get(0));
        assertTrue(x.body.contains("### Problem"));
        assertTrue(x.body.contains("- [ ] Searched"));
    }
}
