package com.ghmanager.app;

import com.ghmanager.app.GitHubApi.ApiException;

import org.json.JSONArray;
import org.json.JSONObject;

import static com.ghmanager.app.ApiCore.repo;
import static com.ghmanager.app.ApiCore.seg;

final class ExtApi extends ApiPart {
    ExtApi(ApiCore core) {
        super(core);
    }

    JSONObject getOrg(String org) throws Exception {
        return obj("/orgs/" + seg(org));
    }

    JSONArray orgMembers(String org, String role, int page) throws Exception {
        return arr("/orgs/" + seg(org) + "/members?role=" + ApiCore.qe(role) + "&per_page=50&page=" + page);
    }

    String orgRole(String org, String user) throws Exception {
        try {
            return obj("/orgs/" + seg(org) + "/memberships/" + seg(user)).optString("role");
        } catch (ApiException e) {
            if (e.code == 404) return "";
            throw e;
        }
    }

    void setOrgRole(String org, String user, String role) throws Exception {
        JSONObject b = new JSONObject();
        b.put("role", role);
        request("PUT", "/orgs/" + seg(org) + "/memberships/" + seg(user), b);
    }

    void removeOrgMember(String org, String user) throws Exception {
        request("DELETE", "/orgs/" + seg(org) + "/members/" + seg(user), null);
    }

    JSONArray orgRoles(String org) throws Exception {
        try {
            JSONObject o = obj("/orgs/" + seg(org) + "/organization-roles");
            JSONArray a = o.optJSONArray("roles");
            return a == null ? new JSONArray() : a;
        } catch (ApiException e) {
            if (e.code == 404 || e.code == 403) return new JSONArray();
            throw e;
        }
    }

    JSONArray orgTeams(String org, int page) throws Exception {
        return arr("/orgs/" + seg(org) + "/teams?per_page=50&page=" + page);
    }

    JSONObject createTeam(String org, String name, String desc, String privacy) throws Exception {
        JSONObject b = new JSONObject();
        b.put("name", name);
        if (desc != null && !desc.isEmpty()) b.put("description", desc);
        b.put("privacy", privacy);
        return new JSONObject(request("POST", "/orgs/" + seg(org) + "/teams", b));
    }

    void updateTeam(String org, String slug, String name, String desc, String privacy) throws Exception {
        JSONObject b = new JSONObject();
        b.put("name", name);
        b.put("description", desc == null ? "" : desc);
        b.put("privacy", privacy);
        request("PATCH", "/orgs/" + seg(org) + "/teams/" + seg(slug), b);
    }

    void deleteTeam(String org, String slug) throws Exception {
        request("DELETE", "/orgs/" + seg(org) + "/teams/" + seg(slug), null);
    }

    JSONArray teamMembers(String org, String slug) throws Exception {
        return arr("/orgs/" + seg(org) + "/teams/" + seg(slug) + "/members?per_page=100");
    }

    void addTeamMember(String org, String slug, String user, String role) throws Exception {
        JSONObject b = new JSONObject();
        b.put("role", role);
        request("PUT", "/orgs/" + seg(org) + "/teams/" + seg(slug) + "/memberships/" + seg(user), b);
    }

    void removeTeamMember(String org, String slug, String user) throws Exception {
        request("DELETE", "/orgs/" + seg(org) + "/teams/" + seg(slug) + "/memberships/" + seg(user), null);
    }

    JSONArray teamRepos(String org, String slug) throws Exception {
        return arr("/orgs/" + seg(org) + "/teams/" + seg(slug) + "/repos?per_page=100");
    }

    void setTeamRepo(String org, String slug, String owner, String repoName, String permission) throws Exception {
        JSONObject b = new JSONObject();
        b.put("permission", permission);
        request("PUT", "/orgs/" + seg(org) + "/teams/" + seg(slug) + "/repos/" + seg(owner) + "/" + seg(repoName), b);
    }

    void removeTeamRepo(String org, String slug, String owner, String repoName) throws Exception {
        request("DELETE", "/orgs/" + seg(org) + "/teams/" + seg(slug) + "/repos/" + seg(owner) + "/" + seg(repoName), null);
    }

    JSONArray orgInvitations(String org) throws Exception {
        return arr("/orgs/" + seg(org) + "/invitations?per_page=100");
    }

    void cancelInvitation(String org, long id) throws Exception {
        request("DELETE", "/orgs/" + seg(org) + "/invitations/" + id, null);
    }

    void invite(String org, String loginOrEmail, String role) throws Exception {
        JSONObject b = new JSONObject();
        if (loginOrEmail.contains("@")) {
            b.put("email", loginOrEmail);
        } else {
            b.put("invitee_id", getUser(loginOrEmail).optLong("id"));
        }
        b.put("role", role);
        request("POST", "/orgs/" + seg(org) + "/invitations", b);
    }

