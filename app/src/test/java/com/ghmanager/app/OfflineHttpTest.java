package com.ghmanager.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

public class OfflineHttpTest {

    private static JSONObject gql(String q) throws Exception {
        return new JSONObject().put("query", q);
    }

    @Test
    public void plainGetOnApiPathsIsCacheable() {
        assertTrue(OfflineHttp.cacheable("GET", "/user", null));
        assertTrue(OfflineHttp.cacheable("GET", "/user/orgs", null));
        assertTrue(OfflineHttp.cacheable("GET", "/users/octocat/followers?per_page=50&page=1", null));
        assertTrue(OfflineHttp.cacheable("GET", "/orgs/acme/teams?per_page=50", null));
        assertTrue(OfflineHttp.cacheable("GET", "/repos/a/b/issues?state=open", null));
        assertTrue(OfflineHttp.cacheable("GET", "/notifications?all=false", null));
        assertTrue(OfflineHttp.cacheable("GET", "/gists", null));
    }

    @Test
    public void sensitiveOrHeavyPathsAreNeverCached() {
        assertFalse(OfflineHttp.cacheable("GET", "/repos/a/b/actions/runs/1/logs", null));
        assertFalse(OfflineHttp.cacheable("GET", "/repos/a/b/zipball/main", null));
        assertFalse(OfflineHttp.cacheable("GET", "/repos/a/b/tarball/main", null));
        assertFalse(OfflineHttp.cacheable("GET", "/repos/a/b/actions/artifacts/9/zip", null));
        assertFalse(OfflineHttp.cacheable("GET", "/repos/a/b/actions/secrets", null));
        assertFalse(OfflineHttp.cacheable("GET", "/orgs/acme/personal-access-tokens", null));
    }

    @Test
    public void queryStringDoesNotHideASensitivePath() {
        assertFalse(OfflineHttp.cacheable("GET", "/repos/a/b/actions/secrets?per_page=100", null));
        assertTrue(OfflineHttp.cacheable("GET", "/repos/a/b/issues?q=logs", null));
    }

    @Test
    public void unknownRootsAreNotCached() {
        assertFalse(OfflineHttp.cacheable("GET", "/graphql", null));
        assertFalse(OfflineHttp.cacheable("GET", "/search/code?q=x", null));
        assertFalse(OfflineHttp.cacheable("GET", "/rate_limit", null));
        assertFalse(OfflineHttp.cacheable("GET", "/userx", null));
    }

    @Test
    public void writesAreNeverCached() {
        assertFalse(OfflineHttp.cacheable("POST", "/repos/a/b/issues", new JSONObject()));
        assertFalse(OfflineHttp.cacheable("PUT", "/user/starred/a/b", null));
        assertFalse(OfflineHttp.cacheable("PATCH", "/repos/a/b", null));
        assertFalse(OfflineHttp.cacheable("DELETE", "/user/following/x", null));
    }

    @Test
    public void graphqlQueriesAreCachedButMutationsAreNot() throws Exception {
        assertTrue(OfflineHttp.cacheable("POST", "/graphql", gql("query($l:String!){user(login:$l){id}}")));
        assertTrue(OfflineHttp.cacheable("POST", "/graphql", gql("  query{viewer{login}}")));
        assertTrue(OfflineHttp.cacheable("POST", "/graphql", gql("{viewer{login}}")));
        assertFalse(OfflineHttp.cacheable("POST", "/graphql", gql("mutation($i:ID!){deleteUserList(input:{listId:$i}){clientMutationId}}")));
        assertFalse(OfflineHttp.cacheable("POST", "/graphql", new JSONObject()));
        assertFalse(OfflineHttp.cacheable("POST", "/graphql", null));
    }

    @Test
    public void offlineIsDetectedFromNetworkFailures() {
        assertTrue(OfflineHttp.isOffline(new IOException("No internet connection")));
        assertTrue(OfflineHttp.isOffline(new UnknownHostException("api.github.com")));
        assertTrue(OfflineHttp.isOffline(new SocketTimeoutException("timeout")));
        assertTrue(OfflineHttp.isOffline(new ConnectException("refused")));
        assertTrue(OfflineHttp.isOffline(new NoRouteToHostException("no route")));
    }

    @Test
    public void localProblemsAreNotOffline() {
        assertFalse(OfflineHttp.isOffline(new IOException("Blocked host")));
        assertFalse(OfflineHttp.isOffline(new IOException("Blocked non-HTTPS URL")));
        assertFalse(OfflineHttp.isOffline(new IOException("Response too large")));
        assertFalse(OfflineHttp.isOffline(new IOException("Interrupted")));
        assertFalse(OfflineHttp.isOffline(new IOException("Connection reset")));
        assertFalse(OfflineHttp.isOffline(new SocketException("Broken pipe")));
        assertFalse(OfflineHttp.isOffline(new IOException()));
    }

    @Test
    public void blockedMessageWinsOverTheExceptionType() {
        assertFalse(OfflineHttp.isOffline(new UnknownHostException("Blocked host")));
    }

    @Test
    public void cacheKeyIsStableAndSeparatesAccountsMethodsAndBodies() throws Exception {
        String a = OfflineHttp.key("alice", "GET", "/user", null);
        assertEquals(a, OfflineHttp.key("alice", "GET", "/user", null));
        assertNotEquals(a, OfflineHttp.key("bob", "GET", "/user", null));
        assertNotEquals(a, OfflineHttp.key("alice", "GET", "/user/orgs", null));
        String q1 = OfflineHttp.key("alice", "POST", "/graphql", gql("query{a}"));
        String q2 = OfflineHttp.key("alice", "POST", "/graphql", gql("query{b}"));
        assertNotEquals(q1, q2);
        assertEquals(a, OfflineHttp.key("alice", "GET", "/user", gql("ignored for GET")));
    }
}
