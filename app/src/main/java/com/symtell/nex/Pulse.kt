package com.symtell.nex

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.app.Notification
import androidx.compose.runtime.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import android.util.Xml
import java.net.URL
import java.net.HttpURLConnection

internal data class FeedSource(val category:String,val url:String)
internal data class PulseItem(val category:String,val title:String,val link:String="",val detail:String="",val time:Long=System.currentTimeMillis())
internal val defaults=emptyList<FeedSource>()
private val accent=Color(0xFF42F5E6)
internal object NoticeStream { val entries=mutableStateListOf<PulseItem>(); val active=mutableStateMapOf<String,StatusBarNotification>(); var test by mutableIntStateOf(0); var pulseEvent by mutableLongStateOf(0L); var service:PulseNotifications?=null }
class PulseNotifications:NotificationListenerService(){
 override fun onListenerConnected(){ NoticeStream.service=this; NoticeStream.active.clear(); NoticeStream.entries.clear(); activeNotifications?.forEach{storeNotice(it,false)} }
 override fun onListenerDisconnected(){NoticeStream.service=null;NoticeStream.active.clear();NoticeStream.entries.clear()}
 override fun onNotificationRemoved(sbn:StatusBarNotification){NoticeStream.active.remove(sbn.key);NoticeStream.entries.removeAll{it.link==sbn.key}}
 override fun onNotificationPosted(sbn:StatusBarNotification){storeNotice(sbn,true)}
 private fun storeNotice(sbn:StatusBarNotification,animate:Boolean){
 if(sbn.isOngoing || sbn.packageName==packageName) return
 val e=sbn.notification.extras; val title=e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(); val body=(e.getCharSequence(Notification.EXTRA_BIG_TEXT)?:e.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
 val label=runCatching{packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName,0)).toString()}.getOrDefault(sbn.packageName)
 val previous=NoticeStream.entries.firstOrNull{it.link==sbn.key}; if(animate && !title.contains("screenshot",true) && (previous==null || previous.title!="$label: $title" || previous.detail!=body)) NoticeStream.pulseEvent++; NoticeStream.active[sbn.key]=sbn; NoticeStream.entries.removeAll{it.link==sbn.key}; NoticeStream.entries.add(0,PulseItem("Notification", "$label: $title",sbn.key,body,sbn.postTime))
 }
}
private fun fetch(address:String):String {
 require(address.startsWith("https://"))
 val c=URL(address).openConnection() as HttpURLConnection
 c.connectTimeout=7000;c.readTimeout=7000;c.setRequestProperty("User-Agent","NEX-OS/0.3.0 (personal Android launcher)");c.setRequestProperty("Accept","application/rss+xml, application/atom+xml, application/json, */*")
 try { require(c.responseCode in 200..299){"HTTP ${c.responseCode}"}; return c.inputStream.bufferedReader().use { r -> val b=CharArray(8192); val out=StringBuilder(); while(out.length<1500000){val n=r.read(b);if(n<0)break;out.append(b,0,n)};out.toString() } } finally {c.disconnect()}
}
private fun parse(source:FeedSource,xml:String):List<PulseItem>{
 val p=Xml.newPullParser();p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);p.setInput(xml.reader());val out=mutableListOf<PulseItem>();var inside=false;var title="";var link="";var field="";var depth=0
 while(p.eventType!=XmlPullParser.END_DOCUMENT && out.size<12){when(p.eventType){
 XmlPullParser.START_TAG -> {val n=p.name;if(n=="item"||n=="entry"){inside=true;depth=p.depth;title="";link=""}else if(inside&&p.depth==depth+1){field=n;if(n=="link") {val href=p.getAttributeValue(null,"href");val rel=p.getAttributeValue(null,"rel");if(href!=null&&(rel==null||rel=="alternate"))link=href}}}
 XmlPullParser.TEXT -> if(inside){if(field=="title")title+=p.text else if(field=="link"&&link.isBlank())link=p.text.trim()}
 XmlPullParser.END_TAG -> {if(inside&&p.depth==depth){if(title.isNotBlank())out.add(PulseItem(source.category,title.trim(),link.trim()));inside=false};if(p.depth==depth+1)field=""}
 };p.next()};return out
}
internal class PulseState(private val ctx:Context){
 private val prefs=ctx.getSharedPreferences("pulse",0)
 var sources by mutableStateOf(runCatching { val a=JSONArray(prefs.getString("sources",null)?:error("default"));(0 until a.length()).map { val o=a.getJSONObject(it);FeedSource(o.getString("category"),o.getString("url")) } }.getOrDefault(defaults));private set
 var entries by mutableStateOf(runCatching { val a=JSONArray(prefs.getString("cache","[]"));(0 until a.length()).map { val o=a.getJSONObject(it);PulseItem(o.getString("category"),o.getString("title"),o.optString("link"),o.optString("detail"),o.optLong("time")) } }.getOrDefault(emptyList()));private set
 var latitude by mutableStateOf(prefs.getString("lat","")!!);private set
 var longitude by mutableStateOf(prefs.getString("lon","")!!);private set
 var intervalMinutes by mutableIntStateOf(prefs.getInt("interval_minutes",0));private set
 var celsius by mutableStateOf(prefs.getBoolean("celsius",false));private set
 fun setInterval(value:Int){intervalMinutes=value;prefs.edit().putInt("interval_minutes",value).apply();request()}
 fun setUnits(value:Boolean){celsius=value;prefs.edit().putBoolean("celsius",value).apply();request()}
 var errors by mutableStateOf(emptyList<String>());private set
 var status by mutableStateOf("Cached information / awaiting refresh");private set
 var refresh by mutableIntStateOf(0);private set
 var lastSuccess by mutableLongStateOf(prefs.getLong("weather_updated",0L));private set
 var weather by mutableStateOf(prefs.getString("weather","Weather unavailable")!!);private set
 fun request(){refresh++}
 fun setLocation(lat:String,lon:String){if(lat.toDoubleOrNull()?.let{it in -90.0..90.0}==true&&lon.toDoubleOrNull()?.let{it in -180.0..180.0}==true){latitude=lat;longitude=lon;lastSuccess=0L;weather="Weather unavailable";entries=emptyList();prefs.edit().putString("lat",lat).putString("lon",lon).remove("weather_updated").remove("weather").remove("cache").apply();request()}else{status="Invalid coordinates. Latitude: -90 to 90; longitude: -180 to 180."}}
 fun changeSources(list:List<FeedSource>){sources=list;prefs.edit().putString("sources",JSONArray(list.map{JSONObject().put("category",it.category).put("url",it.url)}).toString()).apply();request()}
 private var lastUpdate=0L; private var lastRequest=-1
 suspend fun updateIfStale(interval:Long=30*60*1000L,manualOnly:Boolean=false){if((lastRequest!=refresh && (!manualOnly || refresh>0)) || (!manualOnly && android.os.SystemClock.elapsedRealtime()-lastUpdate>=interval)){update();lastUpdate=android.os.SystemClock.elapsedRealtime();lastRequest=refresh}}
 suspend fun update(){if(latitude.isBlank()||longitude.isBlank()){status="Set weather location in Launcher Settings";return};status="Refreshing…";val snapshot=emptyList<FeedSource>();val lat=latitude;val lon=longitude;val old=entries.filter{it.category=="Weather alert"}
 val result=withContext(Dispatchers.IO){val output=mutableListOf<PulseItem>();val failures=mutableListOf<String>();for(s in snapshot){try{output+=parse(s,fetch(s.url))}catch(e:Exception){failures.add("${s.category}: ${s.url} / ${e.message ?: e.javaClass.simpleName}");output+=old.filter{it.category==s.category}}};var w:String?=null
 try{val j=JSONObject(fetch("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code&temperature_unit=${if(celsius) "celsius" else "fahrenheit"}&daily=temperature_2m_max,temperature_2m_min&timezone=auto"));val c=j.getJSONObject("current");val d=j.getJSONObject("daily");w="${c.getDouble("temperature_2m").toInt()}°${if(celsius) "C" else "F"} / High ${d.getJSONArray("temperature_2m_max").getDouble(0).toInt()}° / Low ${d.getJSONArray("temperature_2m_min").getDouble(0).toInt()}°"}catch(e:Exception){failures.add("Weather forecast: ${e.message ?: e.javaClass.simpleName}")}
 try{val a=JSONObject(fetch("https://api.weather.gov/alerts/active?point=$lat,$lon")).getJSONArray("features");for(i in 0 until minOf(a.length(),20)){val p=a.getJSONObject(i).getJSONObject("properties");output.add(0,PulseItem("Weather alert",p.optString("headline",p.optString("event")),detail=p.optString("description")))}}catch(e:Exception){failures.add("NWS alerts: ${e.message ?: e.javaClass.simpleName}");output+=old.filter{it.category=="Weather alert"}}
 Triple(output.distinctBy{it.category+it.title}.take(120),w,failures)}
 entries=result.first;result.second?.let{weather=it;lastSuccess=System.currentTimeMillis();prefs.edit().putLong("weather_updated",lastSuccess).apply()};errors=result.third;status=if(result.third.isEmpty())"Updated / all requests succeeded" else "${result.third.size} requests failed / cached data may be shown";prefs.edit().putString("weather",weather).putString("cache",JSONArray(entries.map{JSONObject().put("category",it.category).put("title",it.title).put("link",it.link).put("detail",it.detail).put("time",it.time)}).toString()).apply()
 }
}
@Composable internal fun PulsePanel(state:PulseState,page:String,ctx:Context,privateMode:Boolean=false){
 var selected by remember(page){mutableStateOf<PulseItem?>(null)};var filter by remember(page){mutableStateOf("All")};var category by remember{mutableStateOf("")};var url by remember{mutableStateOf("")};var lat by remember{mutableStateOf(state.latitude)};var lon by remember{mutableStateOf(state.longitude)}
 if(page=="sources") {Column(Modifier.verticalScroll(rememberScrollState())){Text("Weather location / decimal coordinates",color=accent);OutlinedTextField(lat,{lat=it},label={Text("Latitude")});OutlinedTextField(lon,{lon=it},label={Text("Longitude")});Button(onClick={state.setLocation(lat.trim(),lon.trim())}){Text("Save location")};Text(state.status);Text("Temperature units");Row{TextButton(onClick={state.setUnits(false)}){Text(if(!state.celsius) "✓ Fahrenheit" else "Fahrenheit")};TextButton(onClick={state.setUnits(true)}){Text(if(state.celsius) "✓ Celsius" else "Celsius")}};Text("Refresh interval");listOf(0,5,10,15,30,60,-1).forEach{n->Row{RadioButton(state.intervalMinutes==n,onClick={state.setInterval(n)});Text(if(n==0) "Managed by ECO" else if(n<0) "Manual only" else "$n minutes",modifier=Modifier.clickable{state.setInterval(n)}.padding(12.dp))}}};return}
 if(page=="comms"){ SignalPanel(ctx,privateMode);return }
 val list=if(page=="comms") NoticeStream.entries.toList() else if(page=="timeline") ((if(privateMode) emptyList() else NoticeStream.entries.toList())+state.entries).sortedByDescending{it.time} else state.entries.filter{it.category=="Weather alert"}
 if(selected!=null){val item=selected!!;TextButton(onClick={selected=null}){Text("‹ Updates")};Text(item.title,color=accent,fontSize=20.sp);Text(item.detail.ifBlank{"Open the source for the full article."});if(item.link.startsWith("https://")||item.link.startsWith("http://"))Button(onClick={runCatching{ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(item.link)))}}){Text("Open source")};return}
 if(page!="comms"){Text(state.weather,color=accent);if(state.lastSuccess>0 && System.currentTimeMillis()-state.lastSuccess>3600000L)Text("Cached forecast is over an hour old",color=Color(0xFFFFAA66),fontSize=11.sp);Text(state.status,fontSize=11.sp);Text(if(state.lastSuccess==0L) "No successful forecast refresh recorded" else "Forecast updated: "+java.text.DateFormat.getDateTimeInstance().format(java.util.Date(state.lastSuccess)),fontSize=11.sp);state.errors.forEach{Text(it,fontSize=10.sp,color=Color(0xFFFFAA66))};TextButton(onClick={state.request()}){Text("Refresh")};Row(Modifier.horizontalScroll(rememberScrollState())){(listOf("All")+list.map{it.category}.distinct()).forEach{c->TextButton(onClick={filter=c}){Text(c,color=if(filter==c)accent else Color.LightGray)}}}}
 LazyColumn {items(list.filter{filter=="All"||it.category==filter}){item->Column(Modifier.fillMaxWidth().clickable{selected=item}.padding(10.dp)){Text(item.category,color=accent,fontSize=10.sp);Text(item.title,fontSize=14.sp)};HorizontalDivider()};if(list.isEmpty())item{Text("No updates available yet.")}}
}
