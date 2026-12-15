package com.symtell.nex

import android.content.Context
import android.content.Intent
import android.app.RemoteInput
import android.os.Bundle
import android.graphics.drawable.Drawable
import androidx.compose.runtime.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray

internal data class IndexedApp(val label:String,val intent:Intent,val icon:Drawable)
private val baseCategories=listOf("Communication","Internet","Media","Productivity","Games","Utilities","Finance","Health","Navigation","Shopping","System","Other")
private fun classify(ctx:Context,a:IndexedApp):String {
 val pkg=a.intent.component?.packageName.orEmpty(); val name=(pkg+" "+a.label).lowercase()
 val category=runCatching{ctx.packageManager.getApplicationInfo(pkg,0).category}.getOrDefault(-1)
 return when { listOf("bank","wallet","finance","paypal").any{name.contains(it)}->"Finance";listOf("health","fitness","medical").any{name.contains(it)}->"Health";listOf("shopping","amazon","walmart").any{name.contains(it)}->"Shopping";listOf("browser","chrome","firefox").any{name.contains(it)}->"Internet";listOf("message","mail","phone","signal","whatsapp").any{name.contains(it)}->"Communication";listOf("settings","system","shizuku").any{name.contains(it)}->"System";else->when(category){0->"Games";1,2,3->"Media";4->"Communication";5->"Navigation";6->"Productivity";7->"Utilities";8->"Shopping";else->"Other"} }
}
@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun IndexPanel(ctx:Context,apps:List<IndexedApp>,query:String,launch:(IndexedApp)->Unit){
 val prefs=remember{ctx.getSharedPreferences("index",0)}; var custom by remember{mutableStateOf(runCatching{val a=JSONArray(prefs.getString("categories","[]"));(0 until a.length()).map{a.getString(it)}}.getOrDefault(emptyList()))};var revision by remember{mutableIntStateOf(0)};var filter by remember{mutableStateOf("All")};var grid by remember{mutableStateOf(prefs.getBoolean("grid",true))};var edit by remember{mutableStateOf<IndexedApp?>(null)};var adding by remember{mutableStateOf(false)};var name by remember{mutableStateOf("")}
 val categories=baseCategories+custom;val classified=remember(apps,revision){apps.associateWith{prefs.getString("cat:"+it.intent.component?.packageName,null)?:classify(ctx,it)}}
 Row{TextButton(onClick={grid=!grid;prefs.edit().putBoolean("grid",grid).apply()}){Text(if(grid)"List view" else "Grid view")};TextButton(onClick={adding=true}){Text("Add category")}}
 Row(Modifier.horizontalScroll(rememberScrollState())){(listOf("All")+categories).forEach{c->TextButton(onClick={filter=c}){Text(if(filter==c)"• $c" else c)}}}
 val shown=apps.filter{it.label.contains(query,true)&&(query.isNotBlank()||filter=="All"||classified[it]==filter)}
 LazyColumn(Modifier.fillMaxWidth().weightForIndex(),verticalArrangement=Arrangement.spacedBy(6.dp)) {items(shown.chunked(if(grid)3 else 1)){row->Row(Modifier.fillMaxWidth()){row.forEach{a->Column(Modifier.weight(1f).combinedClickable(onClick={launch(a)},onLongClick={edit=a}).padding(8.dp),horizontalAlignment=Alignment.CenterHorizontally){AndroidView(factory={android.widget.ImageView(it)},update={it.setImageDrawable(a.icon)},modifier=Modifier.size(40.dp));Text(a.label,fontSize=12.sp,maxLines=2);if(!grid)Text(classified[a].orEmpty(),fontSize=10.sp)}}}}}
 edit?.let{a->AlertDialog(onDismissRequest={edit=null},title={Text("Move ${a.label}")},text={Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())){(listOf("Automatic")+categories).forEach{c->TextButton(onClick={val key="cat:"+a.intent.component?.packageName;val e=prefs.edit();if(c=="Automatic")e.remove(key) else e.putString(key,c);e.apply();revision++;edit=null}){Text(c)}}}},confirmButton={TextButton(onClick={edit=null}){Text("Cancel")}})}
 if(adding)AlertDialog(onDismissRequest={adding=false},title={Text("New category")},text={OutlinedTextField(name,{name=it},singleLine=true)},confirmButton={TextButton(onClick={if(name.isNotBlank()&&name.trim() !in categories){custom=custom+name.trim();prefs.edit().putString("categories",JSONArray(custom).toString()).apply()};name="";adding=false}){Text("Save")}})
}
private fun Modifier.weightForIndex()=this.fillMaxHeight()
@Composable internal fun ScoutPanel(ctx:Context,apps:List<Pair<String,Intent>>,s:SynapseState,open:(String)->Unit,search:(String)->Unit,summary:String){
 val prefs=remember{ctx.getSharedPreferences("synapse",0)};var selected by remember{mutableStateOf(prefs.getString("assistant","").orEmpty())};var choosing by remember{mutableStateOf(false)};var command by remember{mutableStateOf("")};var result by remember{mutableStateOf("")}
 Column(Modifier.verticalScroll(rememberScrollState())){Text("Assistant: "+(apps.firstOrNull{it.second.component?.packageName==selected}?.first?:"Not selected"));Button(onClick={choosing=true}){Text("Choose assistant")};Button(enabled=selected.isNotBlank(),onClick={runCatching{ctx.startActivity(apps.firstOrNull{it.second.component?.packageName==selected}?.second?:error("Assistant unavailable"))}.onFailure{result=it.message.orEmpty()}}){Text("Open assistant")};Text("LOCAL TERMINAL");OutlinedTextField(command,{command=it},label={Text("Command")});Button(onClick={val c=command.trim();result=when{c=="status"->summary;c=="help"->"status | apps <query> | nexus | privacy | profile <name>";c.startsWith("apps ")->{search(c.substringAfter(' '));""};c=="nexus"||c=="privacy"->{open("nexus");""};c.startsWith("profile ")->{val p=listOf("Auto","Standard","Work","Night","Travel","Charging","Privacy","Low power").firstOrNull{it.equals(c.substringAfter(' '),true)};if(p!=null){s.select(p);"Selected $p"}else "Unknown profile"};else->"Unknown command"}}){Text("Execute")};Text(result)}
 if(choosing)AlertDialog(onDismissRequest={choosing=false},title={Text("Select assistant")},text={LazyColumn(Modifier.heightIn(max=400.dp)){items(apps){a->TextButton(onClick={selected=a.second.component?.packageName.orEmpty();prefs.edit().putString("assistant",selected).apply();choosing=false}){Text(a.first)}}}},confirmButton={TextButton(onClick={choosing=false}){Text("Cancel")}})
}
@Composable internal fun HistoryPanel(s:SynapseState){var confirm by remember{mutableStateOf(false)};Column(Modifier.verticalScroll(rememberScrollState())){Text("${s.history.size} samples / collected while visible");Graph("Battery %",s.history.map{it.battery.toFloat()},100f);Graph("Memory %",s.history.map{it.memory.toFloat()},100f);Graph("RX KB/s",s.history.map{it.rx});Graph("TX KB/s",s.history.map{it.tx});Graph("Battery °C",s.history.map{it.temp});Text("DEVICE EVENTS");s.events.forEach{Text(it,fontSize=11.sp)};TextButton(onClick={confirm=true}){Text("Clear history")}};if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Clear local history?")},confirmButton={TextButton(onClick={s.clear();confirm=false}){Text("Clear")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}})}
@Composable internal fun SignalPanel(ctx:Context,privacy:Boolean){
 val manager=ctx.getSystemService(android.app.NotificationManager::class.java);val allowed=manager.isNotificationListenerAccessGranted(android.content.ComponentName(ctx,PulseNotifications::class.java));if(!allowed)TextButton(onClick={ctx.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}){Text("Enable notification access")}else Text("Notification access granted")
 if(privacy){Text("Privacy profile: notification content hidden");return}
 LazyColumn{items(NoticeStream.entries.toList(),key={it.link}){item->val sbn=NoticeStream.active[item.link];var expanded by remember{mutableStateOf(false)};Column(Modifier.fillMaxWidth().clickable{expanded=!expanded}.padding(8.dp)){Text(item.title);Text(item.detail.ifBlank{"Content unavailable"},maxLines=if(expanded)20 else 2);Text(java.text.DateFormat.getTimeInstance().format(java.util.Date(item.time)),fontSize=10.sp);Row{TextButton(onClick={runCatching{sbn?.notification?.contentIntent?.send()}}){Text("Open")};if(sbn?.isClearable==true)TextButton(onClick={NoticeStream.service?.cancelNotification(item.link)}){Text("Dismiss")}};if(expanded)sbn?.notification?.actions?.forEach{action->val inputs=action.remoteInputs;var reply by remember{mutableStateOf("")};if(!inputs.isNullOrEmpty())OutlinedTextField(reply,{reply=it},label={Text("Reply")});TextButton(onClick={runCatching{if(inputs.isNullOrEmpty())action.actionIntent.send() else {val intent=Intent();val bundle=Bundle();inputs.forEach{bundle.putCharSequence(it.resultKey,reply)};RemoteInput.addResultsToIntent(inputs,intent,bundle);action.actionIntent.send(ctx,0,intent)}}}){Text(action.title.toString())}}};HorizontalDivider()}}
}