    JSONArray orgRepos(String org, String type, int page) throws Exception {
        return arr("/orgs/" + seg(org) + "/repos?type=" + ApiCore.qe(type) + "&sort=pushed&per_page=50&page=" + page);
    }

    JSONObject getUser(String login) throws Exception {
        return obj("/users/" + seg(login));
    }

    JSONArray followers(String login, int page) throws Exception {
        return arr("/users/" + seg(login) + "/followers?per_page=50&page=" + page);
    }

    JSONArray following(String login, int page) throws Exception {
        return arr("/users/" + seg(login) + "/following?per_page=50&page=" + page);
    }

    boolean isFollowing(String login) throws Exception {
        try {
            request("GET", "/user/following/" + seg(login), null);
            return true;
        } catch (ApiException e) {
            if (e.code == 404) return false;
            throw e;
        }
    }

    void follow(String login) throws Exception {
        request("PUT", "/user/following/" + seg(login), null);
    }

    void unfollow(String login) throws Exception {
        request("DELETE", "/user/following/" + seg(login), null);
    }

    JSONArray publicEvents(String login) throws Exception {
        return arr("/users/" + seg(login) + "/events/public?per_page=30");
    }

    JSONObject profileGraph(String login) throws Exception {
        String q = "query($l:String!){user(login:$l){pinnedItems(first:6,types:REPOSITORY){nodes{... on Repository{"
                + "name nameWithOwner description stargazerCount isPrivate primaryLanguage{name} owner{login}}}}"
                + "contributionsCollection{totalCommitContributions totalIssueContributions totalPullRequestContributions "
                + "totalPullRequestReviewContributions contributionCalendar{totalContributions}}}}";
        JSONObject v = new JSONObject();
        v.put("l", login);
        JSONObject u = gql(q, v).optJSONObject("user");
        return u == null ? new JSONObject() : u;
    }

    JSONArray gpgKeys() throws Exception {
        return arr("/user/gpg_keys?per_page=100");
    }

    void addGpgKey(String name, String armored) throws Exception {
        JSONObject b = new JSONObject();
        if (name != null && !name.isEmpty()) b.put("name", name);
        b.put("armored_public_key", armored);
        request("POST", "/user/gpg_keys", b);
    }

    void deleteGpgKey(long id) throws Exception {
        request("DELETE", "/user/gpg_keys/" + id, null);
    }

    JSONArray signingKeys() throws Exception {
        return arr("/user/ssh_signing_keys?per_page=100");
    }

    void addSigningKey(String title, String key) throws Exception {
        JSONObject b = new JSONObject();
        b.put("title", title);
        b.put("key", key);
        request("POST", "/user/ssh_signing_keys", b);
    }

    void deleteSigningKey(long id) throws Exception {
        request("DELETE", "/user/ssh_signing_keys/" + id, null);
    }

    boolean requiresSignatures(String o, String r, String branch) throws Exception {
        try {
            return obj(repo(o, r) + "/branches/" + seg(branch) + "/protection/required_signatures").optBoolean("enabled");
        } catch (ApiException e) {
            if (e.code == 404) return false;
            throw e;
        }
    }

    void setRequireSignatures(String o, String r, String branch, boolean on) throws Exception {
        request(on ? "POST" : "DELETE", repo(o, r) + "/branches/" + seg(branch) + "/protection/required_signatures", null);
    }

    JSONArray recentCommits(String o, String r, String branch) throws Exception {
        return arr(repo(o, r) + "/commits?sha=" + ApiCore.qe(branch) + "&per_page=15");
    }

    JSONArray starLists() throws Exception {
        String q = "query{viewer{lists(first:50){nodes{id name description isPrivate items(first:1){totalCount}}}}}";
        JSONObject v = gql(q, null).optJSONObject("viewer");
        JSONObject l = v == null ? null : v.optJSONObject("lists");
        JSONArray n = l == null ? null : l.optJSONArray("nodes");
        return n == null ? new JSONArray() : n;
    }

    JSONArray starListItems(String id) throws Exception {
        String q = "query($id:ID!){node(id:$id){... on UserList{items(first:100){nodes{... on Repository{"
                + "name nameWithOwner description stargazerCount isPrivate owner{login}}}}}}}";
        JSONObject v = new JSONObject();
        v.put("id", id);
        JSONObject n = gql(q, v).optJSONObject("node");
        JSONObject it = n == null ? null : n.optJSONObject("items");
        JSONArray a = it == null ? null : it.optJSONArray("nodes");
        return a == null ? new JSONArray() : a;
    }

