package com.symtell.nex
import android.content.Context
import org.json.JSONObject
internal object IndexDatabase {
 @Volatile private var cache:Map<String,String>?=null
 @Synchronized fun packages(ctx:Context):Map<String,String>{
  cache?.let{return it}
  return runCatching{val obj=JSONObject(ctx.assets.open("index/packages.json").bufferedReader().use{it.readText()});obj.keys().asSequence().associateWith{obj.getString(it)}}.getOrDefault(emptyMap()).also{cache=it}
 }
}
