package com.ghmanager.app;

import com.ghmanager.app.GitHubApi.ApiException;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

import static com.ghmanager.app.ApiCore.*;

/** Pull requests, issues, rulesets, Actions, alerts, gists, discussions, projects, pages and webhooks. */
final class FeatureApi extends ApiPart {
    FeatureApi(ApiCore core) {
        super(core);
    }

    private static JSONObject json(String s) throws Exception {
        return s == null || s.trim().isEmpty() ? new JSONObject() : new JSONObject(s);
    }

    private static JSONArray strings(List<String> l) {
        JSONArray a = new JSONArray();
        if (l != null) for (String s : l) a.put(s);
        return a;
    }

    // ------------------------------------------------------------------ pull requests

    public JSONArray listPulls(String o, String r, String state, int page, int per) throws Exception {
        return arr(repo(o, r) + "/pulls?state=" + qe(state) + "&per_page=" + per + "&page=" + page);
    }

    /** Issue search restricted to pull requests of this repository. */
    public JSONArray searchPulls(String o, String r, String qualifiers, int page, int per) throws Exception {
        String q = "repo:" + o + "/" + r + " is:pr " + qualifiers;
        return obj("/search/issues?q=" + qe(q.trim()) + "&sort=updated&order=desc&per_page=" + per + "&page=" + page)
                .optJSONArray("items");
    }

    public JSONArray checkRuns(String o, String r, String sha) throws Exception {
        JSONObject j = obj(repo(o, r) + "/commits/" + seg(sha) + "/check-runs?per_page=100");
        JSONArray a = j.optJSONArray("check_runs");
        return a == null ? new JSONArray() : a;
    }

    public JSONObject combinedStatus(String o, String r, String sha) throws Exception {
        return obj(repo(o, r) + "/commits/" + seg(sha) + "/status?per_page=100");
    }

    public void requestReviewers(String o, String r, long n, List<String> users, List<String> teams) throws Exception {
        JSONObject b = new JSONObject();
        b.put("reviewers", strings(users));
        if (teams != null && !teams.isEmpty()) b.put("team_reviewers", strings(teams));
        request("POST", repo(o, r) + "/pulls/" + n + "/requested_reviewers", b);
    }

    public void removeReviewers(String o, String r, long n, List<String> users) throws Exception {
        JSONObject b = new JSONObject();
        b.put("reviewers", strings(users));
        request("POST", repo(o, r) + "/pulls/" + n + "/requested_reviewers/remove", b);
    }

    public void updatePullBranch(String o, String r, long n) throws Exception {
        request("PUT", repo(o, r) + "/pulls/" + n + "/update-branch", new JSONObject());
    }

    public void setPullState(String o, String r, long n, boolean open) throws Exception {
        JSONObject b = new JSONObject();
        b.put("state", open ? "open" : "closed");
        request("PATCH", repo(o, r) + "/pulls/" + n, b);
    }

    public void setDraft(String nodeId, boolean draft) throws Exception {
        String m = draft
                ? "mutation($id:ID!){convertPullRequestToDraft(input:{pullRequestId:$id}){pullRequest{id}}}"
                : "mutation($id:ID!){markPullRequestReadyForReview(input:{pullRequestId:$id}){pullRequest{id}}}";
        gql(m, new JSONObject().put("id", nodeId));
    }

    public void enableAutoMerge(String nodeId, String method) throws Exception {
        String m = "mutation($id:ID!,$m:PullRequestMergeMethod!){enablePullRequestAutoMerge(input:{pullRequestId:$id,"
                + "mergeMethod:$m}){pullRequest{id}}}";
        gql(m, new JSONObject().put("id", nodeId).put("m", method.toUpperCase(java.util.Locale.ROOT)));
    }

    public void disableAutoMerge(String nodeId) throws Exception {
        String m = "mutation($id:ID!){disablePullRequestAutoMerge(input:{pullRequestId:$id}){pullRequest{id}}}";
        gql(m, new JSONObject().put("id", nodeId));
    }

