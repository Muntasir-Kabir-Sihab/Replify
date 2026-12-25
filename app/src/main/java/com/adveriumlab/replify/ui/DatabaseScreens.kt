package com.adveriumlab.replify.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adveriumlab.replify.data.Api
import org.json.JSONArray
import org.json.JSONObject

/** ☰ → Database: how everything is organised, how many rows each part has, and a look inside (read only, no secrets). */
@Composable
fun DatabaseScreen(api: Api, nav: Nav, openMenu: () -> Unit) {
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) { try { data = api.dbOverview(); error = null } catch (e: Exception) { error = e.message } }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.Filled.Menu, "Open menu", openMenu) {
            IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = P.blue) }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            val d = data
            BigTitle("Database", d?.let { "Showing ${it.optString("scope")}. Read only; passwords and keys are never shown." } ?: "")
            error?.let { ErrorBox(it) { reload++ } }
            if (d == null && error == null) Loading()
            if (d != null) {
                SectionTitle("How it is organised")
                Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(P.card).padding(14.dp)) {
                    val st = d.optJSONArray("structure") ?: JSONArray()
                    for (i in 0 until st.length()) Text(st.getString(i), color = P.text, fontSize = 13.5.sp, fontFamily = FontFamily.Monospace)
                }
                InfoBox(d.optString("how_ai_reads"))

                val clients = d.optJSONArray("clients") ?: JSONArray()
                if (clients.length() > 0) {
                    SectionTitle("Messages per client and platform")
                    Group {
                        for (i in 0 until clients.length()) {
                            val c = clients.getJSONObject(i)
                            if (i > 0) Line()
                            val p = c.optJSONObject("platforms") ?: JSONObject()
                            val parts = p.keys().asSequence().map { "$it ${p.optInt(it)}" }.joinToString(" · ")
                            RowItem(c.optString("name"), parts, trail = { Text("${c.optInt("total")}", color = P.sub) })
                        }
                    }
                }

                val tables = d.optJSONArray("tables") ?: JSONArray()
                val groups = (0 until tables.length()).map { tables.getJSONObject(it) }.groupBy { it.optString("group") }
                groups.forEach { (group, list) ->
                    SectionTitle(group)
                    Group {
                        list.forEachIndexed { i, t ->
                            if (i > 0) Line()
                            RowItem(t.optString("label"), t.optString("about"),
                                trail = { Text("${t.optInt("rows")}", color = P.blue, fontWeight = FontWeight.SemiBold) },
                                onClick = { nav.go(Screen.DatabaseTable(t.optString("name"), t.optString("label"))) })
                        }
                    }
                }
                Text("Topics found by the AI: ${d.optInt("topics")}", Modifier.padding(16.dp), color = P.sub, fontSize = 13.sp)
            }
        }
    }
}

/** The newest rows of one table, as cards (column: value). */
@Composable
fun DatabaseTableScreen(api: Api, nav: Nav, name: String, label: String) {
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var columns by remember { mutableStateOf<List<String>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableIntStateOf(0) }

    LaunchedEffect(page) {
        try {
            val o = api.dbTable(name, page * 50)
            val cols = o.optJSONArray("columns") ?: JSONArray()
            columns = (0 until cols.length()).map { cols.getString(it) }
            val r = o.optJSONArray("rows") ?: JSONArray()
            val got = (0 until r.length()).map { r.getJSONObject(it) }
            rows = rows + got
            more = got.size == 50
            loaded = true
        } catch (e: Exception) { error = e.message; loaded = true }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.AutoMirrored.Filled.ArrowBack, "Back", { nav.back() }, label)
        Text("Table \"$name\" · columns: ${columns.joinToString(", ")}", Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            color = P.sub, fontSize = 12.5.sp)
        error?.let { ErrorBox(it) }
        if (!loaded) Loading()
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (loaded && rows.isEmpty()) item { Text("No rows yet.", color = P.sub) }
            items(rows) { r ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.card).padding(12.dp)) {
                    columns.forEach { c ->
                        val v = if (r.isNull(c)) "-" else r.opt(c).toString()
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            Text("$c: ", color = P.sub, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                            Text(v.take(300), color = P.text, fontSize = 13.sp)
                        }
                    }
                }
            }
            if (more && rows.isNotEmpty()) item {
                Text("Load 50 more", Modifier.fillMaxWidth().clickable { page++ }.padding(12.dp), color = P.blue)
            }
        }
    }
}
