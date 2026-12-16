package com.symtell.nex
fun main(){
 val cases=listOf(Triple("io.github.example.puzzle","Puzzle game", "Games"),Triple("io.github.example.unknown","Zorblax","Other"),Triple("org.example.vpn","Secure VPN","Security"),Triple("org.example.calendar","Calendar","Productivity"),Triple("org.example.news","Daily News","News"),Triple("org.example.wallpaper","Wallpaper","Customization"),Triple("org.example.bank","Banking","Finance"),Triple("org.example.weather","Weather forecast","Weather"),Triple("org.example.app","App Store","App Stores"),Triple("org.example.learn","Flashcards","Education"))
 cases.forEach{(p,l,c)->check(IndexRules.classify(p,l,-1,emptyMap()).category==c){l}}
 check(IndexRules.classify("org.example.game","Game",0,mapOf("org.example.game" to "Education")).category=="Education")
 check(IndexRules.classify("org.example.unknown","Unknown",5,emptyMap()).category=="News")
 println("12 classifier assertions passed")
}