    public JSONArray reviewThreads(String o, String r, long n) throws Exception {
        String q = "query($o:String!,$r:String!,$n:Int!){repository(owner:$o,name:$r){pullRequest(number:$n){"
                + "reviewThreads(first:60){nodes{id isResolved isOutdated path line originalLine "
                + "comments(first:30){nodes{id body createdAt author{login}}}}}}}}";
        JSONObject d = gql(q, new JSONObject().put("o", o).put("r", r).put("n", n));
        JSONObject rep = d.optJSONObject("repository");
        JSONObject pr = rep == null ? null : rep.optJSONObject("pullRequest");
        JSONObject th = pr == null ? null : pr.optJSONObject("reviewThreads");
        JSONArray nodes = th == null ? null : th.optJSONArray("nodes");
        return nodes == null ? new JSONArray() : nodes;
    }

    public void resolveThread(String threadId, boolean resolve) throws Exception {
        String m = resolve
                ? "mutation($id:ID!){resolveReviewThread(input:{threadId:$id}){thread{id}}}"
                : "mutation($id:ID!){unresolveReviewThread(input:{threadId:$id}){thread{id}}}";
        gql(m, new JSONObject().put("id", threadId));
    }

    public void replyThread(String threadId, String body) throws Exception {
        String m = "mutation($id:ID!,$b:String!){addPullRequestReviewThreadReply(input:{pullRequestReviewThreadId:$id,"
                + "body:$b}){comment{id}}}";
        gql(m, new JSONObject().put("id", threadId).put("b", body));
    }

    public JSONArray listReviewRequests(String o, String r, long n) throws Exception {
        JSONObject j = obj(repo(o, r) + "/pulls/" + n + "/requested_reviewers");
        JSONArray a = j.optJSONArray("users");
        return a == null ? new JSONArray() : a;
    }

    // ------------------------------------------------------------------ issues

    public JSONArray listLabels(String o, String r) throws Exception {
        return arr(repo(o, r) + "/labels?per_page=100");
    }

    public void createLabel(String o, String r, String name, String color, String desc) throws Exception {
        JSONObject b = new JSONObject().put("name", name).put("color", color.replace("#", ""));
        if (desc != null) b.put("description", desc);
        request("POST", repo(o, r) + "/labels", b);
    }

    public void updateLabel(String o, String r, String old, String name, String color, String desc) throws Exception {
        JSONObject b = new JSONObject().put("new_name", name).put("color", color.replace("#", ""));
        if (desc != null) b.put("description", desc);
        request("PATCH", repo(o, r) + "/labels/" + seg(old), b);
    }

    public void deleteLabel(String o, String r, String name) throws Exception {
        request("DELETE", repo(o, r) + "/labels/" + seg(name), null);
    }

    public void setIssueLabels(String o, String r, long n, List<String> labels) throws Exception {
        request("PUT", repo(o, r) + "/issues/" + n + "/labels", new JSONObject().put("labels", strings(labels)));
    }

    public JSONArray assignees(String o, String r) throws Exception {
        return arr(repo(o, r) + "/assignees?per_page=100");
    }

    public void patchIssue(String o, String r, long n, JSONObject patch) throws Exception {
        request("PATCH", repo(o, r) + "/issues/" + n, patch);
    }

    public JSONArray listMilestones(String o, String r, String state) throws Exception {
        return arr(repo(o, r) + "/milestones?state=" + qe(state) + "&per_page=100");
    }

    public void createMilestone(String o, String r, String title, String desc, String due) throws Exception {
        JSONObject b = new JSONObject().put("title", title);
        if (desc != null && !desc.isEmpty()) b.put("description", desc);
        if (due != null && !due.isEmpty()) b.put("due_on", due);
        request("POST", repo(o, r) + "/milestones", b);
    }

    public void updateMilestone(String o, String r, long number, JSONObject patch) throws Exception {
        request("PATCH", repo(o, r) + "/milestones/" + number, patch);
    }

    public void deleteMilestone(String o, String r, long number) throws Exception {
        request("DELETE", repo(o, r) + "/milestones/" + number, null);
    }

