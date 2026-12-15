package com.symtell.nex

import android.app.ActivityManager
import android.content.IntentFilter
import android.net.TrafficStats
import android.os.SystemClock
import android.os.PowerManager
import android.content.Intent
import android.content.Context
import android.os.BatteryManager
import android.os.Bundle
import android.os.StatFs
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Cyan = Color(0xFF42F5E6)
private val Coral = Color(0xFFFF3868)
private val Dark = Color(0xFF03070C)
class MainActivity : ComponentActivity() {
 private var launcherVisible by mutableStateOf(false)
 override fun onStart(){super.onStart();launcherVisible=true}
 override fun onStop(){launcherVisible=false;super.onStop()}
 private var homeRequest by mutableIntStateOf(0)
 override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); if(intent.action == Intent.ACTION_MAIN) homeRequest++ }
 override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { MaterialTheme(colorScheme = darkColorScheme(primary=Cyan, background=Dark, surface=Dark)) { NexHome(homeRequest,launcherVisible) } } }
}
private data class AppEntry(val label:String,val intent:Intent,val icon:android.graphics.drawable.Drawable)
@OptIn(ExperimentalFoundationApi::class)
@Suppress("DEPRECATION")
@Composable private fun NexHome(homeRequest: Int, launcherVisible:Boolean) {
 val ctx=LocalContext.current
 val pulse=remember { PulseState(ctx.applicationContext) }
 LaunchedEffect(pulse.refresh) { while(true) { pulse.update(); delay(15*60*1000L) } }
 var page by remember { mutableStateOf("home") }; var query by remember { mutableStateOf("") }
 val keyboard = LocalSoftwareKeyboardController.current
 val focusManager = LocalFocusManager.current
 var autoFocus by remember { mutableStateOf(false) }
 fun goHome() { keyboard?.hide(); focusManager.clearFocus(); autoFocus=false; query=""; page="home" }
 LaunchedEffect(homeRequest) { goHome() }
 var clock by remember { mutableStateOf("") }; var battery by remember { mutableIntStateOf(-1) }; var memory by remember { mutableIntStateOf(0) }; var storage by remember { mutableIntStateOf(0) }
 var apps by remember { mutableStateOf(emptyList<AppEntry>()) }
 val prefs=remember { ctx.getSharedPreferences("nex",0) }
 var motion by remember { mutableStateOf(prefs.getBoolean("motion",true)) }
 var temp by remember { mutableStateOf("N/A") }; var charging by remember { mutableStateOf(false) }; var rate by remember { mutableStateOf(0f) }; var uptime by remember { mutableStateOf(0L) }; var saver by remember { mutableStateOf(false) }
 val syn=remember { SynapseState(ctx.applicationContext) }
 val accent=profileColor(syn.profile)
 val privateMode=syn.profile=="Privacy"
 val activeMotion=launcherVisible && motion && !saver && battery>20 && syn.profile !in listOf("Night","Privacy","Low power")
 var tx by remember { mutableStateOf(0f) }; var lastTx by remember { mutableLongStateOf(-1L) }
 var touch by remember { mutableStateOf<Offset?>(null) }
 var pulseStart by remember { mutableLongStateOf(0L) }; var pulseProgress by remember { mutableStateOf(1f) }
 val yellow=Color(0xFFE9FF55)
 var lastBytes by remember { mutableLongStateOf(-1L) }; var lastTime by remember { mutableLongStateOf(0L) }
 val noticeTime=NoticeStream.entries.firstOrNull()?.time
 LaunchedEffect(noticeTime,activeMotion) { if(noticeTime!=null && activeMotion && System.currentTimeMillis()-noticeTime in 0..5000) { pulseStart=SystemClock.elapsedRealtime(); while(SystemClock.elapsedRealtime()-pulseStart<3500){pulseProgress=(SystemClock.elapsedRealtime()-pulseStart)/3500f;delay(33)} };pulseProgress=1f }
 val angle = if(activeMotion) {
 val transition=rememberInfiniteTransition(label="environment")
 val animated by transition.animateFloat(0f,360f,infiniteRepeatable(tween(12000,easing=LinearEasing)),label="orbit")
 animated
 } else 0f
 LaunchedEffect(page) { if(page=="apps") { val pm=ctx.packageManager; apps=pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0).filter { it.activityInfo.packageName!=ctx.packageName }.map { AppEntry(it.loadLabel(pm).toString(),Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(it.activityInfo.packageName,it.activityInfo.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),it.loadIcon(pm)) }.sortedBy { it.label.lowercase() } } }
 LaunchedEffect(launcherVisible) { if(!launcherVisible)return@LaunchedEffect; while(true) { clock=SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date()); battery=ctx.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY); val info=ActivityManager.MemoryInfo(); ctx.getSystemService(ActivityManager::class.java).getMemoryInfo(info); memory=if(info.totalMem>0) ((1-info.availMem.toDouble()/info.totalMem)*100).toInt() else 0; val fs=StatFs(Environment.getDataDirectory().path); storage=((1-fs.availableBytes.toDouble()/fs.totalBytes)*100).toInt(); val b=ctx.registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED)); temp=b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,Int.MIN_VALUE)?.takeIf { it!=Int.MIN_VALUE }?.let { "${it/10f}°C" } ?: "N/A"; charging=(b?.getIntExtra(BatteryManager.EXTRA_PLUGGED,0) ?: 0)>0; uptime=SystemClock.elapsedRealtime()/60000; saver=ctx.getSystemService(PowerManager::class.java).isPowerSaveMode; val now=SystemClock.elapsedRealtime(); val bytes=TrafficStats.getTotalRxBytes(); rate=if(bytes>=0 && lastBytes>=0 && now>lastTime) ((bytes-lastBytes).coerceAtLeast(0)*1000f/(now-lastTime)/1024) else 0f; val sent=TrafficStats.getTotalTxBytes();tx=if(sent>=0&&lastTx>=0&&now>lastTime)((sent-lastTx).coerceAtLeast(0)*1000f/(now-lastTime)/1024) else 0f;lastTx=sent;lastBytes=bytes; lastTime=now; val cm=ctx.getSystemService(android.net.ConnectivityManager::class.java);val network=runCatching{val cap=cm.getNetworkCapabilities(cm.activeNetwork);when{cap==null->"Offline";cap.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)->"Wi-Fi";cap.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)->"Cellular";else->"Connected"}}.getOrDefault("Unknown");syn.tick(battery,memory,rate,tx,temp.substringBefore("°").toFloatOrNull()?:0f,charging,network);delay(2000) } }
 BackHandler { goHome() }
 Surface(color=Dark,modifier=Modifier.fillMaxSize()) {
 Box(Modifier.fillMaxSize().safeDrawingPadding()) {
 Canvas(Modifier.fillMaxSize().pointerInput(activeMotion){if(activeMotion) detectDragGestures(onDragStart={touch=it},onDragEnd={touch=null},onDragCancel={touch=null}){change,_->touch=change.position}}) {
 val glow=if(activeMotion) (1f-pulseProgress).coerceIn(0f,1f) else 0f
 val centerPoint=Offset(size.width*.5f,size.height*.35f)
 drawRect(Brush.radialGradient(listOf(accent.copy(alpha=.10f+glow*.24f),Dark),center=centerPoint,radius=size.width*.9f))
 for(i in 0..11){val side=if(i%2==0) -1 else 1;val y=size.height*(.05f+(i/2)*.17f);val pts=listOf(Offset(centerPoint.x+side*size.width*.5f,y),Offset(centerPoint.x+side*size.width*.34f,y),Offset(centerPoint.x+side*size.width*.22f,centerPoint.y+(y-centerPoint.y)*.45f),Offset(centerPoint.x+side*size.width*.12f,centerPoint.y+(y-centerPoint.y)*.45f));for(j in 0..2)drawLine(accent.copy(alpha=.18f+glow*.35f),pts[j],pts[j+1],1.dp.toPx());drawCircle(accent.copy(alpha=.35f),2.dp.toPx(),pts[1]);if(activeMotion){for(direction in 0..1){val traffic=if(direction==0)rate else tx;if(traffic>.1f||glow>0f){val f=(angle/360f*3+i*.17f+direction*.4f)%1f;val q=(if(direction==0)f else 1f-f)*2.999f;val j=q.toInt();val point=pts[j]+(pts[j+1]-pts[j])*(q-j);val col=if(direction==0)accent else Coral;drawCircle(col.copy(alpha=.18f),6.dp.toPx(),point);drawCircle(col,2.dp.toPx(),point)}}}}
 if(glow>0f)drawCircle(accent.copy(alpha=glow*.6f),size.width*(.12f+pulseProgress*.65f),centerPoint,style=Stroke(2.dp.toPx()))
 if(activeMotion)touch?.let{drawCircle(Brush.radialGradient(listOf(accent.copy(alpha=.35f),Color.Transparent),it,70.dp.toPx()),70.dp.toPx(),it)}
 }
 if(page=="home") Column(Modifier.fillMaxSize().padding(12.dp)) {
 Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)) {
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) { Text("NEX//OS",color=Cyan,fontSize=25.sp,fontFamily=FontFamily.Monospace); Text("SYNAPSE / ${syn.profile.uppercase()}",color=Coral,fontSize=10.sp) }
 Text((pulse.entries.take(5).joinToString("   //   "){it.title}.takeIf{it.isNotBlank()} ?: "POWER $battery%   //   RAM $memory%   //   RX ${rate.toInt()} KB/s   //   ${if(charging) "CHARGING" else "ON BATTERY"}   //   UPTIME ${uptime/60}H ${uptime%60}M"),color=yellow,fontSize=11.sp,modifier=Modifier.fillMaxWidth().background(yellow.copy(alpha=.08f)).padding(6.dp).then(if(activeMotion) Modifier.basicMarquee(iterations=Int.MAX_VALUE) else Modifier),maxLines=1)
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) { Column { Text(clock,fontSize=49.sp,fontFamily=FontFamily.Monospace); Text(SimpleDateFormat("EEE / MMM dd",Locale.getDefault()).format(Date()).uppercase(),color=Cyan,fontSize=11.sp) }; Column(horizontalAlignment=Alignment.End) { Text(pulse.weather.substringBefore(" /"),color=yellow,fontSize=18.sp); Text(pulse.weather.substringAfter(" / ", "LOCAL WEATHER"),color=Cyan,fontSize=9.sp) } }
 Box(Modifier.fillMaxWidth().height(165.dp).clickable { page="system" },contentAlignment=Alignment.Center) {
 Canvas(Modifier.fillMaxSize()) { val r=size.minDimension*.45f; fun ring(rad:Float,col:Color,sweep:Float,width:Float,start:Float=-90f) { drawArc(col,start,sweep,false,topLeft=center-Offset(rad,rad),size=androidx.compose.ui.geometry.Size(rad*2,rad*2),style=Stroke(width.dp.toPx())) }; drawCircle(Cyan.copy(alpha=.08f),r); ring(r,Cyan.copy(alpha=.18f),360f,1f); ring(r*.91f,Cyan,battery.coerceIn(0,100)*3.6f,5f); ring(r*.78f,Coral,memory*3.6f,3f); ring(r*.68f,yellow,storage*3.6f,2f); rotate(if(activeMotion && charging) angle else 0f) { for(i in 0..59) rotate(i*6f) { drawLine(Cyan.copy(alpha=if(i%5==0) .8f else .25f),center+Offset(0f,-r*.96f),center+Offset(0f,-r),1.dp.toPx()) } }; if(activeMotion && charging) ring(r*.58f,Cyan,70f,2f,angle) }
 Column(horizontalAlignment=Alignment.CenterHorizontally) { Text("DEVICE CORE",color=Cyan,fontSize=10.sp); Text(if(battery in 0..100) "$battery%" else "N/A",fontSize=40.sp); Text(if(charging) "CHARGING" else "POWER",color=yellow,fontSize=10.sp) }
 }
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) { Metric("MEMORY", "$memory%",memory/100f,Cyan,Modifier.weight(1f)); Metric("STORAGE","$storage%",storage/100f,Coral,Modifier.weight(1f)); Metric("RX KB/S",rate.toInt().toString(),(rate/1024).coerceIn(0f,1f),yellow,Modifier.weight(1f)) }
 HorizontalDivider(color=Cyan.copy(alpha=.5f)); Text("01 / LIVE STREAM",color=Cyan,fontSize=12.sp)
 Text(pulse.status,fontSize=10.sp,color=yellow)
 (pulse.entries.filter{it.category=="Weather alert"}.take(1)+(if(privateMode) emptyList() else NoticeStream.entries.take(1))+pulse.entries.filter{it.category!="Weather alert"}.take(2)).forEach { entry -> Text("${entry.category.uppercase()} / ${entry.title}",fontSize=12.sp,maxLines=2,modifier=Modifier.fillMaxWidth().clickable{page=if(entry.category=="Notification") "comms" else "feeds"}) }
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){Module("≋ FEEDS",Modifier.weight(1f)){page="feeds"};Module("⌁ COMMS",Modifier.weight(1f)){page="comms"}}
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){Module("TIMELINE",Modifier.weight(1f)){page="timeline"};Module("SOURCES",Modifier.weight(1f)){page="sources"}}
 Module("SYNAPSE / ${syn.profile.uppercase()}",Modifier.fillMaxWidth()){page="synapse"}
 }
 Text("02 / APPLICATION GATEWAY",color=Cyan,fontSize=12.sp)
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) { Module("▦  APPS",Modifier.weight(1f)){autoFocus=false;page="apps";query=""}; Module("◇  SYSTEM",Modifier.weight(1f)){page="system"}; Module("NEXUS",Modifier.weight(1f)){page="nexus"} }
 Module("›_  Search applications",Modifier.fillMaxWidth()){query="";autoFocus=true;page="apps"}
 Text("BUILD 0.5.0 / SYNAPSE",color=Cyan,fontSize=10.sp)
 } else Column(Modifier.fillMaxSize().padding(16.dp)) {
 TextButton(onClick={goHome()}) { Text("‹ HOME") }; Text(when(page){"apps"->"APPLICATION GATEWAY";"system"->"DEVICE CORE";else->page.uppercase()},color=Cyan,fontSize=23.sp)
 if(page=="synapse") { SynapsePanel(syn,ctx,{page=it},{query=it;autoFocus=true;page="apps"},"Battery $battery% / RAM $memory% / RX $rate / TX $tx KB/s") } else if(page=="nexus") { NexusPanel(ctx) } else if(page in listOf("feeds","comms","timeline","sources")) { PulsePanel(pulse,page,ctx) } else if(page=="apps") { val requester=remember { FocusRequester() }; OutlinedTextField(query,{query=it},label={Text("Search applications")},modifier=Modifier.fillMaxWidth().focusRequester(requester),singleLine=true); LaunchedEffect(Unit) { if(autoFocus) { requester.requestFocus(); keyboard?.show(); autoFocus=false } }; LazyColumn(Modifier.weight(1f)) { items(apps.filter { it.label.contains(query,true) }) { app -> Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth().clickable { try { ctx.startActivity(app.intent); goHome() } catch(e:Exception) { Toast.makeText(ctx,"Unable to launch application",Toast.LENGTH_SHORT).show() } }.padding(12.dp)) { androidx.compose.ui.viewinterop.AndroidView(factory={ android.widget.ImageView(it) },update={it.setImageDrawable(app.icon)},modifier=Modifier.size(36.dp)); Spacer(Modifier.width(12.dp)); Text(app.label) }; HorizontalDivider() } } } else { Text("Battery: $battery%\nMemory used: $memory%\nStorage used: $storage%\nBattery temperature: $temp\nCharging: $charging\nReceive rate: ${rate.toInt()} KB/s\nUptime: ${uptime/60}h ${uptime%60}m",modifier=Modifier.padding(vertical=20.dp)); Row(verticalAlignment=Alignment.CenterVertically) { Text("Core motion",modifier=Modifier.weight(1f)); Switch(motion,{motion=it;prefs.edit().putBoolean("motion",it).apply()}) }; OutlinedButton(onClick={ctx.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))}) { Text("Choose default launcher") }; TextButton(onClick={page="nexus"}){Text("Advanced system access / Shizuku")} }
 }
 }
 }
}

@Composable private fun Metric(label:String,value:String,fraction:Float,color:Color,modifier:Modifier=Modifier) { Column(modifier.border(1.dp,color.copy(alpha=.35f),CutCornerShape(5.dp)).padding(7.dp)) { Text(label,color=color,fontSize=9.sp); Text(value,fontSize=19.sp,fontFamily=FontFamily.Monospace); Box(Modifier.fillMaxWidth().height(4.dp).background(color.copy(alpha=.15f))) { Box(Modifier.fillMaxWidth(fraction.coerceIn(0f,1f)).fillMaxHeight().background(color)) } } }
@Composable private fun Module(label:String,modifier:Modifier=Modifier,action:()->Unit) { Surface(onClick=action,modifier=modifier.height(48.dp),shape=CutCornerShape(9.dp),color=Cyan.copy(alpha=.09f),border=BorderStroke(1.dp,Cyan.copy(alpha=.6f))) { Box(contentAlignment=Alignment.Center) { Text(label,color=Cyan,fontSize=12.sp) } } }
