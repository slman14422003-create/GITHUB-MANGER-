package com.ghmanager.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

public class DeepLinkParserTest {

    private static DeepLinkParser.Target p(String u) {
        return DeepLinkParser.parse(u);
    }

    @Test
    public void repo() {
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.REPO, "octo", "hello", "", "", 0, 0), p("https://github.com/octo/hello"));
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.REPO, "octo", "hello", "", "", 0, 0), p("https://www.github.com/octo/hello/"));
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.REPO, "octo", "hello", "", "", 0, 0), p("https://github.com/octo/hello.git"));
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.REPO, "octo", "hello", "", "", 0, 0), p("https://github.com/octo/hello?tab=readme#readme"));
    }

    @Test
    public void file() {
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.FILE, "o", "r", "main", "src/A.java", 0, 0), p("https://github.com/o/r/blob/main/src/A.java"));
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.FILE, "o", "r", "main", "src/A.java", 0, 42), p("https://github.com/o/r/blob/main/src/A.java#L42"));
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.FILE, "o", "r", "main", "a b/c.txt", 0, 7), p("https://github.com/o/r/blob/main/a%20b/c.txt#L7-L9"));
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.DIR, "o", "r", "dev", "app/src", 0, 0), p("https://github.com/o/r/tree/dev/app/src"));
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.DIR, "o", "r", "dev", "", 0, 0), p("https://github.com/o/r/tree/dev"));
    }

    @Test
    public void issuePullRun() {
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.ISSUE, "o", "r", "", "", 12, 0), p("https://github.com/o/r/issues/12"));
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.ISSUE, "o", "r", "", "", 12, 0), p("https://github.com/o/r/issues/12#issuecomment-5"));
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.PULL, "o", "r", "", "", 3, 0), p("https://github.com/o/r/pull/3/files"));
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.RUN, "o", "r", "", "", 987654321L, 0), p("https://github.com/o/r/actions/runs/987654321/job/5"));
    }

    @Test
    public void listPagesFallBackToTheRepo() {
        assertEquals(DeepLinkParser.REPO, p("https://github.com/o/r/issues").kind);
        assertEquals(DeepLinkParser.REPO, p("https://github.com/o/r/pulls").kind);
        assertEquals(DeepLinkParser.REPO, p("https://github.com/o/r/actions").kind);
        assertEquals(DeepLinkParser.REPO, p("https://github.com/o/r/releases").kind);
        assertEquals(DeepLinkParser.REPO, p("https://github.com/o/r/issues/new").kind);
        assertEquals(DeepLinkParser.REPO, p("https://github.com/o/r/wiki").kind);
    }

    @Test
    public void release() {
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.RELEASE, "o", "r", "v1.2.0", "", 0, 0), p("https://github.com/o/r/releases/tag/v1.2.0"));
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.RELEASE, "o", "r", "rel/1.0", "", 0, 0), p("https://github.com/o/r/releases/tag/rel/1.0"));
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.RELEASE, "o", "r", "v 1", "", 0, 0), p("https://github.com/o/r/releases/tag/v%201"));
    }

    @Test
    public void user() {
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.USER, "octocat", "", "", "", 0, 0), p("https://github.com/octocat"));
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.USER, "acme", "", "", "", 0, 0), p("https://github.com/orgs/acme"));
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.USER, "acme", "", "", "", 0, 0), p("https://github.com/users/acme"));
    }

    @Test
    public void reservedAndSiteAreasAreNotUsers() {
        assertNull(p("https://github.com/settings"));
        assertNull(p("https://github.com/settings/profile"));
        assertNull(p("https://github.com/notifications"));
        assertNull(p("https://github.com/login"));
        assertNull(p("https://github.com/marketplace/foo"));
        assertNull(p("https://github.com/"));
        assertNull(p("https://github.com"));
    }

    @Test
    public void hostsAndSchemesAreStrict() {
        assertNull(p("http://github.com/o/r"));
        assertNull(p("https://evil.com/o/r"));
        assertNull(p("https://github.com.evil.com/o/r"));
        assertNull(p("https://evilgithub.com/o/r"));
        assertNull(p("https://user@github.com/o/r"));
        assertNull(p("https://github.com:8443/o/r"));
        assertNull(p("https://gist.github.com/o/abc"));
        assertNull(p("javascript:alert(1)"));
        assertNull(p(null));
        assertNull(p(""));
        assertTrue(DeepLinkParser.isHost("GitHub.com"));
        assertFalse(DeepLinkParser.isHost("api.github.com"));
    }

    @Test
    public void malformedPathsAreRejected() {
        assertNull(p("https://github.com/o/../r"));
        assertNull(p("https://github.com/o/r/blob/main/%2e%2e/x"));
        assertNull(p("https://github.com/o/r/blob/main/a%2Fb"));
        assertNull(p("https://github.com/o/r/blob/main/%zz"));
        assertNull(p("https://github.com/o/r/blob/main/%"));
        assertNull(p("https://github.com/-bad-/r".replace("-bad-", "bad name")));
        assertNull(p("https://github.com/o/r%20x"));
    }

    @Test
    public void numbersMustBePositiveDigits() {
        assertEquals(DeepLinkParser.REPO, p("https://github.com/o/r/issues/abc").kind);
        assertEquals(DeepLinkParser.REPO, p("https://github.com/o/r/issues/0").kind);
        assertEquals(DeepLinkParser.REPO, p("https://github.com/o/r/pull/-3").kind);
        assertEquals(DeepLinkParser.REPO, p("https://github.com/o/r/actions/runs/x").kind);
    }

    @Test
    public void notificationSubjectApiUrls() {
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.ISSUE, "o", "r", "", "", 4, 0), DeepLinkParser.parseApi("https://api.github.com/repos/o/r/issues/4"));
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.PULL, "o", "r", "", "", 9, 0), DeepLinkParser.parseApi("https://api.github.com/repos/o/r/pulls/9"));
        assertEquals(new DeepLinkParser.Target(DeepLinkParser.RELEASE, "o", "r", "", "", 77, 0), DeepLinkParser.parseApi("https://api.github.com/repos/o/r/releases/77"));
        assertEquals(DeepLinkParser.REPO, DeepLinkParser.parseApi("https://api.github.com/repos/o/r/commits/abc").kind);
        assertEquals(DeepLinkParser.REPO, DeepLinkParser.parseApi("https://api.github.com/repos/o/r").kind);
        assertNull(DeepLinkParser.parseApi("https://api.github.com/user"));
        assertNull(DeepLinkParser.parseApi("https://evil.com/repos/o/r/issues/4"));
        assertNull(DeepLinkParser.parseApi("http://api.github.com/repos/o/r/issues/4"));
        assertNull(DeepLinkParser.parseApi(null));
    }
}