    public void lockIssue(String o, String r, long n, boolean lock, String reason) throws Exception {
        if (lock) {
            JSONObject b = new JSONObject();
            if (reason != null && !reason.isEmpty()) b.put("lock_reason", reason);
            request("PUT", repo(o, r) + "/issues/" + n + "/lock", b);
        } else {
            request("DELETE", repo(o, r) + "/issues/" + n + "/lock", null);
        }
    }

    public JSONArray issueReactions(String o, String r, long n) throws Exception {
        return arr(repo(o, r) + "/issues/" + n + "/reactions?per_page=100");
    }

    public void addIssueReaction(String o, String r, long n, String content) throws Exception {
        request("POST", repo(o, r) + "/issues/" + n + "/reactions", new JSONObject().put("content", content));
    }

    public JSONArray timeline(String o, String r, long n) throws Exception {
        return arr(repo(o, r) + "/issues/" + n + "/timeline?per_page=100");
    }

    public void setSubscription(String nodeId, boolean subscribed) throws Exception {
        String m = "mutation($id:ID!,$s:SubscriptionState!){updateSubscription(input:{subscribableId:$id,state:$s})"
                + "{subscribable{id}}}";
        gql(m, new JSONObject().put("id", nodeId).put("s", subscribed ? "SUBSCRIBED" : "UNSUBSCRIBED"));
    }

    public boolean isSubscribed(String nodeId) throws Exception {
        String q = "query($id:ID!){node(id:$id){... on Issue{viewerSubscription} ... on PullRequest{viewerSubscription}}}";
        JSONObject d = gql(q, new JSONObject().put("id", nodeId));
        JSONObject n = d.optJSONObject("node");
        return n != null && "SUBSCRIBED".equals(n.optString("viewerSubscription"));
    }

    public void transferIssue(String o0, String r0, long n0, String issueNodeId, String targetOwner, String targetRepo) throws Exception {
        String rid = obj(repo(targetOwner, targetRepo)).optString("node_id");
        String m = "mutation($i:ID!,$r:ID!){transferIssue(input:{issueId:$i,repositoryId:$r}){issue{id}}}";
        gql(m, new JSONObject().put("i", issueNodeId).put("r", rid));
    }

    // ------------------------------------------------------------------ files

    public JSONArray blame(String o, String r, String ref, String path) throws Exception {
        String q = "query($o:String!,$r:String!,$e:String!,$p:String!){repository(owner:$o,name:$r){object(expression:$e)"
                + "{... on Commit{blame(path:$p){ranges{startingLine endingLine age commit{oid abbreviatedOid "
                + "messageHeadline committedDate author{name user{login}}}}}}}}}";
        JSONObject d = gql(q, new JSONObject().put("o", o).put("r", r).put("e", ref).put("p", path));
        JSONObject rep = d.optJSONObject("repository");
        JSONObject ob = rep == null ? null : rep.optJSONObject("object");
        JSONObject bl = ob == null ? null : ob.optJSONObject("blame");
        JSONArray ranges = bl == null ? null : bl.optJSONArray("ranges");
        return ranges == null ? new JSONArray() : ranges;
    }

    // ------------------------------------------------------------------ repository administration

    public JSONArray rulesets(String o, String r) throws Exception {
        return arr(repo(o, r) + "/rulesets?includes_parents=true&per_page=100");
    }

    public JSONObject ruleset(String o, String r, long id) throws Exception {
        return obj(repo(o, r) + "/rulesets/" + id);
    }

    public JSONObject createRuleset(String o, String r, JSONObject body) throws Exception {
        return json(request("POST", repo(o, r) + "/rulesets", body));
    }

    public JSONObject updateRuleset(String o, String r, long id, JSONObject body) throws Exception {
        return json(request("PUT", repo(o, r) + "/rulesets/" + id, body));
    }

    public void deleteRuleset(String o, String r, long id) throws Exception {
        request("DELETE", repo(o, r) + "/rulesets/" + id, null);
    }

