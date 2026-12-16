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
import androidx.compose.ui.graphics.asImageBitmap
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect

@Composable internal fun AppIcon(icon:Drawable,modifier:Modifier=Modifier){
 val image=remember(icon){val bitmap=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888);val old=Rect(icon.bounds);icon.setBounds(0,0,96,96);icon.draw(Canvas(bitmap));icon.bounds=old;bitmap.asImageBitmap()}
 Image(bitmap=image,contentDescription=null,modifier=modifier)
}
internal data class IndexedApp(val label:String,val intent:Intent,val icon:Drawable)
private val baseCategories=listOf("Communication","Social","Internet","Media","Productivity","Games","Utilities","Finance","Health","Navigation","Shopping","System","Food & Dining","Development","Education","Travel","Lifestyle","Weather","App Stores","Customization","Security","News","Sports & Fitness","Other")
private data class Classification(val category:String,val rule:String)
private fun classifyDetail(ctx:Context,a:IndexedApp):Classification {
 val pkg=a.intent.component?.packageName.orEmpty(); val name=(pkg+" "+a.label).lowercase(java.util.Locale.ROOT)
 val category=runCatching{ctx.packageManager.getApplicationInfo(pkg,0).category}.getOrDefault(-1)
 val exact=IndexDatabase.packages(ctx)
 exact[pkg.lowercase(java.util.Locale.ROOT)]?.let{return Classification(it,"exact package")}
 val tokens=(pkg+" "+a.label).lowercase(java.util.Locale.ROOT).split(Regex("[^a-z0-9]+" )).toSet()
 val semantic=mapOf("Security" to setOf("authenticator","vpn","antivirus","password"),"Customization" to setOf("wallpaper","launcher","iconpack","keyboard"),"App Stores" to setOf("appstore","fdroid"),"Games" to setOf("game","games","dungeon"),"Health" to setOf("dental","clinic","hospital","patient","medics"),"Productivity" to setOf("calendar","reminder","pdf"),"Utilities" to setOf("ruler","printer","print","filemanager"),"Finance" to setOf("banking","insurance","credit"))
 val hits=semantic.filterValues{terms->terms.any{it in tokens}}
 if(hits.size==1){val hit=hits.entries.first();return Classification(hit.key,"token: "+hit.value.filter{it in tokens}.joinToString())}
 val specific=mapOf("Food & Dining" to listOf("chipotle","taco bell","mcdonald","doordash","ubereats","starbucks","chick-fil","restaurant","grubhub","wendy","domino","pizza"),"Development" to listOf("termux","gitlab","spck","acode","codespace"),"Finance" to listOf("experian","credit karma","creditkarma","zelle","amex","discover","usaa","navy federal"),"Media" to listOf("prime video","disney+","disneyplus","hulu","radio","audible","kindle","peacock","paramount","crunchyroll"),"Education" to listOf("quizlet","duolingo","canvas student","coursera","khan academy","anki"),"Travel" to listOf("airbnb","booking.com","expedia","tripadvisor","southwest","delta airlines","united airlines"),"Weather" to listOf("weather","storm central","radarforge"),"Lifestyle" to listOf("bible","prayer","orthodox","church","pinterest"))
 specific.entries.firstOrNull{(_,terms)->terms.any{name.contains(it)}}?.let{return Classification(it.key,"specific keyword")}
 val result=when { listOf("bank","wallet","finance","paypal","credit union","capital one","chase","venmo","cash app","fidelity","robinhood").any{name.contains(it)}->"Finance";listOf("health","fitness","medical","mychart","adventhealth","strava").any{name.contains(it)}->"Health";listOf("shopping","amazon","walmart","target","ebay","etsy","costco").any{name.contains(it)}->"Shopping";listOf("browser","chrome","firefox").any{name.contains(it)}->"Internet";listOf("message","mail","phone","signal","whatsapp").any{name.contains(it)}->"Communication";listOf("settings","system","shizuku","one ui","device care","good lock").any{name.contains(it)}->"System";listOf("termux","calculator","clock","files","obtainium","scanner","speedtest").any{name.contains(it)}->"Utilities";listOf("calendar","reminder","office","docs","notion","chatgpt","gemini","drive","notes","spck").any{name.contains(it)}->"Productivity";listOf("spotify","youtube","gallery","camera","music","netflix","plex","podcast","video").any{name.contains(it)}->"Media";listOf("maps","waze","navigation","uber","lyft").any{name.contains(it)}->"Navigation";listOf("discord","telegram","messenger","contacts","reddit","teams").any{name.contains(it)}->"Communication";else->when(category){0->"Games";1,2,3->"Media";4->"Social";5->"News";6->"Navigation";7->"Productivity";8->"Shopping";else->"Other"} }
 return Classification(result,if(result=="Other") "no matching rule" else "general rule or Android metadata")
}
private fun classify(ctx:Context,a:IndexedApp)=classifyDetail(ctx,a).category
@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun IndexPanel(ctx:Context,apps:List<IndexedApp>,query:String,launch:(IndexedApp)->Unit){
 val prefs=remember{ctx.getSharedPreferences("index",0)}; var custom by remember{mutableStateOf(runCatching{val a=JSONArray(prefs.getString("categories","[]"));(0 until a.length()).map{a.getString(it)}}.getOrDefault(emptyList()))};var revision by remember{mutableIntStateOf(0)};var filter by remember{mutableStateOf("All")};val layout=prefs.getString("layout",if(prefs.getBoolean("grid",true)) "Comfortable" else "List");val grid=layout!="List";var edit by remember{mutableStateOf<IndexedApp?>(null)};var adding by remember{mutableStateOf(false)};var name by remember{mutableStateOf("")}
 val categories=(baseCategories+custom).distinct();val classified=remember(apps,revision){apps.associateWith{prefs.getString("cat:"+it.intent.component?.packageName,null)?:classify(ctx,it)}}
 Row{TextButton(onClick={adding=true}){Text("Add category")}}
 val shown=apps.filter{it.label.contains(query,true)&&(query.isNotBlank()||filter=="All"||classified[it]==filter)}
 BoxWithConstraints(Modifier.fillMaxWidth().weightForIndex()){val columns=((maxWidth.value-118f)/(if(layout=="Compact") 68f else 96f)).toInt().coerceIn(1,6)
 Row(Modifier.fillMaxWidth().weightForIndex(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
 LazyColumn(Modifier.width(112.dp).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(3.dp)){items(listOf("All")+categories.filter{c->classified.values.any{it==c}}){c->Text(c+" ("+(if(c=="All")apps.size else classified.values.count{it==c})+")",fontSize=12.sp,modifier=Modifier.fillMaxWidth().background(if(filter==c) androidx.compose.ui.graphics.Color(0xFF164044) else androidx.compose.ui.graphics.Color.Transparent).clickable{filter=c}.padding(10.dp))}}
 LazyColumn(Modifier.weight(1f).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(4.dp)){item{Text(if(query.isNotBlank()) "SEARCH / ${shown.size}" else "$filter / ${shown.size}",fontSize=12.sp)};items(shown.chunked(if(grid)columns else 1)){row->Row(Modifier.fillMaxWidth()){row.forEach{a->if(grid){Column(Modifier.weight(1f).combinedClickable(onClick={launch(a)},onLongClick={edit=a}).padding(4.dp),horizontalAlignment=Alignment.CenterHorizontally){AppIcon(a.icon,Modifier.size(if(layout=="Compact") 36.dp else 48.dp));Text(a.label,fontSize=12.sp,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,textAlign=androidx.compose.ui.text.style.TextAlign.Center,modifier=Modifier.height(38.dp).fillMaxWidth())}}else{Row(Modifier.fillMaxWidth().combinedClickable(onClick={launch(a)},onLongClick={edit=a}).padding(5.dp),verticalAlignment=Alignment.CenterVertically){AppIcon(a.icon,Modifier.size(36.dp));Spacer(Modifier.width(8.dp));Text(a.label,fontSize=13.sp,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)}}};if(grid)repeat(columns-row.size){Spacer(Modifier.weight(1f))}}}}
 }

 }
 edit?.let{a->AlertDialog(onDismissRequest={edit=null},title={Text("Move ${a.label}")},text={Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())){TextButton(onClick={val q=ctx.getSharedPreferences("quicklink",0);val key=a.intent.component?.flattenToString().orEmpty();val pins=q.getString("pins","").orEmpty().split("|").filter{it.isNotBlank()};if(key.isNotBlank())q.edit().putString("pins",(pins+key).distinct().joinToString("|")).apply();edit=null}){Text("Pin to QUICKLINK")};(listOf("Automatic")+categories).forEach{c->TextButton(onClick={val key="cat:"+a.intent.component?.packageName;val e=prefs.edit();if(c=="Automatic")e.remove(key) else e.putString(key,c);e.apply();revision++;edit=null}){Text(c)}}}},confirmButton={TextButton(onClick={edit=null}){Text("Cancel")}})}
 if(adding)AlertDialog(onDismissRequest={adding=false},title={Text("New category")},text={OutlinedTextField(name,{name=it},singleLine=true)},confirmButton={TextButton(onClick={if(name.isNotBlank()&&name.trim() !in categories){custom=custom+name.trim();prefs.edit().putString("categories",JSONArray(custom).toString()).apply()};name="";adding=false}){Text("Save")}})
}
private fun Modifier.weightForIndex()=this.fillMaxHeight()
@Composable internal fun TerminalPanel(s:SynapseState,open:(String)->Unit,search:(String)->Unit,summary:String){
 var command by remember{mutableStateOf("")};var result by remember{mutableStateOf("")}
 Column(Modifier.verticalScroll(rememberScrollState())){Text("LOCAL TERMINAL");OutlinedTextField(command,{command=it},label={Text("Command")});Button(onClick={val c=command.trim();result=when{c=="status"->summary;c=="help"->"status | apps <query> | nexus | privacy | profile <name>";c.startsWith("apps ")->{search(c.substringAfter(' '));""};c=="nexus"||c=="privacy"->{open("nexus");""};c.startsWith("profile ")->{val p=listOf("Auto","Standard","Work","Night","Travel","Charging","Privacy","Low power").firstOrNull{it.equals(c.substringAfter(' '),true)};if(p!=null){s.select(p);"Selected $p"}else "Unknown profile"};else->"Unknown command"}}){Text("Execute")};Text(result)}
}
@Composable internal fun HistoryPanel(s:SynapseState){var confirm by remember{mutableStateOf(false)};Column(Modifier.verticalScroll(rememberScrollState())){Text("${s.history.size} samples / collected while visible");Graph("Battery %",s.history.map{it.battery.toFloat()},100f);Graph("Memory %",s.history.map{it.memory.toFloat()},100f);Graph("RX KB/s",s.history.map{it.rx});Graph("TX KB/s",s.history.map{it.tx});Graph("Battery °C",s.history.map{it.temp});Text("DEVICE EVENTS");s.events.forEach{Text(it,fontSize=11.sp)};TextButton(onClick={confirm=true}){Text("Clear history")}};if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Clear local history?")},confirmButton={TextButton(onClick={s.clear();confirm=false}){Text("Clear")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}})}
@Composable internal fun SignalPanel(ctx:Context,privacy:Boolean){
 val manager=ctx.getSystemService(android.app.NotificationManager::class.java);val allowed=manager.isNotificationListenerAccessGranted(android.content.ComponentName(ctx,PulseNotifications::class.java));if(!allowed)TextButton(onClick={ctx.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}){Text("Enable notification access")}
 if(privacy){Text("Privacy profile: notification content hidden");return}
 LazyColumn{items(NoticeStream.entries.toList(),key={it.link}){item->val sbn=NoticeStream.active[item.link];var expanded by remember{mutableStateOf(false)};Column(Modifier.fillMaxWidth().clickable{expanded=!expanded}.padding(8.dp)){Text(item.title);Text(item.detail.ifBlank{"Content unavailable"},maxLines=if(expanded)20 else 2);Text(java.text.DateFormat.getTimeInstance().format(java.util.Date(item.time)),fontSize=10.sp);Row{TextButton(onClick={runCatching{sbn?.notification?.contentIntent?.send()}}){Text("Open")};if(sbn?.isClearable==true)TextButton(onClick={NoticeStream.service?.cancelNotification(item.link)}){Text("Dismiss")}};if(expanded)sbn?.notification?.actions?.forEach{action->val inputs=action.remoteInputs;var reply by remember{mutableStateOf("")};if(!inputs.isNullOrEmpty())OutlinedTextField(reply,{reply=it},label={Text("Reply")});TextButton(onClick={runCatching{if(inputs.isNullOrEmpty())action.actionIntent.send() else {val intent=Intent();val bundle=Bundle();inputs.forEach{bundle.putCharSequence(it.resultKey,reply)};RemoteInput.addResultsToIntent(inputs,intent,bundle);action.actionIntent.send(ctx,0,intent)}}}){Text(action.title.toString())}}};HorizontalDivider()}}
}

internal fun shareIndexAudit(ctx:Context,apps:List<IndexedApp>){
 val prefs=ctx.getSharedPreferences("index",0)
 val data=apps.joinToString("\n"){a->val pkg=a.intent.component?.packageName.orEmpty();val d=classifyDetail(ctx,a);val meta=runCatching{ctx.packageManager.getApplicationInfo(pkg,0).category}.getOrDefault(-1);listOf(a.label,pkg,meta.toString(),d.category,d.rule,prefs.getString("cat:"+pkg,"").orEmpty()).joinToString(" | ")}
 ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,data),"Share installed app audit"))
}
@Composable internal fun LauncherSettings(ctx:Context,motion:Boolean,onMotion:(Boolean)->Unit,open:(String)->Unit){
 val prefs=remember{ctx.getSharedPreferences("index",0)}
 var layout by remember{mutableStateOf(prefs.getString("layout",if(prefs.getBoolean("grid",true)) "Comfortable" else "List")?:"Comfortable")}
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
 Card(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text("App library",fontSize=20.sp);Text("Display layout");listOf("Compact","Comfortable","List").forEach{v->Row(Modifier.fillMaxWidth().clickable{layout=v;prefs.edit().putString("layout",v).apply()},verticalAlignment=Alignment.CenterVertically){RadioButton(selected=layout==v,onClick={layout=v;prefs.edit().putString("layout",v).apply()});Text(v)}}}}
 var contextEnabled by remember{mutableStateOf(ctx.getSharedPreferences("nex",0).getBoolean("context",true))}
 Card(Modifier.fillMaxWidth()){Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically){Text("Context strip",Modifier.weight(1f));Switch(contextEnabled,{contextEnabled=it;ctx.getSharedPreferences("nex",0).edit().putBoolean("context",it).apply()})}}
 Card(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text("Appearance",fontSize=20.sp);Row(verticalAlignment=Alignment.CenterVertically){Text("Core motion",Modifier.weight(1f));Switch(motion,onMotion)}}}
 Card(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text("Connected services",fontSize=20.sp);TextButton(onClick={open("sources")}){Text("Weather location")}}}
 Card(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text("About NEX//OS",fontSize=20.sp);Text("SYNAPSE / 0.5.6-b · Apache 2.0")}}
 TextButton(onClick={open("system")}){Text("Back to Device Core")}
 }
}
