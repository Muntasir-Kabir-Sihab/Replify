package com.adveriumlab.replify.data

import org.json.JSONObject

/* ClickUp as Replify shows it: Spaces → Folders → Lists → Tasks, and Chat channels. */

data class CuList(val id: String, val name: String, val tasks: Int?)
data class CuFolder(val id: String, val name: String, val lists: List<CuList>)
data class CuSpace(val id: String, val name: String, val folders: List<CuFolder>, val lists: List<CuList>)
data class CuChannel(val id: String, val name: String, val kind: String)
data class CuTree(val teamName: String, val spaces: List<CuSpace>, val channels: List<CuChannel>, val channelsError: String?)
data class CuSub(val id: String, val name: String, val status: String, val color: String?)
data class CuStatus(val name: String, val color: String?)
data class CuTask(val id: String, val name: String, val status: String, val color: String?, val due: String?,
                  val assignees: List<String>, val description: String, val list: String?, val url: String?,
                  val listId: String? = null, val subtasks: List<CuSub> = emptyList())
data class CuItem(val id: String, val text: String, val userName: String, val at: String?, val me: Boolean)
data class CuThread(val task: CuTask?, val items: List<CuItem>, val clients: List<Pair<String, String>>)
data class CuLink(val id: String, val kind: String, val refId: String, val name: String)

private fun JSONObject.list(o: JSONObject) = CuList(o.optString("id"), o.optString("name"), if (o.isNull("tasks")) null else o.optInt("tasks"))

fun cuTree(o: JSONObject) = CuTree(
    teamName = o.optString("team_name"),
    spaces = o.arr("spaces").mapObjects { s ->
        CuSpace(s.optString("id"), s.optString("name"),
            s.arr("folders").mapObjects { f -> CuFolder(f.optString("id"), f.optString("name"), f.arr("lists").mapObjects { o.list(it) }) },
            s.arr("lists").mapObjects { o.list(it) })
    },
    channels = o.arr("channels").mapObjects { CuChannel(it.optString("id"), it.optString("name"), it.optString("kind")) },
    channelsError = o.str("channels_error"),
)

fun cuTask(t: JSONObject) = CuTask(t.optString("id"), t.optString("name"), t.optString("status"), t.str("color"), t.str("due"),
    t.arr("assignees").strings(), t.optString("description"), t.str("list"), t.str("url"), t.str("list_id"),
    t.arr("subtasks").mapObjects { CuSub(it.optString("id"), it.optString("name"), it.optString("status"), it.str("color")) })

fun cuItem(c: JSONObject) = CuItem(c.optString("id"), c.optString("text"), c.optString("user_name"), c.str("at"), c.optBoolean("me"))

fun cuThread(o: JSONObject, itemsKey: String) = CuThread(
    task = o.optJSONObject("task")?.let { cuTask(it) },
    items = o.arr(itemsKey).mapObjects { cuItem(it) },
    clients = o.arr("clients").mapObjects { it.optString("id") to it.optString("name") },
)