    /** Tag protection is expressed as a tag-targeted ruleset (the legacy tag protection API was retired). */
    public JSONObject createTagRuleset(String o, String r, String pattern, boolean blockCreate) throws Exception {
        JSONObject cond = new JSONObject().put("ref_name", new JSONObject()
                .put("include", new JSONArray().put("refs/tags/" + pattern.replace("refs/tags/", "")))
                .put("exclude", new JSONArray()));
        JSONArray rules = new JSONArray()
                .put(new JSONObject().put("type", "deletion"))
                .put(new JSONObject().put("type", "update"))
                .put(new JSONObject().put("type", "non_fast_forward"));
        if (blockCreate) rules.put(new JSONObject().put("type", "creation"));
        JSONObject b = new JSONObject().put("name", "Protect tags " + pattern).put("target", "tag")
                .put("enforcement", "active").put("conditions", cond).put("rules", rules);
        return createRuleset(o, r, b);
    }

    public JSONObject license(String o, String r) throws Exception {
        return optObj(repo(o, r) + "/license");
    }

    public JSONArray licenses() throws Exception {
        return arr("/licenses?per_page=100");
    }

    public JSONObject licenseTemplate(String key) throws Exception {
        return obj("/licenses/" + seg(key));
    }

    public JSONObject generateFromTemplate(String tplOwner, String tplRepo, String newOwner, String name, String desc,
                                           boolean priv, boolean allBranches) throws Exception {
        JSONObject b = new JSONObject().put("owner", newOwner).put("name", name).put("private", priv)
                .put("include_all_branches", allBranches);
        if (desc != null && !desc.isEmpty()) b.put("description", desc);
        return json(request("POST", repo(tplOwner, tplRepo) + "/generate", b));
    }

    public void transferRepo(String o, String r, String newOwner, String newName) throws Exception {
        JSONObject b = new JSONObject().put("new_owner", newOwner);
        if (newName != null && !newName.isEmpty()) b.put("new_name", newName);
        request("POST", repo(o, r) + "/transfer", b);
    }

    public void setArchived(String o, String r, boolean archived) throws Exception {
        request("PATCH", repo(o, r), new JSONObject().put("archived", archived));
    }

    public void renameRepo(String o, String r, String newName) throws Exception {
        request("PATCH", repo(o, r), new JSONObject().put("name", newName));
    }

    // ------------------------------------------------------------------ Actions

    public JSONArray environments(String o, String r) throws Exception {
        JSONArray a = obj(repo(o, r) + "/environments?per_page=100").optJSONArray("environments");
        return a == null ? new JSONArray() : a;
    }

    public JSONArray waitingRuns(String o, String r) throws Exception {
        JSONArray a = obj(repo(o, r) + "/actions/runs?status=waiting&per_page=30").optJSONArray("workflow_runs");
        return a == null ? new JSONArray() : a;
    }

    public JSONArray pendingDeployments(String o, String r, long runId) throws Exception {
        return arr(repo(o, r) + "/actions/runs/" + runId + "/pending_deployments");
    }

    public void approveRun(String o, String r, long runId) throws Exception {
        request("POST", repo(o, r) + "/actions/runs/" + runId + "/approve", null);
    }

    public JSONObject communityProfile(String o, String r) throws Exception {
        return obj(repo(o, r) + "/community/profile");
    }

    public JSONArray deployments(String o, String r) throws Exception {
        return arr(repo(o, r) + "/deployments?per_page=30");
    }

    public String deploymentState(String o, String r, long id) throws Exception {
        JSONArray a = arr(repo(o, r) + "/deployments/" + id + "/statuses?per_page=1");
        JSONObject first = a.length() == 0 ? null : a.optJSONObject(0);
        return first == null ? "" : first.optString("state");
    }

    public void reviewDeployments(String o, String r, long runId, List<Long> envIds, boolean approve, String comment)
            throws Exception {
        JSONArray ids = new JSONArray();
        for (Long l : envIds) ids.put(l.longValue());
        JSONObject b = new JSONObject().put("environment_ids", ids).put("state", approve ? "approved" : "rejected")
                .put("comment", comment == null ? "" : comment);
        request("POST", repo(o, r) + "/actions/runs/" + runId + "/pending_deployments", b);
    }

