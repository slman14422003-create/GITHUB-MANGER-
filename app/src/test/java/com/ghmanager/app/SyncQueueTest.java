package com.ghmanager.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SyncQueueTest {

    @Test
    public void issuesAndCommentsCanBeCreatedOffline() {
        assertTrue(SyncQueue.queueable("POST", "/repos/a/b/issues"));
        assertTrue(SyncQueue.queueable("POST", "/repos/a/b/issues/12/comments"));
    }

    @Test
    public void issueAndThreadEditsAreQueueable() {
        assertTrue(SyncQueue.queueable("PATCH", "/repos/a/b/issues/12"));
        assertTrue(SyncQueue.queueable("PATCH", "/notifications/threads/987"));
        assertTrue(SyncQueue.queueable("PUT", "/notifications/threads/987/subscription"));
        assertTrue(SyncQueue.queueable("DELETE", "/notifications/threads/987/subscription"));
        assertTrue(SyncQueue.queueable("PUT", "/notifications"));
    }

    @Test
    public void starsAndFollowsAreQueueable() {
        assertTrue(SyncQueue.queueable("PUT", "/user/starred/a/b"));
        assertTrue(SyncQueue.queueable("DELETE", "/user/starred/a/b"));
        assertTrue(SyncQueue.queueable("PUT", "/user/following/octocat"));
        assertTrue(SyncQueue.queueable("DELETE", "/user/following/octocat"));
    }

    @Test
    public void queryStringIsIgnored() {
        assertTrue(SyncQueue.queueable("POST", "/repos/a/b/issues?x=1"));
        assertTrue(SyncQueue.queueable("PUT", "/notifications?all=true"));
    }

    @Test
    public void dangerousOperationsAreNeverQueued() {
        assertFalse(SyncQueue.queueable("DELETE", "/repos/a/b"));
        assertFalse(SyncQueue.queueable("PUT", "/repos/a/b/pulls/3/merge"));
        assertFalse(SyncQueue.queueable("DELETE", "/repos/a/b/issues/12"));
        assertFalse(SyncQueue.queueable("POST", "/repos/a/b/pulls"));
        assertFalse(SyncQueue.queueable("PATCH", "/repos/a/b"));
        assertFalse(SyncQueue.queueable("PUT", "/repos/a/b/collaborators/x"));
        assertFalse(SyncQueue.queueable("POST", "/graphql"));
        assertFalse(SyncQueue.queueable("PUT", "/repos/a/b/contents/x.txt"));
    }

    @Test
    public void shapeMustMatchExactly() {
        assertFalse(SyncQueue.queueable("POST", "/repos/a/b/issues/12"));
        assertFalse(SyncQueue.queueable("POST", "/repos/a/b/issues/x/comments"));
        assertFalse(SyncQueue.queueable("PATCH", "/repos/a/b/issues/12/comments"));
        assertFalse(SyncQueue.queueable("PUT", "/user/starred/a"));
        assertFalse(SyncQueue.queueable("PUT", "/user/following/a/b"));
        assertFalse(SyncQueue.queueable("PUT", "/notifications/threads"));
        assertFalse(SyncQueue.queueable("POST", "/repos/a/b/issues/"));
    }

    @Test
    public void readsAndUnknownVerbsAreNotQueued() {
        assertFalse(SyncQueue.queueable("GET", "/repos/a/b/issues"));
        assertFalse(SyncQueue.queueable("HEAD", "/user/starred/a/b"));
        assertFalse(SyncQueue.queueable("OPTIONS", "/notifications"));
    }

    @Test
    public void describeDropsTheReposPrefixAndQuery() {
        assertEquals("POST a/b/issues", SyncQueue.describe("POST", "/repos/a/b/issues?x=1"));
        assertEquals("PUT /user/starred/a/b", SyncQueue.describe("PUT", "/user/starred/a/b"));
    }
}