    void createStarList(String name, String desc, boolean priv) throws Exception {
        String q = "mutation($n:String!,$d:String,$p:Boolean){createUserList(input:{name:$n,description:$d,isPrivate:$p})"
                + "{list{id}}}";
        JSONObject v = new JSONObject();
        v.put("n", name);
        v.put("d", desc == null ? "" : desc);
        v.put("p", priv);
        gql(q, v);
    }

    void updateStarList(String id, String name, String desc, boolean priv) throws Exception {
        String q = "mutation($id:ID!,$n:String!,$d:String,$p:Boolean){updateUserList(input:{listId:$id,name:$n,"
                + "description:$d,isPrivate:$p}){list{id}}}";
        JSONObject v = new JSONObject();
        v.put("id", id);
        v.put("n", name);
        v.put("d", desc == null ? "" : desc);
        v.put("p", priv);
        gql(q, v);
    }

    void deleteStarList(String id) throws Exception {
        JSONObject v = new JSONObject();
        v.put("id", id);
        gql("mutation($id:ID!){deleteUserList(input:{listId:$id}){clientMutationId}}", v);
    }

    JSONObject repoListMembership(String o, String r) throws Exception {
        String q = "query($o:String!,$n:String!){repository(owner:$o,name:$n){id viewerHasStarred}"
                + "viewer{lists(first:50){nodes{id name items(first:100){nodes{... on Repository{id}}}}}}}";
        JSONObject v = new JSONObject();
        v.put("o", o);
        v.put("n", r);
        return gql(q, v);
    }

    void setRepoLists(String repoNodeId, JSONArray listIds) throws Exception {
        String q = "mutation($i:ID!,$l:[ID!]!){updateUserListsForItem(input:{itemId:$i,listIds:$l}){clientMutationId}}";
        JSONObject v = new JSONObject();
        v.put("i", repoNodeId);
        v.put("l", listIds);
        gql(q, v);
    }

    void muteThread(String id, boolean mute) throws Exception {
        if (mute) {
            JSONObject b = new JSONObject();
            b.put("ignored", true);
            request("PUT", "/notifications/threads/" + seg(id) + "/subscription", b);
        } else {
            request("DELETE", "/notifications/threads/" + seg(id) + "/subscription", null);
        }
    }

    void markRepoRead(String o, String r) throws Exception {
        request("PUT", repo(o, r) + "/notifications", new JSONObject());
    }

    boolean markReadBySubject(String subjectApiUrl) throws Exception {
        JSONArray a = arr("/notifications?all=false&per_page=50");
        for (int i = 0; i < a.length(); i++) {
            JSONObject n = a.getJSONObject(i);
            JSONObject s = n.optJSONObject("subject");
            if (s != null && subjectApiUrl.equals(s.optString("url"))) {
                request("PATCH", "/notifications/threads/" + seg(n.optString("id")), null);
                return true;
            }
        }
        return false;
    }

    JSONObject releaseByTag(String o, String r, String tag) throws Exception {
        return obj(repo(o, r) + "/releases/tags/" + seg(tag));
    }

    JSONObject latestRelease(String o, String r) throws Exception {
        return optObj(repo(o, r) + "/releases/latest");
    }

    JSONObject latestRun(String o, String r) throws Exception {
        JSONObject res = obj(repo(o, r) + "/actions/runs?per_page=1");
        JSONArray a = res.optJSONArray("workflow_runs");
        return a == null || a.length() == 0 ? null : a.optJSONObject(0);
    }

    JSONObject createGist(String filename, String content, boolean pub, String desc) throws Exception {
        JSONObject f = new JSONObject();
        f.put("content", content);
        JSONObject files = new JSONObject();
        files.put(filename, f);
        JSONObject b = new JSONObject();
        b.put("public", pub);
        b.put("description", desc == null ? "" : desc);
        b.put("files", files);
        return new JSONObject(request("POST", "/gists", b));
    }

    JSONObject putFile(String o, String r, String branch, String path, byte[] data, String message) throws Exception {
        JSONObject b = new JSONObject();
        b.put("message", message);
        b.put("content", android.util.Base64.encodeToString(data, android.util.Base64.NO_WRAP));
        if (branch != null && !branch.isEmpty()) b.put("branch", branch);
        JSONObject existing = optObj(repo(o, r) + "/contents/" + ApiCore.enc(path)
                + (branch == null || branch.isEmpty() ? "" : "?ref=" + ApiCore.qe(branch)));
        if (existing != null && existing.has("sha")) b.put("sha", existing.optString("sha"));
        return new JSONObject(request("PUT", repo(o, r) + "/contents/" + ApiCore.enc(path), b));
    }
}