    public void rerunRunDebug(String o, String r, long runId, boolean failedOnly) throws Exception {
        JSONObject b = new JSONObject().put("enable_debug_logging", true);
        request("POST", repo(o, r) + "/actions/runs/" + runId + (failedOnly ? "/rerun-failed-jobs" : "/rerun"), b);
    }

    public void rerunJobDebug(String o, String r, long jobId) throws Exception {
        request("POST", repo(o, r) + "/actions/jobs/" + jobId + "/rerun",
                new JSONObject().put("enable_debug_logging", true));
    }

    public JSONArray runners(String o, String r) throws Exception {
        JSONArray a = obj(repo(o, r) + "/actions/runners?per_page=100").optJSONArray("runners");
        return a == null ? new JSONArray() : a;
    }

    public void deleteRunner(String o, String r, long id) throws Exception {
        request("DELETE", repo(o, r) + "/actions/runners/" + id, null);
    }

    public String runnerToken(String o, String r, boolean remove) throws Exception {
        return json(request("POST", repo(o, r) + "/actions/runners/" + (remove ? "remove-token" : "registration-token"),
                new JSONObject())).optString("token");
    }

    // ------------------------------------------------------------------ security

    public JSONArray dependabotAlerts(String o, String r, String state) throws Exception {
        return arr(repo(o, r) + "/dependabot/alerts?state=" + qe(state) + "&per_page=50");
    }

    public void dismissDependabot(String o, String r, long n, String reason, String comment) throws Exception {
        JSONObject b = new JSONObject().put("state", "dismissed").put("dismissed_reason", reason);
        if (comment != null && !comment.isEmpty()) b.put("dismissed_comment", comment);
        request("PATCH", repo(o, r) + "/dependabot/alerts/" + n, b);
    }

    public void reopenDependabot(String o, String r, long n) throws Exception {
        request("PATCH", repo(o, r) + "/dependabot/alerts/" + n, new JSONObject().put("state", "open"));
    }

    public JSONArray codeScanningAlerts(String o, String r, String state) throws Exception {
        return arr(repo(o, r) + "/code-scanning/alerts?state=" + qe(state) + "&per_page=50");
    }

    public void dismissCodeScanning(String o, String r, long n, String reason, String comment) throws Exception {
        JSONObject b = new JSONObject().put("state", "dismissed").put("dismissed_reason", reason);
        if (comment != null && !comment.isEmpty()) b.put("dismissed_comment", comment);
        request("PATCH", repo(o, r) + "/code-scanning/alerts/" + n, b);
    }

    public void reopenCodeScanning(String o, String r, long n) throws Exception {
        request("PATCH", repo(o, r) + "/code-scanning/alerts/" + n, new JSONObject().put("state", "open"));
    }

    public JSONArray secretAlerts(String o, String r, String state) throws Exception {
        return arr(repo(o, r) + "/secret-scanning/alerts?state=" + qe(state) + "&per_page=50");
    }

    public JSONArray secretLocations(String o, String r, long n) throws Exception {
        return arr(repo(o, r) + "/secret-scanning/alerts/" + n + "/locations?per_page=20");
    }

    public void resolveSecret(String o, String r, long n, String resolution, String comment) throws Exception {
        JSONObject b = new JSONObject().put("state", "resolved").put("resolution", resolution);
        if (comment != null && !comment.isEmpty()) b.put("resolution_comment", comment);
        request("PATCH", repo(o, r) + "/secret-scanning/alerts/" + n, b);
    }

    public void reopenSecret(String o, String r, long n) throws Exception {
        request("PATCH", repo(o, r) + "/secret-scanning/alerts/" + n, new JSONObject().put("state", "open"));
    }

    public JSONArray deployKeys(String o, String r) throws Exception {
        return arr(repo(o, r) + "/keys?per_page=100");
    }

    public void deleteDeployKey(String o, String r, long id) throws Exception {
        request("DELETE", repo(o, r) + "/keys/" + id, null);
    }

