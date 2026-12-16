package com.symtell.nex

internal data class IndexResult(val category:String,val rule:String,val confidence:String)
internal object IndexRules {
 private val rules=mapOf(
 "Security" to listOf("authenticator","authentication","vpn","antivirus","password manager","two factor","2fa"),
 "Customization" to listOf("wallpaper","launcher","icon pack","iconpack","keyboard","theme editor"),
 "App Stores" to listOf("app store","appstore","fdroid","githubstore","apk store"),
 "Games" to listOf("game","games","dungeon","chess","solitaire","puzzle"),
 "Health" to listOf("dental","clinic","hospital","patient","telehealth","pharmacy","medical"),
 "Education" to listOf("study","flashcards","exam prep","learning","language learning","training course"),
 "Productivity" to listOf("calendar","reminder","pdf","spreadsheet","notes","task manager"),
 "Utilities" to listOf("ruler","printer","print","filemanager","file manager","calculator","compass","bubble level"),
 "Finance" to listOf("banking","insurance","credit","bank","wallet","mortgage","investment"),
 "Weather" to listOf("weather","forecast","meteorology"),
 "Communication" to listOf("messenger","messaging","voicemail","email","mail client"),
 "Media" to listOf("music","podcast","radio","video player","voice recorder","gallery"),
 "Development" to listOf("code editor","terminal emulator","ide","debugger"),
 "Navigation" to listOf("navigation","maps","gps navigation"),
 "Travel" to listOf("hotel","flight booking","travel booking"),
 "Food & Dining" to listOf("restaurant","food delivery","pizza"),
 "Sports & Fitness" to listOf("fitness","workout","step counter"),
 "News" to listOf("news","newspaper"),
 "Lifestyle" to listOf("prayer","bible","geocaching"),
 "Shopping" to listOf("shopping","marketplace"),
 "System" to listOf("system settings","app freezer","device manager"))
 fun classify(pkg:String,label:String,meta:Int,exact:Map<String,String>):IndexResult {
  exact[pkg.lowercase(java.util.Locale.ROOT)]?.let{return IndexResult(it,"exact package","high")}
  fun normalize(s:String)=s.lowercase(java.util.Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+")," ").trim()
  val name=" "+normalize(label)+" ";val packageText=" "+normalize(pkg)+" "
  val scores=rules.mapNotNull{(cat,terms)->val hits=terms.filter{ " $it " in name || " $it " in packageText };if(hits.isEmpty())null else Triple(cat,hits.maxOf{if(" $it " in name) 4 else 2},hits.joinToString())}.sortedByDescending{it.second}
  val metadata=when(meta){0->"Games";1,2,3->"Media";4->"Social";5->"News";6->"Navigation";7->"Productivity";else->null}
  val first=scores.firstOrNull()
  if(first!=null && (scores.size==1 || first.second>scores[1].second)){
   if(first.second>=4 || metadata==null || metadata=="Productivity" || metadata==first.first)return IndexResult(first.first,"tokens: ${first.third}",if(first.second>=4)"medium" else "low")
  }
  if(metadata!=null)return IndexResult(metadata,"Android category $meta","low")
  return IndexResult("Other",if(scores.isEmpty())"no evidence" else "conflicting evidence","unknown")
 }
}
