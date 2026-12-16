package com.symtell.nex

import android.content.Context
import android.content.Intent
import android.app.AlarmManager
import android.provider.CalendarContract
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay

private val teal=Color(0xFF42F5E6)
private val panel=Color(0xFF10252E)
private data class Event(val title:String,val start:Long,val end:Long)
private fun hasCalendar(ctx:Context)=ctx.checkSelfPermission(android.Manifest.permission.READ_CALENDAR)==PackageManager.PERMISSION_GRANTED
private suspend fun events(ctx:Context):List<Event> = withContext(Dispatchers.IO){
 if(!hasCalendar(ctx)) return@withContext emptyList<Event>()
 val now=System.currentTimeMillis();val uri=CalendarContract.Instances.CONTENT_URI.buildUpon().appendPath(now.toString()).appendPath((now+7*86400000L).toString()).build()
 runCatching{ctx.contentResolver.query(uri,arrayOf("title","begin","end"),null,null,"begin ASC")?.use{c->buildList{while(c.moveToNext() && size<100)add(Event(c.getString(0)?:"Event",c.getLong(1),c.getLong(2)))}}?:emptyList()}.getOrDefault(emptyList())
}
private fun time(t:Long)=java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT).format(java.util.Date(t))
@Composable internal fun ContextStrip(ctx:Context,battery:Int,storage:Int,privacy:Boolean,open:(String)->Unit){
 if(!ctx.getSharedPreferences("nex",0).getBoolean("context",true))return
 var upcoming by remember{mutableStateOf<Event?>(null)};var alarm by remember{mutableStateOf<Long?>(null)}
 LaunchedEffect(privacy){while(true){upcoming=if(privacy)null else events(ctx).firstOrNull{it.end>System.currentTimeMillis()};alarm=ctx.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime;delay(60000)}}
 val item=when{battery in 0..20->Triple("LOW BATTERY","$battery% remaining","eco");storage>=95->Triple("STORAGE","$storage% used","system");upcoming!=null&&!privacy->Triple("UP NEXT",upcoming!!.title+" · "+time(upcoming!!.start),"agenda");!privacy&&NoticeStream.entries.isNotEmpty()->Triple("NOTIFICATIONS","${NoticeStream.entries.size} active notifications","comms");alarm!=null->Triple("NEXT ALARM",time(alarm!!),"agenda");else->null}
 item?.let{Card(Modifier.fillMaxWidth().clickable{open(it.third)},colors=CardDefaults.cardColors(containerColor=panel)){Column(Modifier.padding(12.dp)){Text(it.first,color=teal,fontSize=11.sp);Text(it.second,maxLines=2)}}}
}
@Composable internal fun AgendaPanel(ctx:Context,privacy:Boolean){
 var granted by remember{mutableStateOf(hasCalendar(ctx))};val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted=it};var list by remember{mutableStateOf(emptyList<Event>())}
 LaunchedEffect(granted,privacy){if(granted&&!privacy)while(true){list=events(ctx);delay(60000)}}
 if(privacy){Text("Agenda hidden in Privacy profile");return}
 if(!granted){Text("Calendar access is optional. Events stay on your device.");Button(onClick={request.launch(android.Manifest.permission.READ_CALENDAR)}){Text("Enable calendar access")}}
 LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)){item{Text("Next seven days",color=teal);ctx.getSystemService(AlarmManager::class.java).nextAlarmClock?.let{Text("Next alarm: "+time(it.triggerTime))}};items(list){e->Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=panel)){Column(Modifier.padding(14.dp)){Text(time(e.start),color=teal,fontSize=12.sp);Text(e.title)}}};if(granted&&list.isEmpty())item{Text("No upcoming events available")}}
}
@Composable internal fun CoreDashboard(battery:Int,memory:Int,storage:Int,temp:String,charging:Boolean,rate:Float,uptime:Long,eco:String,open:(String)->Unit,preview:()->Unit){
 Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
 Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=panel)){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Text("SYSTEM OVERVIEW",color=teal,fontSize=12.sp);Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){listOf("Battery" to battery,"Memory" to memory,"Storage" to storage).forEach{(label,value)->Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){Box(contentAlignment=Alignment.Center){CircularProgressIndicator(progress={value.coerceIn(0,100)/100f},modifier=Modifier.size(64.dp),color=teal,trackColor=Color(0xFF29434B));Text(if(value<0)"N/A" else "$value%",fontSize=14.sp)};Text(label,fontSize=12.sp)}}};HorizontalDivider();Text("Temperature $temp  ·  ${if(charging) "Charging" else "On battery"}",fontSize=13.sp);Text("RX ${rate.toInt()} KB/s  ·  Uptime ${uptime/60}h ${uptime%60}m",fontSize=13.sp)}}
 CoreTile("Launcher Settings","Appearance, layout and behavior"){open("settings")}
 Text("SYSTEM MODULES",color=teal,fontSize=11.sp)
 listOf(listOf(Triple("ECO",eco,"eco"),Triple("SYNAPSE","Profiles & automation","synapse")),listOf(Triple("NEXUS","Advanced access & terminal","nexus"),Triple("Telemetry","Historical data","telemetry"))).forEach{row->Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){row.forEach{(title,detail,dest)->Box(Modifier.weight(1f)){CoreTile(title,detail){open(dest)}}}}}
 CoreTile("Diagnostics","Permissions, reports and troubleshooting"){open("diagnostics")};TextButton(onClick=preview){Text("Preview Neural Pulse")}
 }
}
@Composable private fun CoreTile(title:String,detail:String,action:()->Unit){Card(Modifier.fillMaxWidth().clickable(onClick=action),colors=CardDefaults.cardColors(containerColor=panel)){Column(Modifier.padding(14.dp)){Text(title+"  ›",color=teal,fontSize=17.sp);Text(detail,fontSize=12.sp)}}}