    public JSONArray orgTokens(String org) throws Exception {
        return arr("/orgs/" + seg(org) + "/personal-access-tokens?per_page=100");
    }

    public void revokeOrgToken(String org, long patId) throws Exception {
        request("POST", "/orgs/" + seg(org) + "/personal-access-tokens/" + patId,
                new JSONObject().put("action", "revoke"));
    }

    public JSONArray userKeys() throws Exception {
        return arr("/user/keys?per_page=100");
    }

    // ------------------------------------------------------------------ gists

    public JSONArray gists(int page) throws Exception {
        return arr("/gists?per_page=30&page=" + page);
    }

    public JSONObject gist(String id) throws Exception {
        return obj("/gists/" + seg(id));
    }

    public JSONObject createGist(String desc, boolean pub, String file, String content) throws Exception {
        JSONObject files = new JSONObject().put(file, new JSONObject().put("content", content));
        JSONObject b = new JSONObject().put("description", desc == null ? "" : desc).put("public", pub)
                .put("files", files);
        return json(request("POST", "/gists", b));
    }

    /** newName may differ from oldName (rename); a null content deletes the file. */
    public JSONObject updateGist(String id, String desc, String oldName, String newName, String content)
            throws Exception {
        JSONObject f = new JSONObject();
        if (content == null) {
            f.put(oldName, JSONObject.NULL);
        } else {
            JSONObject e = new JSONObject().put("content", content);
            if (newName != null && !newName.equals(oldName)) e.put("filename", newName);
            f.put(oldName, e);
        }
        JSONObject b = new JSONObject().put("files", f);
        if (desc != null) b.put("description", desc);
        return json(request("PATCH", "/gists/" + seg(id), b));
    }

    public void addGistFile(String id, String name, String content) throws Exception {
        JSONObject f = new JSONObject().put(name, new JSONObject().put("content", content));
        request("PATCH", "/gists/" + seg(id), new JSONObject().put("files", f));
    }

    public void deleteGist(String id) throws Exception {
        request("DELETE", "/gists/" + seg(id), null);
    }

    // ------------------------------------------------------------------ discussions

    public JSONArray discussions(String o, String r) throws Exception {
        String q = "query($o:String!,$r:String!){repository(owner:$o,name:$r){hasDiscussionsEnabled "
                + "discussions(first:40,orderBy:{field:UPDATED_AT,direction:DESC}){nodes{id number title updatedAt "
                + "isAnswered author{login} category{name emoji} comments{totalCount}}}}}";
        JSONObject d = gql(q, new JSONObject().put("o", o).put("r", r));
        JSONObject rep = d.optJSONObject("repository");
        if (rep == null) return new JSONArray();
        JSONObject ds = rep.optJSONObject("discussions");
        JSONArray a = ds == null ? null : ds.optJSONArray("nodes");
        return a == null ? new JSONArray() : a;
    }

    public JSONObject discussion(String o, String r, long n) throws Exception {
        String q = "query($o:String!,$r:String!,$n:Int!){repository(owner:$o,name:$r){discussion(number:$n){id number "
                + "title body url isAnswered author{login} category{name emoji} "
                + "comments(first:50){nodes{id body createdAt author{login} replies(first:30){nodes{id body "
                + "createdAt author{login}}}}}}}}";
        JSONObject d = gql(q, new JSONObject().put("o", o).put("r", r).put("n", n));
        JSONObject rep = d.optJSONObject("repository");
        return rep == null ? null : rep.optJSONObject("discussion");
    }

    public void replyDiscussion(String discussionId, String replyTo, String body) throws Exception {
        String m = "mutation($d:ID!,$b:String!,$t:ID){addDiscussionComment(input:{discussionId:$d,body:$b,replyToId:$t})"
                + "{comment{id}}}";
        JSONObject v = new JSONObject().put("d", discussionId).put("b", body);
        if (replyTo != null && !replyTo.isEmpty()) v.put("t", replyTo);
        gql(m, v);
    }

    // ------------------------------------------------------------------ projects (read only)

