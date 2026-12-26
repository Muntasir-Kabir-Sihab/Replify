package com.adveriumlab.replify.data

import org.json.JSONObject

/* ClickUp as Replify shows it: Spaces → Folders → Lists → Tasks, and Chat channels. */

data class CuList(val id: String, val name: String, val tasks: Int?)
data class CuFolder(val id: String, val name: String, val lists: List<CuList>)
data class CuSpace(val id: String, val name: String, val folders: List<CuFolder>, val lists: List<CuList>, val color: String? = null)
data class CuChannel(val id: String, val name: String, val kind: String, val locationType: String? = null, val locationId: String? = null)
/** One connected ClickUp Workspace. The active one is what the app and the web both open. */
data class CuWorkspace(val id: String, val teamName: String, val meName: String, val last4: String, val active: Boolean)
data class CuTree(val teamName: String, val spaces: List<CuSpace>, val channels: List<CuChannel>, val channelsError: String?,
                  val workspaces: List<CuWorkspace> = emptyList())
data class CuPerson(val id: String, val name: String, val initials: String, val color: String?)
data class CuPriority(val id: Int, val name: String, val color: String?)
data class CuMember(val id: String, val name: String, val me: Boolean)
data class CuSub(val id: String, val name: String, val status: String, val color: String?)
data class CuStatus(val name: String, val color: String?)
data class CuTask(val id: String, val name: String, val status: String, val color: String?, val due: String?,
                  val assignees: List<String>, val description: String, val list: String?, val url: String?,
                  val listId: String? = null, val subtasks: List<CuSub> = emptyList(),
                  val people: List<CuPerson> = emptyList(), val priority: CuPriority? = null, val parent: String? = null,
                  val tags: List<String> = emptyList(), val comments: Int = 0, val closed: Boolean = false)
data class CuItem(val id: String, val text: String, val userName: String, val at: String?, val me: Boolean)
data class CuThread(val task: CuTask?, val items: List<CuItem>, val clients: List<Pair<String, String>>)
data class CuLink(val id: String, val kind: String, val refId: String, val name: String)

private fun JSONObject.list(o: JSONObject) = CuList(o.optString("id"), o.optString("name"), if (o.isNull("tasks")) null else o.optInt("tasks"))

fun cuWorkspace(w: JSONObject) = CuWorkspace(w.optString("id"), w.optString("team_name"), w.optString("me_name"),
    w.optString("token_last4"), w.optBoolean("active"))

fun cuTree(o: JSONObject) = CuTree(
    teamName = o.optString("team_name"),
    spaces = o.arr("spaces").mapObjects { s ->
        CuSpace(s.optString("id"), s.optString("name"),
            s.arr("folders").mapObjects { f -> CuFolder(f.optString("id"), f.optString("name"), f.arr("lists").mapObjects { o.list(it) }) },
            s.arr("lists").mapObjects { o.list(it) }, s.str("color"))
    },
    channels = o.arr("channels").mapObjects { CuChannel(it.optString("id"), it.optString("name"), it.optString("kind"), it.str("location_type"), it.str("location_id")) },
    channelsError = o.str("channels_error"),
    workspaces = o.arr("workspaces").mapObjects { cuWorkspace(it) },
)

fun cuTask(t: JSONObject) = CuTask(t.optString("id"), t.optString("name"), t.optString("status"), t.str("color"), t.str("due"),
    t.arr("assignees").strings(), t.optString("description"), t.str("list"), t.str("url"), t.str("list_id"),
    t.arr("subtasks").mapObjects { CuSub(it.optString("id"), it.optString("name"), it.optString("status"), it.str("color")) },
    people = t.arr("people").mapObjects { CuPerson(it.optString("id"), it.optString("name"), it.optString("initials"), it.str("color")) },
    priority = t.optJSONObject("priority")?.let { CuPriority(it.optString("id").toIntOrNull() ?: 0, it.optString("name"), it.str("color")) },
    parent = t.str("parent"),
    tags = t.arr("tags").mapObjects { it.optString("name") },
    comments = t.optInt("comments_count", 0),
    closed = t.str("status_type") == "closed")

fun cuItem(c: JSONObject) = CuItem(c.optString("id"), c.optString("text"), c.optString("user_name"), c.str("at"), c.optBoolean("me"))

fun cuThread(o: JSONObject, itemsKey: String) = CuThread(
    task = o.optJSONObject("task")?.let { cuTask(it) },
    items = o.arr(itemsKey).mapObjects { cuItem(it) },
    clients = o.arr("clients").mapObjects { it.optString("id") to it.optString("name") },
)
