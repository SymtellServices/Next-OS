package com.symtell.nex

import android.app.ActivityManager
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
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Cyan = Color(0xFF42F5E6)
private val Coral = Color(0xFFFF3868)
private val Dark = Color(0xFF03070C)
class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { MaterialTheme(colorScheme = darkColorScheme(primary=Cyan, background=Dark, surface=Dark)) { NexHome() } } }
}
private data class AppEntry(val label:String,val intent:Intent)
@OptIn(ExperimentalFoundationApi::class)
@Suppress("DEPRECATION")
@Composable private fun NexHome() {
 val ctx=LocalContext.current
 var page by remember { mutableStateOf("home") }; var query by remember { mutableStateOf("") }
 var clock by remember { mutableStateOf("") }; var battery by remember { mutableIntStateOf(-1) }; var memory by remember { mutableIntStateOf(0) }; var storage by remember { mutableIntStateOf(0) }
 var apps by remember { mutableStateOf(emptyList<AppEntry>()) }
 var motion by remember { mutableStateOf(true) }
 LaunchedEffect(page) { if(page=="apps") { val pm=ctx.packageManager; apps=pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0).filter { it.activityInfo.packageName!=ctx.packageName }.map { AppEntry(it.loadLabel(pm).toString(),Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(it.activityInfo.packageName,it.activityInfo.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.sortedBy { it.label.lowercase() } } }
 LaunchedEffect(Unit) { while(true) { clock=SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date()); battery=ctx.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY); val info=ActivityManager.MemoryInfo(); ctx.getSystemService(ActivityManager::class.java).getMemoryInfo(info); memory=if(info.totalMem>0) ((1-info.availMem.toDouble()/info.totalMem)*100).toInt() else 0; val fs=StatFs(Environment.getDataDirectory().path); storage=((1-fs.availableBytes.toDouble()/fs.totalBytes)*100).toInt(); delay(3000) } }
 BackHandler(page!="home") { page="home" }
 Surface(color=Dark,modifier=Modifier.fillMaxSize()) {
 Box(Modifier.fillMaxSize().safeDrawingPadding()) {
 Canvas(Modifier.fillMaxSize()) { for(i in 0..12) { val x=size.width*i/12; drawLine(Cyan.copy(alpha=.07f),Offset(x,0f),Offset(size.width/2+(x-size.width/2)*.5f,size.height*.45f)); drawLine(Cyan.copy(alpha=.07f),Offset(size.width/2+(x-size.width/2)*.5f,size.height*.45f),Offset(x,size.height)) } }
 if(page=="home") Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
 Text("NEX//OS",color=Cyan,fontSize=26.sp,fontFamily=FontFamily.Monospace)
 Text("GENESIS / LOCAL DEVICE",color=Coral,fontSize=11.sp)
 Text("DEVICE ONLINE  /  LOCAL TELEMETRY  /  GENESIS",color=Cyan,fontSize=12.sp,modifier=Modifier.basicMarquee())
 Text(clock,fontSize=58.sp,fontFamily=FontFamily.Monospace)
 Text(SimpleDateFormat("EEEE / MMM dd",Locale.getDefault()).format(Date()).uppercase(),color=Cyan)
 val transition=rememberInfiniteTransition(label="core")
 val angle by transition.animateFloat(0f,360f,infiniteRepeatable(tween(18000,easing=LinearEasing)),label="orbit")
 Box(Modifier.fillMaxWidth().height(230.dp).clickable { page="system" },contentAlignment=Alignment.Center) {
 Canvas(Modifier.fillMaxSize()) { val radius=size.minDimension*.42f; drawCircle(Cyan.copy(alpha=.15f),radius,style=Stroke(1.dp.toPx())); drawArc(Cyan, -90f, battery.coerceIn(0,100)*3.6f,false,topLeft=center-Offset(radius,radius),size=androidx.compose.ui.geometry.Size(radius*2,radius*2),style=Stroke(4.dp.toPx())); rotate(if(motion) angle else 0f) { for(i in 0..11) rotate(i*30f) { drawLine(Coral,center+Offset(0f,-radius*.82f),center+Offset(0f,-radius*.9f),2.dp.toPx()) } } }
 Column(horizontalAlignment=Alignment.CenterHorizontally) { Text("DEVICE CORE",color=Cyan,fontSize=12.sp); Text(if(battery in 0..100) "$battery%" else "N/A",fontSize=44.sp); Text("POWER / TAP TO EXPAND",color=Cyan,fontSize=10.sp) }
 }
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text("RAM $memory%",color=Cyan); Text("STORAGE $storage%",color=Coral) }
 HorizontalDivider(color=Cyan.copy(alpha=.4f)); Text("01 / LOCAL STATUS",color=Cyan); Text("Live feeds and notifications are not connected in this build.")
 OutlinedButton(onClick={page="apps";query=""},modifier=Modifier.fillMaxWidth()) { Text("APPLICATION GATEWAY") }
 OutlinedButton(onClick={page="system"},modifier=Modifier.fillMaxWidth()) { Text("DEVICE / SETTINGS") }
 Text("BUILD 0.1.0 / GENESIS",color=Cyan,fontSize=10.sp)
 } else Column(Modifier.fillMaxSize().padding(16.dp)) {
 TextButton(onClick={page="home"}) { Text("‹ HOME") }; Text(if(page=="apps") "APPLICATION GATEWAY" else "DEVICE CORE",color=Cyan,fontSize=23.sp)
 if(page=="apps") { OutlinedTextField(query,{query=it},label={Text("Search applications")},modifier=Modifier.fillMaxWidth(),singleLine=true); LazyColumn { items(apps.filter { it.label.contains(query,true) }) { app -> Text(app.label,modifier=Modifier.fillMaxWidth().clickable { try { ctx.startActivity(app.intent) } catch(e:Exception) { Toast.makeText(ctx,"Unable to launch application",Toast.LENGTH_SHORT).show() } }.padding(16.dp)); HorizontalDivider() } } } else { Text("Battery: $battery%\nMemory used: $memory%\nStorage used: $storage%",modifier=Modifier.padding(vertical=20.dp)); Row(verticalAlignment=Alignment.CenterVertically) { Text("Core motion",modifier=Modifier.weight(1f)); Switch(motion,{motion=it}) }; OutlinedButton(onClick={ctx.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))}) { Text("Choose default launcher") }; Text("Shizuku integration planned; not connected.",color=Cyan) }
 }
 }
 }
}