    public JSONArray projects(String o, String r) throws Exception {
        String q = "query($o:String!,$r:String!){repository(owner:$o,name:$r){projectsV2(first:30){nodes{id number "
                + "title shortDescription closed url}}}}";
        JSONObject d = gql(q, new JSONObject().put("o", o).put("r", r));
        JSONObject rep = d.optJSONObject("repository");
        JSONObject p = rep == null ? null : rep.optJSONObject("projectsV2");
        JSONArray a = p == null ? null : p.optJSONArray("nodes");
        return a == null ? new JSONArray() : a;
    }

    public JSONObject projectBoard(String id) throws Exception {
        String q = "query($id:ID!){node(id:$id){... on ProjectV2{title url "
                + "items(first:100){nodes{id type content{... on Issue{title number state url} "
                + "... on PullRequest{title number state url} ... on DraftIssue{title}} "
                + "fieldValues(first:20){nodes{... on ProjectV2ItemFieldSingleSelectValue{name "
                + "field{... on ProjectV2SingleSelectField{name}}}}}}}}}}";
        JSONObject d = gql(q, new JSONObject().put("id", id));
        return d.optJSONObject("node");
    }

    // ------------------------------------------------------------------ pages

    /** Null when Pages is not enabled. */
    public JSONObject pages(String o, String r) throws Exception {
        return optObj(repo(o, r) + "/pages");
    }

    public JSONObject latestPagesBuild(String o, String r) throws Exception {
        return optObj(repo(o, r) + "/pages/builds/latest");
    }

    public void enablePages(String o, String r, String branch, String path) throws Exception {
        JSONObject src = new JSONObject().put("branch", branch).put("path", path);
        request("POST", repo(o, r) + "/pages", new JSONObject().put("source", src));
    }

    public void updatePages(String o, String r, String branch, String path, String cname, boolean https)
            throws Exception {
        JSONObject b = new JSONObject().put("source", new JSONObject().put("branch", branch).put("path", path));
        b.put("cname", cname == null || cname.isEmpty() ? JSONObject.NULL : cname);
        b.put("https_enforced", https);
        request("PUT", repo(o, r) + "/pages", b);
    }

    public void disablePages(String o, String r) throws Exception {
        request("DELETE", repo(o, r) + "/pages", null);
    }

    public void buildPages(String o, String r) throws Exception {
        request("POST", repo(o, r) + "/pages/builds", new JSONObject());
    }

    // ------------------------------------------------------------------ webhooks

    public JSONArray hooks(String o, String r) throws Exception {
        return arr(repo(o, r) + "/hooks?per_page=100");
    }

    public JSONObject createHook(String o, String r, String url, String secret, List<String> events, boolean active)
            throws Exception {
        JSONObject cfg = new JSONObject().put("url", url).put("content_type", "json").put("insecure_ssl", "0");
        if (secret != null && !secret.isEmpty()) cfg.put("secret", secret);
        JSONObject b = new JSONObject().put("name", "web").put("active", active).put("events", strings(events))
                .put("config", cfg);
        return json(request("POST", repo(o, r) + "/hooks", b));
    }

    public void setHookActive(String o, String r, long id, boolean active) throws Exception {
        request("PATCH", repo(o, r) + "/hooks/" + id, new JSONObject().put("active", active));
    }

    public void deleteHook(String o, String r, long id) throws Exception {
        request("DELETE", repo(o, r) + "/hooks/" + id, null);
    }

    public void pingHook(String o, String r, long id) throws Exception {
        request("POST", repo(o, r) + "/hooks/" + id + "/pings", new JSONObject());
    }

    public JSONArray hookDeliveries(String o, String r, long id) throws Exception {
        return arr(repo(o, r) + "/hooks/" + id + "/deliveries?per_page=30");
    }

    public void redeliver(String o, String r, long hookId, long deliveryId) throws Exception {
        request("POST", repo(o, r) + "/hooks/" + hookId + "/deliveries/" + deliveryId + "/attempts", new JSONObject());
    }

    static boolean notFound(Exception e) {
        return e instanceof ApiException && ((ApiException) e).code == 404;
    }
}
